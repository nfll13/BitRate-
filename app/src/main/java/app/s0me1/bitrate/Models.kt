package app.s0me1.bitrate

import java.io.File

enum class TestType {
    // Urutan enum = urutan eksekusi
    SEQ_WRITE,
    SEQ_READ,
    RAND_READ,
    RAND_WRITE,
    SUSTAINED_WRITE,
    RAM_TEST;

    val isRandom: Boolean get() = this == RAND_READ || this == RAND_WRITE
    val isStorage: Boolean get() = this != RAM_TEST
}

/** Urutan tampil di UI */
val displayOrder = listOf(
    TestType.SEQ_READ,
    TestType.SEQ_WRITE,
    TestType.RAND_READ,
    TestType.RAND_WRITE,
    TestType.SUSTAINED_WRITE,
    TestType.RAM_TEST,
)

val defaultSelectedTests = setOf(
    TestType.SEQ_READ,
    TestType.SEQ_WRITE,
    TestType.RAND_READ,
    TestType.RAND_WRITE,
    TestType.RAM_TEST,
)

data class Stat(
    val bytesPerSec: Double,
    val iops: Double = 0.0,
    val latencyUs: Double = 0.0,
    val peakBytesPerSec: Double = bytesPerSec,
    val minBytesPerSec: Double = bytesPerSec,
)

enum class Phase { IDLE, PREPARING, RUNNING, SYNCING }

sealed interface BenchEvent {
    data class Stage(val test: TestType, val phase: Phase) : BenchEvent
    data class Tick(
        val test: TestType,
        val fraction: Float,
        val bytesPerSec: Double,
        val iops: Double,
    ) : BenchEvent
    data class Done(val test: TestType, val stat: Stat) : BenchEvent
}

data class BenchConfig(
    val dir: File,
    val tests: Set<TestType>,
    val seqSizeMb: Int,
    val randFileMb: Int,
    val randSeconds: Int,
    val sustainedSeconds: Int,
    val threads: Int,
    val ramCache: Boolean,
)

enum class SpeedUnit {
    AUTO, MB, KB
}

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class AppLanguage(val nativeName: String) {
    SYSTEM("System"),
    ID("Indonesia"),
    EN("English"),
    ZH("简体中文"),
    RU("Русский"),
    JV("Basa Jawa"),
}

enum class BenchPreset(
    val seqMb: Int,
    val randMb: Int,
    val randSec: Int,
    val sustainedSec: Int,
    val threads: Int,
    val ramCache: Boolean,
) {
    QUICK(seqMb = 256, randMb = 128, randSec = 3, sustainedSec = 15, threads = 1, ramCache = false),
    STANDARD(seqMb = 512, randMb = 256, randSec = 5, sustainedSec = 30, threads = 4, ramCache = false),
    DEEP(seqMb = 2048, randMb = 1024, randSec = 10, sustainedSec = 60, threads = 8, ramCache = false),
}

data class AppSettings(
    val seqSizeMb: Int = 512,
    val randFileMb: Int = 256,
    val randSeconds: Int = 5,
    val sustainedSeconds: Int = 30,
    val threads: Int = 1,
    val ramCache: Boolean = false,
    val volumePath: String? = null,
    val unit: SpeedUnit = SpeedUnit.AUTO,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val keepScreenOn: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
)

data class TestResult(
    val id: Long,
    val timestamp: Long,
    val device: String,
    val volume: String,
    val seqSizeMb: Int,
    val randFileMb: Int,
    val randSeconds: Int,
    val sustainedSeconds: Int = 30,
    val threads: Int,
    val ramCache: Boolean,
    val stats: Map<TestType, Stat>,
)

data class RamSwapInfo(
    val ramTotal: Long,
    val ramUsed: Long,
    val ramAvail: Long,
    val pageCache: Long,
    val swapTotal: Long,
    val swapUsed: Long,
    val swapFree: Long,
) {
    val ramUsedFraction: Float
        get() = if (ramTotal <= 0L) 0f else (ramUsed.toFloat() / ramTotal).coerceIn(0f, 1f)
    val swapUsedFraction: Float
        get() = if (swapTotal <= 0L) 0f else (swapUsed.toFloat() / swapTotal).coerceIn(0f, 1f)
}
