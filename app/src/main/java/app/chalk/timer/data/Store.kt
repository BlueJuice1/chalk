package app.chalk.timer.data

import android.content.Context
import android.content.SharedPreferences
import app.chalk.timer.model.AmrapBlock
import app.chalk.timer.model.Block
import app.chalk.timer.model.EmomBlock
import app.chalk.timer.model.ForTimeBlock
import app.chalk.timer.model.RestBlock
import app.chalk.timer.model.TabataBlock
import org.json.JSONArray
import org.json.JSONObject

data class Settings(
    val beeps: Boolean = true,
    val voice: Boolean = true,
    val calls: Boolean = true,
    val prepSec: Int = 10,
    val keepScreenOn: Boolean = true,
    val rotate: Boolean = true,
    val vibrate: Boolean = true,
    val flash: Boolean = false,
)

data class LogEntry(
    val timestamp: Long,
    val mode: String,
    val title: String,
    val detail: String,
    val result: String,
    val durationSec: Int,
    val notes: String,
)

/** Everything is kept in private app storage on the phone. Nothing is sent anywhere. */
class Store(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("chalk", Context.MODE_PRIVATE)

    fun loadSettings(): Settings = Settings(
        beeps = prefs.getBoolean("beeps", true),
        voice = prefs.getBoolean("voice", true),
        calls = prefs.getBoolean("calls", true),
        prepSec = prefs.getInt("prepSec", 10),
        keepScreenOn = prefs.getBoolean("keepScreenOn", true),
        rotate = prefs.getBoolean("rotate", true),
        vibrate = prefs.getBoolean("vibrate", true),
        flash = prefs.getBoolean("flash", false),
    )

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putBoolean("beeps", s.beeps).putBoolean("voice", s.voice).putBoolean("calls", s.calls)
            .putInt("prepSec", s.prepSec).putBoolean("keepScreenOn", s.keepScreenOn)
            .putBoolean("rotate", s.rotate).putBoolean("vibrate", s.vibrate).putBoolean("flash", s.flash)
            .apply()
    }

    // ---- Last-used setup for each timer, so the setup screens remember your numbers ----

    fun loadForTime() = prefs.getString("cfg_fortime", null)?.let { blockFromJson(JSONObject(it)) as? ForTimeBlock }
        ?: ForTimeBlock(capSec = 10 * 60, rounds = 3)
    fun loadAmrap() = prefs.getString("cfg_amrap", null)?.let { blockFromJson(JSONObject(it)) as? AmrapBlock }
        ?: AmrapBlock(capSec = 20 * 60)
    fun loadEmom() = prefs.getString("cfg_emom", null)?.let { blockFromJson(JSONObject(it)) as? EmomBlock }
        ?: EmomBlock(everySec = 60, rounds = 12)
    fun loadTabata() = prefs.getString("cfg_tabata", null)?.let { blockFromJson(JSONObject(it)) as? TabataBlock }
        ?: TabataBlock(workSec = 20, restSec = 10, rounds = 8, sets = 1, setRestSec = 60)
    fun loadMix(): List<Block> = prefs.getString("cfg_mix", null)?.let { s ->
        val a = JSONArray(s)
        (0 until a.length()).mapNotNull { blockFromJson(a.getJSONObject(it)) }
    }?.takeIf { it.isNotEmpty() } ?: listOf(
        EmomBlock(60, 10), RestBlock(120), AmrapBlock(12 * 60), RestBlock(120), TabataBlock(20, 10, 8, 1, 60),
    )

    fun saveBlock(b: Block) {
        val key = when (b) {
            is ForTimeBlock -> "cfg_fortime"
            is AmrapBlock -> "cfg_amrap"
            is EmomBlock -> "cfg_emom"
            is TabataBlock -> "cfg_tabata"
            is RestBlock -> return
        }
        prefs.edit().putString(key, blockToJson(b).toString()).apply()
    }

    fun saveMix(blocks: List<Block>) {
        val a = JSONArray()
        blocks.forEach { a.put(blockToJson(it)) }
        prefs.edit().putString("cfg_mix", a.toString()).apply()
    }

    // ---- Workout log ----

    fun loadLog(): List<LogEntry> {
        val a = JSONArray(prefs.getString("log", "[]"))
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            LogEntry(
                timestamp = o.getLong("ts"),
                mode = o.optString("mode"),
                title = o.optString("title"),
                detail = o.optString("detail"),
                result = o.optString("result"),
                durationSec = o.optInt("dur"),
                notes = o.optString("notes"),
            )
        }.sortedByDescending { it.timestamp }
    }

    fun saveLog(entries: List<LogEntry>) {
        val a = JSONArray()
        entries.forEach { e ->
            a.put(
                JSONObject()
                    .put("ts", e.timestamp).put("mode", e.mode).put("title", e.title).put("detail", e.detail)
                    .put("result", e.result).put("dur", e.durationSec).put("notes", e.notes),
            )
        }
        prefs.edit().putString("log", a.toString()).apply()
    }

    fun addLog(e: LogEntry) = saveLog(listOf(e) + loadLog())

    fun deleteLog(e: LogEntry) = saveLog(loadLog().filterNot { it == e })

    companion object {
        fun blockToJson(b: Block): JSONObject = when (b) {
            is ForTimeBlock -> JSONObject().put("t", "fortime").put("cap", b.capSec ?: -1).put("rounds", b.rounds)
            is AmrapBlock -> JSONObject().put("t", "amrap").put("cap", b.capSec)
            is EmomBlock -> JSONObject().put("t", "emom").put("every", b.everySec).put("rounds", b.rounds)
            is TabataBlock -> JSONObject().put("t", "tabata").put("work", b.workSec).put("rest", b.restSec)
                .put("rounds", b.rounds).put("sets", b.sets).put("setRest", b.setRestSec)
            is RestBlock -> JSONObject().put("t", "rest").put("sec", b.sec)
        }

        fun blockFromJson(o: JSONObject): Block? = when (o.optString("t")) {
            "fortime" -> ForTimeBlock(o.optInt("cap", -1).takeIf { it > 0 }, o.optInt("rounds", 1))
            "amrap" -> AmrapBlock(o.optInt("cap", 600))
            "emom" -> EmomBlock(o.optInt("every", 60), o.optInt("rounds", 10))
            "tabata" -> TabataBlock(o.optInt("work", 20), o.optInt("rest", 10), o.optInt("rounds", 8), o.optInt("sets", 1), o.optInt("setRest", 60))
            "rest" -> RestBlock(o.optInt("sec", 60))
            else -> null
        }
    }
}
