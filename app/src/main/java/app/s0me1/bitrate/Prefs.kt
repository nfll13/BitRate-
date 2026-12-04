package app.s0me1.bitrate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private inline fun <reified T : Enum<T>> enumOr(name: String?, def: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: def

class SettingsStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val d = AppSettings()
        val hasRamCache = sp.contains("ramCache")
        val ramCache = if (hasRamCache) {
            sp.getBoolean("ramCache", d.ramCache)
        } else {
            !sp.getBoolean("sync", true)
        }
        return AppSettings(
            seqSizeMb = sp.getInt("seq", d.seqSizeMb),
            randFileMb = sp.getInt("randFile", d.randFileMb),
            randSeconds = sp.getInt("randSec", d.randSeconds),
            sustainedSeconds = sp.getInt("sustainedSec", d.sustainedSeconds),
            threads = sp.getInt("threads", d.threads),
            ramCache = ramCache,
            volumePath = sp.getString("volume", null),
            unit = enumOr(sp.getString("unit", null), d.unit),
            theme = enumOr(sp.getString("theme", null), d.theme),
            dynamicColor = sp.getBoolean("dynamic", d.dynamicColor),
            keepScreenOn = sp.getBoolean("keepOn", d.keepScreenOn),
            language = enumOr(sp.getString("lang", null), d.language),
        )
    }

    fun save(s: AppSettings) {
        sp.edit()
            .putInt("seq", s.seqSizeMb)
            .putInt("randFile", s.randFileMb)
            .putInt("randSec", s.randSeconds)
            .putInt("sustainedSec", s.sustainedSeconds)
            .putInt("threads", s.threads)
            .putBoolean("ramCache", s.ramCache)
            .putBoolean("sync", !s.ramCache)
            .putString("volume", s.volumePath)
            .putString("unit", s.unit.name)
            .putString("theme", s.theme.name)
            .putBoolean("dynamic", s.dynamicColor)
            .putBoolean("keepOn", s.keepScreenOn)
            .putString("lang", s.language.name)
            .apply()
    }
}

class HistoryStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun load(): List<TestResult> {
        val raw = sp.getString("items", null) ?: return emptyList()
        return parseJsonArray(raw)
    }

    fun save(list: List<TestResult>) {
        sp.edit().putString("items", exportJson(list, pretty = false)).apply()
    }

    companion object {
        fun exportJson(list: List<TestResult>, pretty: Boolean = true): String {
            val arr = JSONArray()
            list.forEach { arr.put(toJson(it)) }
            return if (pretty) arr.toString(2) else arr.toString()
        }

        fun parseJsonArray(raw: String): List<TestResult> {
            return try {
                val trimmed = raw.trim()
                val arr = if (trimmed.startsWith("{")) {
                    JSONObject(trimmed).optJSONArray("items") ?: return emptyList()
                } else {
                    JSONArray(trimmed)
                }
                (0 until arr.length()).mapNotNull { i ->
                    try {
                        parse(arr.getJSONObject(i))
                    } catch (_: Exception) {
                        null
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun exportCsv(list: List<TestResult>): String = buildString {
            appendLine(
                "id,timestamp,date_iso,device,volume," +
                    "seq_read_mb_s,seq_write_mb_s," +
                    "rand_read_mb_s,rand_read_iops,rand_read_lat_us," +
                    "rand_write_mb_s,rand_write_iops,rand_write_lat_us," +
                    "sustained_write_mb_s,sustained_min_mb_s," +
                    "ram_bandwidth_mb_s," +
                    "seq_size_mb,rand_file_mb,rand_sec,sustained_sec,threads,ram_cache"
            )
            val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            fun esc(v: String): String { val q = '"'; return "$q${v.replace("$q", "$q$q")}$q" }
            fun mb(s: Stat?): String = if (s == null) "" else String.format(Locale.US, "%.2f", s.bytesPerSec / MIB)
            fun minMb(s: Stat?): String = if (s == null) "" else String.format(Locale.US, "%.2f", s.minBytesPerSec / MIB)
            fun num(v: Double?): String = if (v == null) "" else String.format(Locale.US, "%.2f", v)

            list.forEach { r ->
                val sr = r.stats[TestType.SEQ_READ]
                val sw = r.stats[TestType.SEQ_WRITE]
                val rr = r.stats[TestType.RAND_READ]
                val rw = r.stats[TestType.RAND_WRITE]
                val sus = r.stats[TestType.SUSTAINED_WRITE]
                val ram = r.stats[TestType.RAM_TEST]
                appendLine(
                    listOf(
                        r.id.toString(),
                        r.timestamp.toString(),
                        esc(iso.format(Date(r.timestamp))),
                        esc(r.device),
                        esc(r.volume),
                        mb(sr),
                        mb(sw),
                        mb(rr),
                        num(rr?.iops),
                        num(rr?.latencyUs),
                        mb(rw),
                        num(rw?.iops),
                        num(rw?.latencyUs),
                        mb(sus),
                        minMb(sus),
                        mb(ram),
                        r.seqSizeMb.toString(),
                        r.randFileMb.toString(),
                        r.randSeconds.toString(),
                        r.sustainedSeconds.toString(),
                        r.threads.toString(),
                        r.ramCache.toString(),
                    ).joinToString(",")
                )
            }
        }

        private fun toJson(r: TestResult): JSONObject {
            val stats = JSONObject()
            r.stats.forEach { (t, s) ->
                stats.put(
                    t.name,
                    JSONObject()
                        .put("bps", s.bytesPerSec)
                        .put("iops", s.iops)
                        .put("lat", s.latencyUs)
                        .put("peak", s.peakBytesPerSec)
                        .put("min", s.minBytesPerSec)
                )
            }
            return JSONObject()
                .put("id", r.id)
                .put("ts", r.timestamp)
                .put("device", r.device)
                .put("volume", r.volume)
                .put("seq", r.seqSizeMb)
                .put("randFile", r.randFileMb)
                .put("randSec", r.randSeconds)
                .put("sustainedSec", r.sustainedSeconds)
                .put("threads", r.threads)
                .put("ramCache", r.ramCache)
                .put("sync", !r.ramCache)
                .put("stats", stats)
        }

        private fun parse(o: JSONObject): TestResult {
            val stats = LinkedHashMap<TestType, Stat>()
            val so = o.getJSONObject("stats")
            TestType.entries.forEach { t ->
                if (so.has(t.name)) {
                    val j = so.getJSONObject(t.name)
                    val bps = j.getDouble("bps")
                    stats[t] = Stat(
                        bytesPerSec = bps,
                        iops = j.optDouble("iops", 0.0),
                        latencyUs = j.optDouble("lat", 0.0),
                        peakBytesPerSec = j.optDouble("peak", bps),
                        minBytesPerSec = j.optDouble("min", bps),
                    )
                }
            }
            val ramCache = if (o.has("ramCache")) {
                o.getBoolean("ramCache")
            } else {
                !o.optBoolean("sync", true)
            }
            return TestResult(
                id = o.getLong("id"),
                timestamp = o.getLong("ts"),
                device = o.optString("device"),
                volume = o.optString("volume"),
                seqSizeMb = o.optInt("seq", 512),
                randFileMb = o.optInt("randFile", 256),
                randSeconds = o.optInt("randSec", 5),
                sustainedSeconds = o.optInt("sustainedSec", 30),
                threads = o.optInt("threads", 1),
                ramCache = ramCache,
                stats = stats,
            )
        }
    }
}
