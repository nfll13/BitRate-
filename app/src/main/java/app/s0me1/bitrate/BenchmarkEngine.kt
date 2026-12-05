package app.s0me1.bitrate

import android.system.Os
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileDescriptor
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.AsynchronousCloseException
import java.nio.channels.ClosedChannelException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

class LowSpaceException(val neededMb: Long) : IllegalStateException("Low storage space: $neededMb MB")

/**
 * Mesin benchmark storage & memori.
 * - Menggunakan ByteBuffer.allocateDirect untuk meminimalkan alokasi heap & GC stutter.
 * - Saat ramCache = false:
 *   1) Periodic fdatasync + posix_fadvise(POSIX_FADV_DONTNEED) via Os/Libcore setiap 32 MB.
 *   2) Sebelum SEQ_READ dan RAND_READ, membersihkan page cache Linux menggunakan kombinasi
 *      posix_fadvise(DONTNEED) + page-cache eviction stream sehingga pembacaan benar-benar
 *      mengambil data dari chip NAND/eMMC/UFS fisik (bukan cache RAM).
 * - Mendukung pembatalan instan (cancelNow) dengan menutup FileChannel aktif secara langsung.
 */
object BenchmarkEngine {
    const val SEQ_NAME = "bitrate_seq.tmp"
    const val RAND_NAME = "bitrate_rand.tmp"
    const val SUSTAINED_NAME = "bitrate_sustained.tmp"
    private const val EVICT_NAME = "bitrate_evict.tmp"

    private const val BLOCK = 1 shl 20 // 1 MB
    private const val RAND_BLOCK = 4096 // 4 KB
    private const val SYNC_CHUNK_BYTES = 32L shl 20 // Flush & drop cache setiap 32 MB
    private const val READ_DROP_CHUNK_BYTES = 16L shl 20 // Drop read-ahead cache setiap 16 MB
    private const val RAM_WORKER_BUF_BYTES = 4 shl 20 // 4 MB src + 4 MB dst per thread (32 MB total across 4 threads)
    private const val TICK_NS = 150_000_000L // ~6.7 Hz smooth chart sampling
    private const val RAND_SYNC_INTERVAL_MS = 275L // sinkronisasi global tulis acak (fdatasync)
    private const val POSIX_FADV_DONTNEED = 4

    @Volatile
    private var cancelRequested = false

    /** true selama run() masih berjalan (termasuk pembersihan setelah Stop). */
    @Volatile
    var isBusy: Boolean = false
        private set
    private val activeCloseables = CopyOnWriteArrayList<Closeable>()

    private val posixFadviseInvoker: ((FileDescriptor, Long, Long, Int) -> Unit)? by lazy {
        try {
            val m = Os::class.java.getDeclaredMethod(
                "posix_fadvise",
                FileDescriptor::class.java,
                Long::class.javaPrimitiveType,
                Long::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
            return@lazy { fd, off, len, adv ->
                try {
                    m.invoke(null, fd, off, len, adv)
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
        try {
            val libcoreCls = Class.forName("libcore.io.Libcore")
            val osField = libcoreCls.getDeclaredField("os").apply { isAccessible = true }
            val osObj = osField.get(null)
            if (osObj != null) {
                val m = osObj.javaClass.getMethod(
                    "posix_fadvise",
                    FileDescriptor::class.java,
                    Long::class.javaPrimitiveType,
                    Long::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType
                )
                return@lazy { fd, off, len, adv ->
                    try {
                        m.invoke(osObj, fd, off, len, adv)
                    } catch (_: Throwable) {
                    }
                }
            }
        } catch (_: Throwable) {
        }
        null
    }

    fun cancelNow() {
        cancelRequested = true
        val snapshot = activeCloseables.toList()
        activeCloseables.clear()
        snapshot.forEach { c ->
            try {
                c.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun checkCancelled() {
        if (cancelRequested) {
            throw CancellationException("Benchmark stopped by user")
        }
    }

    private inline fun <T : Closeable, R> useTracked(resource: T, block: (T) -> R): R {
        activeCloseables.add(resource)
        if (cancelRequested) {
            activeCloseables.remove(resource)
            try {
                resource.close()
            } catch (_: Throwable) {
            }
            throw CancellationException("Benchmark stopped by user")
        }
        return try {
            block(resource)
        } catch (e: Throwable) {
            if (cancelRequested || e is AsynchronousCloseException || e is ClosedChannelException) {
                throw CancellationException("Benchmark stopped by user")
            }
            throw e
        } finally {
            activeCloseables.remove(resource)
            try {
                resource.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun checkSpace(dir: File, requiredBytes: Long, existingFile: File? = null) {
        val alreadyUsed = if (existingFile != null && existingFile.exists()) existingFile.length() else 0L
        val netNeeded = (requiredBytes - alreadyUsed).coerceAtLeast(0L)
        if (dir.usableSpace < netNeeded + (64L shl 20)) {
            throw LowSpaceException((netNeeded shr 20) + 64L)
        }
    }

    suspend fun run(cfg: BenchConfig, emit: (BenchEvent) -> Unit): Map<TestType, Stat> =
        withContext(Dispatchers.IO) {
            isBusy = true
            cancelRequested = false
            activeCloseables.clear()

            val results = LinkedHashMap<TestType, Stat>()
            val seqFile = File(cfg.dir, SEQ_NAME)
            val randFile = File(cfg.dir, RAND_NAME)
            val sustainedFile = File(cfg.dir, SUSTAINED_NAME)
            val evictFile = File(cfg.dir, EVICT_NAME)
            val seqBytes = cfg.seqSizeMb.toLong() shl 20
            val randBytes = cfg.randFileMb.toLong() shl 20

            try {
                if (TestType.SEQ_WRITE in cfg.tests) {
                    checkCancelled()
                    checkSpace(cfg.dir, seqBytes, seqFile)
                    emit(BenchEvent.Stage(TestType.SEQ_WRITE, Phase.RUNNING))
                    val st = seqWrite(seqFile, seqBytes, TestType.SEQ_WRITE, cfg.ramCache, emit, true)
                    results[TestType.SEQ_WRITE] = st
                    emit(BenchEvent.Done(TestType.SEQ_WRITE, st))
                }

                if (TestType.SEQ_READ in cfg.tests) {
                    checkCancelled()
                    checkSpace(cfg.dir, seqBytes, seqFile)
                    if (!seqFile.exists() || seqFile.length() != seqBytes) {
                        emit(BenchEvent.Stage(TestType.SEQ_READ, Phase.PREPARING))
                        seqWrite(seqFile, seqBytes, TestType.SEQ_READ, ramCache = true, emit = emit, report = false)
                        if (!cfg.ramCache) {
                            flushAndEvictFileCache(seqFile, cfg.dir, seqBytes)
                        }
                    } else if (!cfg.ramCache) {
                        emit(BenchEvent.Stage(TestType.SEQ_READ, Phase.PREPARING))
                        flushAndEvictFileCache(seqFile, cfg.dir, seqBytes)
                    }
                    checkCancelled()
                    emit(BenchEvent.Stage(TestType.SEQ_READ, Phase.RUNNING))
                    val st = seqRead(seqFile, cfg.ramCache, emit)
                    results[TestType.SEQ_READ] = st
                    emit(BenchEvent.Done(TestType.SEQ_READ, st))
                }

                seqFile.delete()

                val needRand = cfg.tests.any { it.isRandom }
                if (needRand) {
                    checkCancelled()
                    checkSpace(cfg.dir, randBytes, randFile)
                    val first = TestType.entries.first { it in cfg.tests && it.isRandom }
                    emit(BenchEvent.Stage(first, Phase.PREPARING))
                    seqWrite(randFile, randBytes, first, ramCache = true, emit = emit, report = false)
                    if (!cfg.ramCache) {
                        flushAndEvictFileCache(randFile, cfg.dir, randBytes)
                    }

                    if (TestType.RAND_READ in cfg.tests) {
                        checkCancelled()
                        emit(BenchEvent.Stage(TestType.RAND_READ, Phase.RUNNING))
                        val st = randomIo(randFile, false, TestType.RAND_READ, cfg, emit)
                        results[TestType.RAND_READ] = st
                        emit(BenchEvent.Done(TestType.RAND_READ, st))
                    }
                    if (TestType.RAND_WRITE in cfg.tests) {
                        checkCancelled()
                        emit(BenchEvent.Stage(TestType.RAND_WRITE, Phase.RUNNING))
                        val st = randomIo(randFile, true, TestType.RAND_WRITE, cfg, emit)
                        results[TestType.RAND_WRITE] = st
                        emit(BenchEvent.Done(TestType.RAND_WRITE, st))
                    }
                }

                randFile.delete()

                if (TestType.SUSTAINED_WRITE in cfg.tests) {
                    checkCancelled()
                    val windowBytes = minOf(
                        maxOf(seqBytes, 512L shl 20),
                        maxOf(128L shl 20, cfg.dir.usableSpace - (128L shl 20))
                    )
                    checkSpace(cfg.dir, windowBytes, sustainedFile)
                    emit(BenchEvent.Stage(TestType.SUSTAINED_WRITE, Phase.RUNNING))
                    val st = sustainedWrite(sustainedFile, windowBytes, cfg, emit)
                    results[TestType.SUSTAINED_WRITE] = st
                    emit(BenchEvent.Done(TestType.SUSTAINED_WRITE, st))
                }

                sustainedFile.delete()

                if (TestType.RAM_TEST in cfg.tests) {
                    checkCancelled()
                    emit(BenchEvent.Stage(TestType.RAM_TEST, Phase.RUNNING))
                    val st = ramTest(emit)
                    results[TestType.RAM_TEST] = st
                    emit(BenchEvent.Done(TestType.RAM_TEST, st))
                }
            } finally {
                seqFile.delete()
                randFile.delete()
                sustainedFile.delete()
                evictFile.delete()
                isBusy = false
            }
            results
        }

    private fun allocateRandomDirectBuffer(size: Int): ByteBuffer {
        val bb = ByteBuffer.allocateDirect(size)
        val tmp = ByteArray(minOf(size, 65536))
        val rnd = Random(System.nanoTime())
        while (bb.hasRemaining()) {
            rnd.nextBytes(tmp)
            val n = minOf(tmp.size, bb.remaining())
            bb.put(tmp, 0, n)
        }
        bb.flip()
        return bb
    }

    private fun readKernelPageCacheBytes(): Long {
        var cached = 0L
        var buffers = 0L
        try {
            val memFile = File("/proc/meminfo")
            if (memFile.canRead()) {
                memFile.forEachLine { line ->
                    val parts = line.split(":")
                    if (parts.size == 2) {
                        val key = parts[0].trim()
                        if (key == "Cached" || key == "Buffers") {
                            val kb = parts[1].trim().split(" ").firstOrNull()?.toLongOrNull() ?: 0L
                            if (key == "Cached") cached = kb * 1024L else buffers = kb * 1024L
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return cached + buffers
    }

    /**
     * Memastikan halaman file benar-benar keluar dari Linux Page Cache sebelum pengujian baca:
     * 1. Sync + posix_fadvise(POSIX_FADV_DONTNEED) pada file target.
     * 2. Menulis & menghapus file sementara pembersih cache (bitrate_evict.tmp) untuk mendorong
     *    halaman lama keluar dari daftar LRU page cache kernel (mengatasi FUSE/Scoped Storage/F2FS
     *    yang mengabaikan posix_fadvise).
     */
    private fun flushAndEvictFileCache(targetFile: File, dir: File, targetBytes: Long) {
        checkCancelled()
        try {
            useTracked(RandomAccessFile(targetFile, "rw")) { raf ->
                raf.fd.sync()
                dropCache(raf.fd, 0L, 0L)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
        }

        checkCancelled()
        val safeFreeDisk = (dir.usableSpace - (96L shl 20)).coerceAtLeast(0L)
        if (safeFreeDisk < (64L shl 20)) return

        val kernelCache = readKernelPageCacheBytes()
        val desiredEvict = maxOf(targetBytes * 2L, kernelCache.coerceAtMost(768L shl 20))
        val evictBytes = minOf(desiredEvict, 1024L shl 20, safeFreeDisk)
        if (evictBytes < (64L shl 20)) return

        val evictFile = File(dir, EVICT_NAME)
        val bb = ByteBuffer.allocateDirect(BLOCK)
        try {
            useTracked(RandomAccessFile(evictFile, "rw")) { raf ->
                raf.setLength(0L)
                val ch = raf.channel
                var written = 0L
                var sinceSync = 0L
                while (written < evictBytes) {
                    checkCancelled()
                    val n = minOf(BLOCK.toLong(), evictBytes - written).toInt()
                    bb.clear()
                    bb.putLong(0, written)
                    bb.limit(n)
                    while (bb.hasRemaining()) {
                        checkCancelled()
                        ch.write(bb)
                    }
                    written += n
                    sinceSync += n
                    if (sinceSync >= SYNC_CHUNK_BYTES) {
                        ch.force(false)
                        dropCache(raf.fd, written - sinceSync, sinceSync)
                        sinceSync = 0L
                    }
                }
                raf.fd.sync()
                dropCache(raf.fd, 0L, 0L)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
        } finally {
            evictFile.delete()
        }

        // Jalankan posix_fadvise ulang pada file target setelah eviksi LRU selesai
        checkCancelled()
        try {
            useTracked(RandomAccessFile(targetFile, "r")) { raf ->
                dropCache(raf.fd, 0L, 0L)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
        }
    }

    private fun dropCache(fd: FileDescriptor, offset: Long, length: Long) {
        posixFadviseInvoker?.invoke(fd, offset, length, POSIX_FADV_DONTNEED)
    }

    private suspend fun seqWrite(
        file: File,
        total: Long,
        test: TestType,
        ramCache: Boolean,
        emit: (BenchEvent) -> Unit,
        report: Boolean,
    ): Stat {
        val bb = allocateRandomDirectBuffer(BLOCK)
        return useTracked(RandomAccessFile(file, "rw")) { raf ->
            raf.setLength(0)
            val ch = raf.channel
            var written = 0L
            var lastSyncOffset = 0L
            val t0 = System.nanoTime()
            var lastT = t0
            var lastB = 0L
            var peakBps = 0.0

            while (written < total) {
                checkCancelled()
                currentCoroutineContext().ensureActive()
                val n = minOf(BLOCK.toLong(), total - written).toInt()
                bb.clear()
                bb.putLong(0, written)
                bb.limit(n)
                while (bb.hasRemaining()) {
                    checkCancelled()
                    ch.write(bb)
                }
                written += n

                if (!ramCache && written - lastSyncOffset >= SYNC_CHUNK_BYTES) {
                    checkCancelled()
                    ch.force(false)
                    dropCache(raf.fd, lastSyncOffset, written - lastSyncOffset)
                    lastSyncOffset = written
                }

                val now = System.nanoTime()
                if (now - lastT >= TICK_NS) {
                    val bps = (written - lastB) / ((now - lastT) / 1e9)
                    if (bps > peakBps) peakBps = bps
                    if (report) {
                        emit(BenchEvent.Tick(test, (written.toFloat() / total).coerceAtMost(0.98f), bps, 0.0))
                    }
                    lastT = now
                    lastB = written
                }
            }

            if (!ramCache) {
                checkCancelled()
                if (report) emit(BenchEvent.Stage(test, Phase.SYNCING))
                raf.fd.sync()
                dropCache(raf.fd, 0L, 0L)
            }

            val secs = ((System.nanoTime() - t0) / 1e9).coerceAtLeast(1e-6)
            val avgBps = total / secs
            Stat(
                bytesPerSec = avgBps,
                peakBytesPerSec = maxOf(avgBps, peakBps),
            )
        }
    }

    private suspend fun seqRead(file: File, ramCache: Boolean, emit: (BenchEvent) -> Unit): Stat {
        val total = file.length().coerceAtLeast(1L)
        return useTracked(RandomAccessFile(file, "r")) { raf ->
            if (!ramCache) {
                dropCache(raf.fd, 0L, 0L)
            }
            val ch = raf.channel
            val bb = ByteBuffer.allocateDirect(BLOCK)
            var read = 0L
            var lastDropOffset = 0L
            val t0 = System.nanoTime()
            var lastT = t0
            var lastB = 0L
            var peakBps = 0.0

            while (true) {
                checkCancelled()
                currentCoroutineContext().ensureActive()
                bb.clear()
                val n = ch.read(bb)
                if (n <= 0) break
                read += n
                if (!ramCache && read - lastDropOffset >= READ_DROP_CHUNK_BYTES) {
                    dropCache(raf.fd, lastDropOffset, read - lastDropOffset)
                    lastDropOffset = read
                }
                val now = System.nanoTime()
                if (now - lastT >= TICK_NS) {
                    val bps = (read - lastB) / ((now - lastT) / 1e9)
                    if (bps > peakBps) peakBps = bps
                    emit(BenchEvent.Tick(TestType.SEQ_READ, read.toFloat() / total, bps, 0.0))
                    lastT = now
                    lastB = read
                }
            }

            val secs = ((System.nanoTime() - t0) / 1e9).coerceAtLeast(1e-6)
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
        val blocks = ((cfg.randFileMb.toLong() shl 20) / RAND_BLOCK).coerceAtLeast(1L)
        val mode = if (write) "rw" else "r"
        val durationNs = cfg.randSeconds * 1_000_000_000L

        return useTracked(RandomAccessFile(file, mode)) { raf ->
            val ch = raf.channel
            if (!cfg.ramCache) {
                if (write) raf.fd.sync()
                dropCache(raf.fd, 0L, 0L)
            }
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
                        while (!cancelRequested && isActive && System.nanoTime() - t0 < durationNs) {
                            val pos = rnd.nextLong(blocks) * RAND_BLOCK
                            bb.clear()
                            val s = System.nanoTime()
                            if (write) {
                                ch.write(bb, pos)
                            } else {
                                ch.read(bb, pos)
                            }
                            latNs.addAndGet(System.nanoTime() - s)
                            ops.incrementAndGet()
                        }
                    }
                }

                // Sinkronisasi global berkala: satu fdatasync tiap ~275 ms untuk semua thread,
                // bukan tiap N operasi per thread, supaya thread tidak macet serentak (grafik tidak bergerigi).
                val syncer = if (write && !cfg.ramCache) {
                    launch(Dispatchers.IO) {
                        while (isActive && !cancelRequested && System.nanoTime() - t0 < durationNs) {
                            delay(RAND_SYNC_INTERVAL_MS)
                            try {
                                ch.force(false)
                            } catch (_: ClosedChannelException) {
                                break
                            } catch (_: Throwable) {
                            }
                        }
                    }
                } else {
                    null
                }

                var lastT = t0
                var lastOps = 0L
                while (jobs.any { it.isActive }) {
                    if (cancelRequested) {
                        jobs.forEach { it.cancel() }
                        break
                    }
                    delay(150)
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
                syncer?.cancel()
            }

            checkCancelled()

            if (write && !cfg.ramCache) {
                emit(BenchEvent.Stage(test, Phase.SYNCING))
                raf.fd.sync()
                dropCache(raf.fd, 0L, 0L)
            }

            val secs = ((System.nanoTime() - t0) / 1e9).coerceAtLeast(1e-6)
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

    private suspend fun sustainedWrite(
        file: File,
        windowBytes: Long,
        cfg: BenchConfig,
        emit: (BenchEvent) -> Unit,
    ): Stat {
        val bb = allocateRandomDirectBuffer(BLOCK)
        val durationNs = cfg.sustainedSeconds * 1_000_000_000L

        return useTracked(RandomAccessFile(file, "rw")) { raf ->
            raf.setLength(0)
            val ch = raf.channel
            var totalWritten = 0L
            var sinceLastSync = 0L
            var pos = 0L
            val t0 = System.nanoTime()
            var lastT = t0
            var lastB = 0L
            var peakBps = 0.0
            var minBps = Double.MAX_VALUE

            while (System.nanoTime() - t0 < durationNs) {
                checkCancelled()
                currentCoroutineContext().ensureActive()
                if (pos >= windowBytes) {
                    if (!cfg.ramCache) {
                        ch.force(false)
                        dropCache(raf.fd, 0L, 0L)
                        sinceLastSync = 0L
                    }
                    pos = 0L
                    ch.position(0L)
                }
                bb.clear()
                bb.putLong(0, totalWritten)
                while (bb.hasRemaining()) {
                    checkCancelled()
                    ch.write(bb)
                }
                totalWritten += BLOCK
                pos += BLOCK
                sinceLastSync += BLOCK

                if (!cfg.ramCache && sinceLastSync >= SYNC_CHUNK_BYTES) {
                    checkCancelled()
                    ch.force(false)
                    val dropStart = (pos - sinceLastSync).coerceAtLeast(0L)
                    dropCache(raf.fd, dropStart, sinceLastSync)
                    sinceLastSync = 0L
                }

                val now = System.nanoTime()
                if (now - lastT >= TICK_NS) {
                    val bps = (totalWritten - lastB) / ((now - lastT) / 1e9)
                    if (bps > peakBps) peakBps = bps
                    if (now - t0 > 1_000_000_000L && bps < minBps) {
                        minBps = bps
                    }
                    val frac = ((now - t0).toFloat() / durationNs).coerceIn(0f, 1f)
                    emit(BenchEvent.Tick(TestType.SUSTAINED_WRITE, frac, bps, 0.0))
                    lastT = now
                    lastB = totalWritten
                }
            }

            checkCancelled()

            if (!cfg.ramCache) {
                emit(BenchEvent.Stage(TestType.SUSTAINED_WRITE, Phase.SYNCING))
                raf.fd.sync()
                dropCache(raf.fd, 0L, 0L)
            }

            val secs = ((System.nanoTime() - t0) / 1e9).coerceAtLeast(1e-6)
            val avgBps = totalWritten / secs
            val resolvedMin = if (minBps == Double.MAX_VALUE) avgBps else minOf(avgBps, minBps)
            Stat(
                bytesPerSec = avgBps,
                peakBytesPerSec = maxOf(avgBps, peakBps),
                minBytesPerSec = resolvedMin,
            )
        }
    }

    private suspend fun ramTest(emit: (BenchEvent) -> Unit): Stat {
        val durationNs = 4_000_000_000L
        val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val bufBytes = try {
            val probe = ByteBuffer.allocateDirect(RAM_WORKER_BUF_BYTES)
            probe.putLong(0, 1L)
            RAM_WORKER_BUF_BYTES
        } catch (_: OutOfMemoryError) {
            1 shl 20 // Fallback aman 1 MB per worker jika memori sangat terbatas
        }

        val totalTransferred = AtomicLong(0L)
        val t0 = System.nanoTime()
        var peakBps = 0.0

        coroutineScope {
            val jobs = (0 until workerCount).map { idx ->
                async(Dispatchers.Default) {
                    val src = allocateRandomDirectBuffer(bufBytes)
                    val dst = ByteBuffer.allocateDirect(bufBytes)
                    val stepBytes = bufBytes.toLong() * 2L // Read + Write DRAM bus traffic
                    var localBytes = 0L
                    var sink = idx.toLong()
                    while (!cancelRequested && isActive && System.nanoTime() - t0 < durationNs) {
                        src.clear()
                        dst.clear()
                        dst.put(src)
                        sink = sink xor dst.getLong(0) xor dst.getLong(bufBytes ushr 1)
                        localBytes += stepBytes
                        if (localBytes >= (16L shl 20)) {
                            totalTransferred.addAndGet(localBytes)
                            localBytes = 0L
                        }
                    }
                    if (localBytes > 0L) {
                        totalTransferred.addAndGet(localBytes)
                    }
                    if (sink == Long.MIN_VALUE) {
                        totalTransferred.addAndGet(0L)
                    }
                }
            }

            var lastT = t0
            var lastB = 0L
            while (jobs.any { it.isActive }) {
                if (cancelRequested) {
                    jobs.forEach { it.cancel() }
                    break
                }
                delay(150)
                val now = System.nanoTime()
                val cur = totalTransferred.get()
                val dt = (now - lastT) / 1e9
                if (dt > 0.0) {
                    val bps = (cur - lastB) / dt
                    if (bps > peakBps) peakBps = bps
                    val frac = ((now - t0).toFloat() / durationNs).coerceIn(0f, 1f)
                    emit(BenchEvent.Tick(TestType.RAM_TEST, frac, bps, 0.0))
                }
                lastT = now
                lastB = cur
            }
            jobs.awaitAll()
        }

        checkCancelled()
        val secs = ((System.nanoTime() - t0) / 1e9).coerceAtLeast(1e-6)
        val avgBps = totalTransferred.get() / secs
        return Stat(
            bytesPerSec = avgBps,
            peakBytesPerSec = maxOf(avgBps, peakBps),
        )
    }
}
