package app.s0me1.bitrate

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

enum class VolKind { INTERNAL, SD_USB, EXTERNAL }

data class Vol(val kind: VolKind, val dir: File) {
    fun label(strings: AppStrings): String = when (kind) {
        VolKind.INTERNAL -> strings.internalStorage
        VolKind.SD_USB -> strings.externalSdUsb
        VolKind.EXTERNAL -> strings.externalStorage
    }
}

data class SpaceInfo(val total: Long, val free: Long) {
    val used: Long get() = (total - free).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (total <= 0L) 0f else (used.toFloat() / total).coerceIn(0f, 1f)
}

/** Daftar lokasi tes: internal + media eksternal (kartu SD / USB) bila terpasang. */
fun listVolumes(ctx: Context): List<Vol> {
    val list = mutableListOf(Vol(VolKind.INTERNAL, ctx.filesDir))
    try {
        ctx.getExternalFilesDirs(null).forEachIndexed { i, f ->
            if (i == 0 || f == null) return@forEachIndexed
            if (Environment.getExternalStorageState(f) != Environment.MEDIA_MOUNTED) return@forEachIndexed
            val removable = try {
                Environment.isExternalStorageRemovable(f)
            } catch (_: Exception) {
                true
            }
            list += Vol(if (removable) VolKind.SD_USB else VolKind.EXTERNAL, f)
        }
    } catch (_: Exception) {
    }
    return list
}

fun spaceOf(dir: File): SpaceInfo = try {
    val s = StatFs(dir.absolutePath)
    SpaceInfo(s.totalBytes, s.availableBytes)
} catch (_: Exception) {
    SpaceInfo(0L, 0L)
}

fun memoryInfo(ctx: Context): RamSwapInfo {
    var ramTotal = 0L
    var ramAvail = 0L
    try {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            ramTotal = mi.totalMem
            ramAvail = mi.availMem
        }
    } catch (_: Exception) {
    }

    var cachedBytes = 0L
    var buffersBytes = 0L
    var swapTotal = 0L
    var swapFree = 0L

    try {
        val memFile = File("/proc/meminfo")
        if (memFile.canRead()) {
            memFile.forEachLine { line ->
                val parts = line.split(":")
                if (parts.size == 2) {
                    val key = parts[0].trim()
                    val numStr = parts[1].trim().split(" ").firstOrNull() ?: "0"
                    val kb = numStr.toLongOrNull() ?: 0L
                    val bytes = kb * 1024L
                    when (key) {
                        "MemTotal" -> if (ramTotal <= 0L) ramTotal = bytes
                        "MemAvailable" -> if (ramAvail <= 0L) ramAvail = bytes
                        "Cached" -> cachedBytes = bytes
                        "Buffers" -> buffersBytes = bytes
                        "SwapTotal" -> swapTotal = bytes
                        "SwapFree" -> swapFree = bytes
                    }
                }
            }
        }
    } catch (_: Exception) {
    }

    val ramUsed = (ramTotal - ramAvail).coerceAtLeast(0L)
    val swapUsed = (swapTotal - swapFree).coerceAtLeast(0L)
    return RamSwapInfo(
        ramTotal = ramTotal,
        ramUsed = ramUsed,
        ramAvail = ramAvail,
        pageCache = cachedBytes + buffersBytes,
        swapTotal = swapTotal,
        swapUsed = swapUsed,
        swapFree = swapFree,
    )
}
