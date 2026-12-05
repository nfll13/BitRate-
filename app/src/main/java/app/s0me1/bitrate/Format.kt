package app.s0me1.bitrate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val MIB = 1024.0 * 1024.0
const val GIB = 1024.0 * MIB

private fun f(fmt: String, v: Double): String = String.format(Locale.getDefault(), fmt, v)

/** Mengembalikan pasangan (angka, satuan) sesuai pilihan satuan. 1 MB = 1024 KB. */
fun speedParts(bytesPerSec: Double, unit: SpeedUnit): Pair<String, String> {
    if (unit == SpeedUnit.AUTO && bytesPerSec >= GIB) {
        val gb = bytesPerSec / GIB
        return (if (gb >= 100) f("%,.0f", gb) else f("%.2f", gb)) to "GB/s"
    }
    val useMb = when (unit) {
        SpeedUnit.MB -> true
        SpeedUnit.KB -> false
        SpeedUnit.AUTO -> bytesPerSec >= MIB
    }
    return if (useMb) {
        val v = bytesPerSec / MIB
        (if (v >= 100) f("%,.0f", v) else f("%.1f", v)) to "MB/s"
    } else {
        f("%,.0f", bytesPerSec / 1024.0) to "KB/s"
    }
}

fun speedInline(bytesPerSec: Double, unit: SpeedUnit): String {
    val (v, u) = speedParts(bytesPerSec, unit)
    return "$v $u"
}

fun fmtIops(iops: Double): String = f("%,.0f", iops)

fun fmtLatency(us: Double): String =
    if (us >= 1000) f("%.2f", us / 1000.0) + " ms" else f("%.0f", us) + " µs"

fun fmtMb(mb: Int): String = if (mb >= 1024 && mb % 1024 == 0) "${mb / 1024} GB" else "$mb MB"

fun fmtBytes(b: Long): String {
    val gb = b / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1) f("%.1f", gb) + " GB" else f("%.0f", b / MIB) + " MB"
}

fun fmtDate(ts: Long, langTag: String): String =
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale.forLanguageTag(langTag)).format(Date(ts))

/** Label perkiraan kelas kecepatan. */
fun rate(test: TestType, s: Stat, strings: AppStrings): String {
    val mb = s.bytesPerSec / MIB
    return when (test) {
        TestType.SEQ_READ -> pick(mb, 150.0, 500.0, 1200.0, strings)
        TestType.SEQ_WRITE -> pick(mb, 80.0, 250.0, 700.0, strings)
        TestType.RAND_READ -> pick(s.iops, 6000.0, 20000.0, 50000.0, strings)
        TestType.RAND_WRITE -> pick(s.iops, 1500.0, 5000.0, 15000.0, strings)
        TestType.SUSTAINED_WRITE -> pick(mb, 60.0, 200.0, 600.0, strings)
        TestType.RAM_TEST -> pick(mb, 4000.0, 10000.0, 20000.0, strings)
    }
}

private fun pick(v: Double, a: Double, b: Double, c: Double, strings: AppStrings): String = when {
    v < a -> strings.rateSlow
    v < b -> strings.rateModerate
    v < c -> strings.rateFast
    else -> strings.rateVeryFast
}

/** Estimasi kelas flash storage dari hasil tes sekuensial & acak. */
fun estimateStorageTier(stats: Map<TestType, Stat>): String? {
    val seqW = stats[TestType.SEQ_WRITE]?.bytesPerSec?.div(MIB)
    val seqR = stats[TestType.SEQ_READ]?.bytesPerSec?.div(MIB)
    val ref = seqW ?: seqR ?: return null
    return when {
        seqW != null -> when {
            seqW >= 1800.0 -> "UFS 4.0"
            seqW >= 750.0 -> "UFS 3.1"
            seqW >= 350.0 -> "UFS 3.0"
            seqW >= 140.0 -> "UFS 2.1 / 2.2"
            seqW >= 60.0 -> "eMMC 5.1"
            else -> "SD / eMMC"
        }
        else -> when {
            ref >= 2800.0 -> "UFS 4.0"
            ref >= 1400.0 -> "UFS 3.0 / 3.1"
            ref >= 550.0 -> "UFS 2.1 / 2.2"
            ref >= 150.0 -> "eMMC 5.1"
            else -> "SD / eMMC"
        }
    }
}

fun buildShareText(
    device: String,
    volume: String,
    stats: Map<TestType, Stat>,
    unit: SpeedUnit,
    strings: AppStrings,
): String = buildString {
    appendLine(strings.shareHeader)
    appendLine(strings.shareDevice(device))
    appendLine(strings.shareStorage(volume))
    estimateStorageTier(stats)?.let { tier ->
        appendLine("${strings.estClassLabel}: $tier")
    }
    appendLine()
    displayOrder.forEach { t ->
        val s = stats[t] ?: return@forEach
        val (v, u) = speedParts(s.bytesPerSec, unit)
        append("${strings.testTitle(t)}: $v $u")
        when {
            t.isRandom -> append(" (${fmtIops(s.iops)} IOPS, ${fmtLatency(s.latencyUs)})")
            t == TestType.SUSTAINED_WRITE -> append(" (${strings.peakLabel(speedInline(s.peakBytesPerSec, unit))}, ${strings.stabilityLabel(speedInline(s.minBytesPerSec, unit))})")
            else -> append(" (${strings.peakLabel(speedInline(s.peakBytesPerSec, unit))})")
        }
        appendLine()
    }
    append("\n${strings.shareTestedWith}")
}

fun shareText(ctx: Context, text: String, chooserTitle: String) {
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    ctx.startActivity(Intent.createChooser(i, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("MaterialDisk", text))
}
