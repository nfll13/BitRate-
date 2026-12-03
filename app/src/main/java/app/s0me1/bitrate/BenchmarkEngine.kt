package app.s0me1.bitrate

import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileDescriptor
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

class LowSpaceException(val neededMb: Long) : IllegalStateException("Low storage space: $neededMb MB")

/**
 * Mesin benchmark storage. Semua tes memakai file nyata di penyimpanan,
 * bukan simulasi.
 *
 * - Sekuensial: blok 1 MB, data acak (tidak bisa dikompres), tulis diakhiri fsync.
 * - Acak 4K: pread/pwrite pada offset acak selaras 4 KB.
 * - Cache halaman dibuang dengan fsync + posix_fadvise(DONTNEED) sebelum tes baca.
 */
object BenchmarkEngine {
    const val SEQ_NAME = "bitrate_seq.tmp"
    const val RAND_NAME = "bitrate_rand.tmp"

    private const val BLOCK = 1 shl 20
    private const val RAND_BLOCK = 4096
    private const val TICK_NS = 150_000_000L
    private const val POSIX_FADV_DONTNEED = 4

    suspend fun run(cfg: BenchConfig, emit: (BenchEvent) -> Unit): Map<TestType, Stat> =
        withContext(Dispatchers.IO) {
            val results = LinkedHashMap<TestType, Stat>()
            val seqFile = File(cfg.dir, SEQ_NAME)
            val randFile = File(cfg.dir, RAND_NAME)
            val seqBytes = cfg.seqSizeMb.toLong() shl 20
            val randBytes = cfg.randFileMb.toLong() shl 20

            val needSeq = TestType.SEQ_READ in cfg.tests || TestType.SEQ_WRITE in cfg.tests
            val needRand = cfg.tests.any { it.isRandom }
            val need = maxOf(if (needSeq) seqBytes else 0L, if (needRand) randBytes else 0L)
            if (cfg.dir.usableSpace < need + (64L shl 20)) {
                throw LowSpaceException((need shr 20) + 64L)
            }

            try {
                if (TestType.SEQ_WRITE in cfg.tests) {
                    emit(BenchEvent.Stage(TestType.SEQ_WRITE, Phase.RUNNING))
                    val st = seqWrite(seqFile, seqBytes, TestType.SEQ_WRITE, emit, true)
                    results[TestType.SEQ_WRITE] = st
                    emit(BenchEvent.Done(TestType.SEQ_WRITE, st))
                }

                if (TestType.SEQ_READ in cfg.tests) {
                    if (!seqFile.exists() || seqFile.length() != seqBytes) {
                        emit(BenchEvent.Stage(TestType.SEQ_READ, Phase.PREPARING))
                        seqWrite(seqFile, seqBytes, TestType.SEQ_READ, emit, false)
                    } else {
                        emit(BenchEvent.Stage(TestType.SEQ_READ, Phase.PREPARING))
                        flushAndDropFile(seqFile)
                    }
                    emit(BenchEvent.Stage(TestType.SEQ_READ, Phase.RUNNING))
                    val st = seqRead(seqFile, emit)
                    results[TestType.SEQ_READ] = st
                    emit(BenchEvent.Done(TestType.SEQ_READ, st))
                }

                seqFile.delete()

                if (needRand) {
                    val first = TestType.entries.first { it in cfg.tests && it.isRandom }
                    emit(BenchEvent.Stage(first, Phase.PREPARING))
                    seqWrite(randFile, randBytes, first, emit, false)

                    if (TestType.RAND_READ in cfg.tests) {
                        emit(BenchEvent.Stage(TestType.RAND_READ, Phase.RUNNING))
                        val st = randomIo(randFile, false, TestType.RAND_READ, cfg, emit)
                        results[TestType.RAND_READ] = st
                        emit(BenchEvent.Done(TestType.RAND_READ, st))
                    }
                    if (TestType.RAND_WRITE in cfg.tests) {
                        emit(BenchEvent.Stage(TestType.RAND_WRITE, Phase.RUNNING))
                        val st = randomIo(randFile, true, TestType.RAND_WRITE, cfg, emit)
                        results[TestType.RAND_WRITE] = st
                        emit(BenchEvent.Done(TestType.RAND_WRITE, st))
                    }
                }
            } finally {
                seqFile.delete()
                randFile.delete()
            }
            results
        }

    private fun flushAndDropFile(file: File) {
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.fd.sync()
                dropCache(raf.fd)
            }
        } catch (_: Throwable) {
        }
    }

    private fun dropCache(fd: FileDescriptor) {
        try {
            val method = Os::class.java.getMethod(
                "posix_fadvise",
                FileDescriptor::class.java,
                Long::class.javaPrimitiveType,
                Long::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
            method.invoke(null, fd, 0L, 0L, POSIX_FADV_DONTNEED)
        } catch (_: Throwable) {
            // tidak fatal; hasil baca mungkin sedikit terbantu cache
        }
    }

    private suspend fun seqWrite(
        file: File,
        total: Long,
        test: TestType,
        emit: (BenchEvent) -> Unit,
        report: Boolean,
    ): Stat {
        val data = ByteArray(BLOCK).also { Random(System.nanoTime()).nextBytes(it) }
        val bb = ByteBuffer.wrap(data)
        return RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            val ch = raf.channel
            var written = 0L
            val t0 = System.nanoTime()
            var lastT = t0
            var lastB = 0L
            var peakBps = 0.0
            while (written < total) {
                currentCoroutineContext().ensureActive()
                val n = minOf(BLOCK.toLong(), total - written).toInt()
                bb.clear()
                bb.putLong(0, written)
                bb.limit(n)
                while (bb.hasRemaining()) ch.write(bb)
                written += n
                val now = System.nanoTime()
                if (now - lastT >= TICK_NS) {
                    val bps = (written - lastB) / ((now - lastT) / 1e9)
                    if (bps > peakBps) peakBps = bps
                    if (report) {
                        emit(BenchEvent.Tick(test, written.toFloat() / total, bps, 0.0))
                    }
                    lastT = now
                    lastB = written
                }
            }
            if (report) emit(BenchEvent.Stage(test, Phase.SYNCING))
            raf.fd.sync()
            dropCache(raf.fd)
            val secs = (System.nanoTime() - t0) / 1e9
            val avgBps = total / secs
            Stat(
                bytesPerSec = avgBps,
                peakBytesPerSec = maxOf(avgBps, peakBps),
            )
        }
    }

    private suspend fun seqRead(file: File, emit: (BenchEvent) -> Unit): Stat {
        val total = file.length()
        return RandomAccessFile(file, "r").use { raf ->
            dropCache(raf.fd)
            val buf = ByteArray(BLOCK)
            var read = 0L
            val t0 = System.nanoTime()
            var lastT = t0
            var lastB = 0L
            var peakBps = 0.0
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = raf.read(buf)
                if (n < 0) break
                read += n
                val now = System.nanoTime()
                if (now - lastT >= TICK_NS) {
                    val bps = (read - lastB) / ((now - lastT) / 1e9)
                    if (bps > peakBps) peakBps = bps
                    emit(BenchEvent.Tick(TestType.SEQ_READ, read.toFloat() / total, bps, 0.0))
                    lastT = now
                    lastB = read
                }
            }
            val secs = (System.nanoTime() - t0) / 1e9
            val avgBps = read / secs
            Stat(
                bytesPerSec = avgBps,
                peakBytesPerSec = maxOf(avgBps, peakBps),
            )
        }
    }

    private suspend fun randomIo(
        file: File,
        write: Boolean,
        test: TestType,
        cfg: BenchConfig,
        emit: (BenchEvent) -> Unit,
    ): Stat {
        val blocks = (cfg.randFileMb.toLong() shl 20) / RAND_BLOCK
        val mode = if (write && cfg.syncWrites) "rwd" else "rw"
        val durationNs = cfg.randSeconds * 1_000_000_000L

        return RandomAccessFile(file, mode).use { raf ->
            val ch = raf.channel
            raf.fd.sync()
            dropCache(raf.fd)
            val ops = AtomicLong(0)
            val latNs = AtomicLong(0)
            val t0 = System.nanoTime()
            var peakBps = 0.0

            coroutineScope {
                val jobs = (0 until cfg.threads).map { idx ->
                    async(Dispatchers.IO) {
                        val rnd = Random(System.nanoTime() + idx * 7919L)
                        val bb = ByteBuffer.allocateDirect(RAND_BLOCK)
                        if (write) {
                            val tmp = ByteArray(RAND_BLOCK)
                            rnd.nextBytes(tmp)
                            bb.put(tmp)
                        }
                        while (isActive && System.nanoTime() - t0 < durationNs) {
                            val pos = rnd.nextLong(blocks) * RAND_BLOCK
                            bb.clear()
                            val s = System.nanoTime()
                            if (write) ch.write(bb, pos) else ch.read(bb, pos)
                            latNs.addAndGet(System.nanoTime() - s)
                            ops.incrementAndGet()
                        }
                    }
                }

                var lastT = t0
                var lastOps = 0L
                while (jobs.any { it.isActive }) {
                    delay(200)
                    val now = System.nanoTime()
                    val cur = ops.get()
                    val dt = (now - lastT) / 1e9
                    if (dt > 0) {
                        val iops = (cur - lastOps) / dt
                        val bps = iops * RAND_BLOCK
                        if (bps > peakBps) peakBps = bps
                        val frac = ((now - t0).toFloat() / durationNs).coerceIn(0f, 1f)
                        emit(BenchEvent.Tick(test, frac, bps, iops))
                    }
                    lastT = now
                    lastOps = cur
                }
                jobs.awaitAll()
            }

            if (write && !cfg.syncWrites) {
                emit(BenchEvent.Stage(test, Phase.SYNCING))
                raf.fd.sync()
            }

            val secs = (System.nanoTime() - t0) / 1e9
            val total = ops.get().coerceAtLeast(1L)
            val iops = total / secs
            val avgBps = iops * RAND_BLOCK
            Stat(
                bytesPerSec = avgBps,
                iops = iops,
                latencyUs = latNs.get().toDouble() / total / 1000.0,
                peakBytesPerSec = maxOf(avgBps, peakBps),
            )
        }
    }
}
