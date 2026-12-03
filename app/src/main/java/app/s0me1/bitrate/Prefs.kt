package app.s0me1.bitrate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

private inline fun <reified T : Enum<T>> enumOr(name: String?, def: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: def

class SettingsStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            seqSizeMb = sp.getInt("seq", d.seqSizeMb),
            randFileMb = sp.getInt("randFile", d.randFileMb),
            randSeconds = sp.getInt("randSec", d.randSeconds),
            threads = sp.getInt("threads", d.threads),
            syncWrites = sp.getBoolean("sync", d.syncWrites),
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
            .putInt("threads", s.threads)
            .putBoolean("sync", s.syncWrites)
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
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(list: List<TestResult>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        sp.edit().putString("items", arr.toString()).apply()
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
            .put("threads", r.threads)
            .put("sync", r.syncWrites)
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
                )
            }
        }
        return TestResult(
            id = o.getLong("id"),
            timestamp = o.getLong("ts"),
            device = o.optString("device"),
            volume = o.optString("volume"),
            seqSizeMb = o.optInt("seq"),
            randFileMb = o.optInt("randFile"),
            randSeconds = o.optInt("randSec"),
            threads = o.optInt("threads", 1),
            syncWrites = o.optBoolean("sync", true),
            stats = stats,
        )
    }
}
