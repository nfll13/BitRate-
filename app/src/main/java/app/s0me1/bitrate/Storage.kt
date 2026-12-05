package app.s0me1.bitrate

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import java.io.File

enum class VolKind {
    INTERNAL,
    EXTERNAL,
    SD_CARD,
    USB_DRIVE,
    EXTERNAL_SSD,
    EXTERNAL_HDD,
}

data class Vol(
    val kind: VolKind,
    val dir: File,
    val systemDescription: String? = null,
    val fsType: String? = null,
    val writable: Boolean = true,
) {
    val id: String
        get() = "${kind.name}:${dir.absolutePath}"

    fun matchesPath(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        if (dir.absolutePath == path) return true
        return try {
            dir.canonicalPath == File(path).canonicalPath
        } catch (_: Exception) {
            false
        }
    }

    fun label(strings: AppStrings): String {
        val base = when (kind) {
            VolKind.INTERNAL -> strings.internalStorage
            VolKind.EXTERNAL -> strings.externalStorage
            VolKind.SD_CARD -> strings.sdCardStorage
            VolKind.USB_DRIVE -> strings.usbDriveStorage
            VolKind.EXTERNAL_SSD -> strings.externalSsdStorage
            VolKind.EXTERNAL_HDD -> strings.externalHddStorage
        }
        val desc = systemDescription?.trim()
        return if (!desc.isNullOrEmpty() && kind != VolKind.INTERNAL && kind != VolKind.EXTERNAL &&
            !desc.equals(base, ignoreCase = true)
        ) {
            "$base ($desc)"
        } else {
            base
        }
    }
}

data class SpaceInfo(val total: Long, val free: Long) {
    val used: Long get() = (total - free).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (total <= 0L) 0f else (used.toFloat() / total).coerceIn(0f, 1f)
}

private data class MountEntry(val mountPoint: String, val fsType: String, val device: String)

private fun readMounts(): List<MountEntry> {
    val mounts = mutableListOf<MountEntry>()
    try {
        val f = File("/proc/mounts")
        if (f.canRead()) {
            f.forEachLine { line ->
                val parts = line.split(" ")
                if (parts.size >= 3) {
                    mounts += MountEntry(
                        device = parts[0],
                        mountPoint = parts[1],
                        fsType = parts[2],
                    )
                }
            }
        }
    } catch (_: Exception) {
    }
    return mounts.sortedByDescending { it.mountPoint.length }
}

private fun findFsType(path: String, mounts: List<MountEntry>): String? {
    val m = mounts.firstOrNull { path == it.mountPoint || path.startsWith(it.mountPoint + "/") }
    return m?.fsType
}

private fun classifyExternalKind(
    path: String,
    desc: String?,
    removable: Boolean,
    mounts: List<MountEntry>,
): VolKind {
    val combined = "${desc.orEmpty()} $path".lowercase()
    val mountDev = mounts.firstOrNull { path == it.mountPoint || path.startsWith(it.mountPoint + "/") }?.device?.lowercase().orEmpty()
    return when {
        "ssd" in combined || "nvme" in combined || "nvme" in mountDev -> VolKind.EXTERNAL_SSD
        "hdd" in combined || "hard disk" in combined -> VolKind.EXTERNAL_HDD
        "usb" in combined || "flash" in combined || "otg" in combined || "mass storage" in combined || "usb" in mountDev -> VolKind.USB_DRIVE
        removable || "sd" in combined || "mmcblk" in mountDev -> VolKind.SD_CARD
        else -> VolKind.EXTERNAL
    }
}

private fun normalizeDir(file: File): File {
    if (!file.exists()) {
        try {
            file.mkdirs()
        } catch (_: Exception) {
        }
    }
    return try {
        file.canonicalFile
    } catch (_: Exception) {
        file.absoluteFile
    }
}

private fun checkDirectoryWritable(dir: File): Boolean {
    return try {
        if (!dir.exists() && !dir.mkdirs()) return false
        if (dir.canWrite()) return true
        val probe = File(dir, ".bitrate_probe_${System.nanoTime()}")
        probe.writeText("1")
        val ok = probe.exists()
        probe.delete()
        ok
    } catch (_: Exception) {
        false
    }
}

/** Daftar lokasi tes lengkap: internal privat, penyimpanan bersama eksternal, kartu SD, USB, SSD/HDD eksternal. */
fun listVolumes(ctx: Context): List<Vol> {
    val mounts = readMounts()
    val sm = ctx.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
    val storageVols = try {
        sm?.storageVolumes.orEmpty()
    } catch (_: Exception) {
        emptyList()
    }

    val internalDir = normalizeDir(ctx.filesDir)

    val list = mutableListOf(
        Vol(
            kind = VolKind.INTERNAL,
            dir = internalDir,
            systemDescription = null,
            fsType = findFsType(internalDir.absolutePath, mounts),
            writable = true,
        )
    )

    val seenPaths = HashSet<String>().apply { add(internalDir.absolutePath) }

    try {
        ctx.getExternalFilesDirs(null).forEachIndexed { i, rawDir ->
            if (rawDir == null) return@forEachIndexed
            val state = try {
                Environment.getExternalStorageState(rawDir)
            } catch (_: Exception) {
                Environment.MEDIA_UNKNOWN
            }
            if (state != Environment.MEDIA_MOUNTED) return@forEachIndexed

            val f = normalizeDir(rawDir)
            val abs = f.absolutePath
            if (!seenPaths.add(abs)) return@forEachIndexed

            val writable = checkDirectoryWritable(f)

            val matchedSv = storageVols.firstOrNull { sv ->
                val svDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    sv.directory?.let { normalizeDir(it).absolutePath }
                } else {
                    null
                }
                val uuid = sv.uuid
                (svDir != null && (abs == svDir || abs.startsWith("$svDir/"))) ||
                    (!uuid.isNullOrBlank() && uuid in abs) ||
                    (i == 0 && sv.isPrimary)
            }

            val desc = try {
                matchedSv?.getDescription(ctx)
            } catch (_: Exception) {
                null
            }
            val removable = matchedSv?.isRemovable ?: try {
                Environment.isExternalStorageRemovable(f)
            } catch (_: Exception) {
                i > 0
            }

            val kind = if (i == 0 && !removable) {
                VolKind.EXTERNAL
            } else {
                classifyExternalKind(abs, desc, removable, mounts)
            }

            list += Vol(
                kind = kind,
                dir = f,
                systemDescription = desc,
                fsType = findFsType(abs, mounts),
                writable = writable,
            )
        }
    } catch (_: Exception) {
    }
    return list
}

/**
 * Menghapus file sementara sisa benchmark jika sebelumnya aplikasi terhenti paksa / force close.
 * Mencakup penyimpanan internal dan seluruh volume eksternal (SD Card / USB) yang tersedia.
 */
fun cleanupOrphanTempFiles(ctx: Context, extraDirs: List<File> = emptyList()) {
    val dirs = LinkedHashSet<File>()
    dirs += ctx.filesDir
    try {
        ctx.getExternalFilesDirs(null).filterNotNull().forEach { dirs += it }
    } catch (_: Exception) {
    }
    extraDirs.forEach { dirs += it }
    dirs.forEach { dir ->
        try {
            dir.listFiles()?.forEach { child ->
                if (!child.isFile) return@forEach
                val n = child.name
                val ours = ((n.startsWith("bitrate_") || n.startsWith("materialdisk_")) && n.endsWith(".tmp")) ||
                    n.startsWith(".bitrate_probe_")
                if (ours) {
                    try {
                        child.delete()
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (_: Exception) {
        }
    }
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
