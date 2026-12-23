package app.chalk.timer.data

import android.content.Context
import android.content.SharedPreferences
import app.chalk.timer.model.AltEmomBlock
import app.chalk.timer.model.AmrapBlock
import app.chalk.timer.model.Block
import app.chalk.timer.model.CountdownBlock
import app.chalk.timer.model.DeathByBlock
import app.chalk.timer.model.Interval
import app.chalk.timer.model.IntervalsBlock
import app.chalk.timer.model.StopwatchBlock
import app.chalk.timer.model.EmomBlock
import app.chalk.timer.model.ForTimeBlock
import app.chalk.timer.model.Mode
import app.chalk.timer.model.RestBlock
import app.chalk.timer.model.TabataBlock
import app.chalk.timer.model.Workout
import org.json.JSONArray
import org.json.JSONObject

data class Settings(
    val beeps: Boolean = true,
    val calls: Boolean = true,
    val prepSec: Int = 10,
    val keepScreenOn: Boolean = true,
    val rotate: Boolean = true,
    val vibrate: Boolean = true,
    val flash: Boolean = false,
)

/** Everything is kept in private app storage on the phone. Nothing is sent anywhere. */
class Store(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("chalk", Context.MODE_PRIVATE)

    fun loadSettings(): Settings = Settings(
        beeps = prefs.getBoolean("beeps", true),
        calls = prefs.getBoolean("calls", true),
        prepSec = prefs.getInt("prepSec", 10),
        keepScreenOn = prefs.getBoolean("keepScreenOn", true),
        rotate = prefs.getBoolean("rotate", true),
        vibrate = prefs.getBoolean("vibrate", true),
        flash = prefs.getBoolean("flash", false),
    )

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putBoolean("beeps", s.beeps).putBoolean("calls", s.calls)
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
    fun loadAltEmom() = prefs.getString("cfg_emom_alt", null)?.let { blockFromJson(JSONObject(it)) as? AltEmomBlock }
        ?: AltEmomBlock(everySec = 60, rounds = 12, names = listOf("", "", ""))
    fun loadDeathBy() = prefs.getString("cfg_deathby", null)?.let { blockFromJson(JSONObject(it)) as? DeathByBlock }
        ?: DeathByBlock(everySec = 60, startReps = 1, stepReps = 1, movement = "")
    fun loadIntervals() = prefs.getString("cfg_intervals", null)?.let { blockFromJson(JSONObject(it)) as? IntervalsBlock }
        ?: IntervalsBlock(listOf(Interval(40, 20), Interval(30, 30), Interval(20, 40)), repeats = 3)
    fun loadCountdown() = prefs.getString("cfg_countdown", null)?.let { blockFromJson(JSONObject(it)) as? CountdownBlock }
        ?: CountdownBlock(3 * 60)

    /** Which tab a setup screen was last on (EMOM: standard / alternating / deathby; Tabata: tabata / custom). */
    fun loadTab(screen: String, default: String): String = prefs.getString("tab_$screen", default) ?: default
    fun saveTab(screen: String, tab: String) { prefs.edit().putString("tab_$screen", tab).apply() }

    /**
     * Stopwatch and Countdown have their own get-ready switch (off unless you turn it on), separate
     * from the get-ready setting the other timers use. [tool] is "stopwatch" or "countdown".
     */
    fun toolPrep(tool: String): Boolean = prefs.getBoolean("prep_$tool", false)
    fun setToolPrep(tool: String, on: Boolean) { prefs.edit().putBoolean("prep_$tool", on).apply() }

    /** Android 13+: asked once for permission to show the running timer as a notification. */
    var askedNotifications: Boolean
        get() = prefs.getBoolean("askedNotif", false)
        set(v) { prefs.edit().putBoolean("askedNotif", v).apply() }

    fun saveBlock(b: Block) {
        val key = when (b) {
            is ForTimeBlock -> "cfg_fortime"
            is AmrapBlock -> "cfg_amrap"
            is EmomBlock -> "cfg_emom"
            is TabataBlock -> "cfg_tabata"
            is RestBlock -> return
            is AltEmomBlock -> "cfg_emom_alt"
            is DeathByBlock -> "cfg_deathby"
            is IntervalsBlock -> "cfg_intervals"
            is CountdownBlock -> "cfg_countdown"
            is StopwatchBlock -> return
        }
        prefs.edit().putString(key, blockToJson(b).toString()).apply()
    }

    /**
     * The last multi-part workout per timer (2 × EMOM, a Mix…), so it can be loaded back after leaving it.
     * Only one each, replaced by the next. Single timers are already remembered by [saveBlock].
     */
    fun saveLast(mode: Mode, w: Workout) {
        if (!w.isMix && !w.isRepeat) return
        val o = JSONObject().put("mix", w.isMix).put("blocks", JSONArray().apply { w.blocks.forEach { put(blockToJson(it)) } })
        prefs.edit().putString("last_${mode.name}", o.toString()).apply()
    }
    fun loadLast(mode: Mode): Workout? = runCatching {
        val o = JSONObject(prefs.getString("last_${mode.name}", null) ?: return null)
        val a = o.getJSONArray("blocks")
        val blocks = (0 until a.length()).mapNotNull { blockFromJson(a.getJSONObject(it)) }
        if (blocks.isEmpty() || blocks.size != a.length()) null else Workout(blocks, o.getBoolean("mix"))
    }.getOrNull()

    /** Old versions kept a workout log; it's no longer used, so remove it. */
    fun dropOldLog() { prefs.edit().remove("log").remove("cfg_mix").apply() }

    companion object {
        fun blockToJson(b: Block): JSONObject = when (b) {
            is ForTimeBlock -> JSONObject().put("t", "fortime").put("cap", b.capSec ?: -1).put("rounds", b.rounds)
            is AmrapBlock -> JSONObject().put("t", "amrap").put("cap", b.capSec)
            is EmomBlock -> JSONObject().put("t", "emom").put("every", b.everySec).put("rounds", b.rounds)
            is TabataBlock -> JSONObject().put("t", "tabata").put("work", b.workSec).put("rest", b.restSec)
                .put("rounds", b.rounds).put("sets", b.sets).put("setRest", b.setRestSec)
            is RestBlock -> JSONObject().put("t", "rest").put("sec", b.sec)
            is AltEmomBlock -> JSONObject().put("t", "emomalt").put("every", b.everySec).put("rounds", b.rounds)
                .put("names", JSONArray(b.names))
            is DeathByBlock -> JSONObject().put("t", "deathby").put("every", b.everySec).put("start", b.startReps)
                .put("step", b.stepReps).put("movement", b.movement)
            is IntervalsBlock -> JSONObject().put("t", "intervals").put("repeats", b.repeats)
                .put("items", JSONArray().apply { b.items.forEach { put(JSONObject().put("work", it.workSec).put("rest", it.restSec)) } })
            is StopwatchBlock -> JSONObject().put("t", "stopwatch")
            is CountdownBlock -> JSONObject().put("t", "countdown").put("sec", b.sec)
        }

        fun blockFromJson(o: JSONObject): Block? = when (o.optString("t")) {
            "fortime" -> ForTimeBlock(o.optInt("cap", -1).takeIf { it > 0 }, o.optInt("rounds", 1))
            "amrap" -> AmrapBlock(o.optInt("cap", 600))
            "emom" -> EmomBlock(o.optInt("every", 60), o.optInt("rounds", 10))
            "tabata" -> TabataBlock(o.optInt("work", 20), o.optInt("rest", 10), o.optInt("rounds", 8), o.optInt("sets", 1), o.optInt("setRest", 60))
            "rest" -> RestBlock(o.optInt("sec", 60))
            "emomalt" -> {
                val a = o.optJSONArray("names") ?: JSONArray()
                val names = (0 until a.length()).map { a.optString(it) }
                if (names.size < 2) null else AltEmomBlock(o.optInt("every", 60), o.optInt("rounds", 12), names)
            }
            "deathby" -> DeathByBlock(o.optInt("every", 60), o.optInt("start", 1), o.optInt("step", 1), o.optString("movement"))
            "intervals" -> {
                val a = o.optJSONArray("items") ?: JSONArray()
                val items = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                    .map { Interval(it.optInt("work", 20), it.optInt("rest", 10)) }
                if (items.isEmpty()) null else IntervalsBlock(items, o.optInt("repeats", 1))
            }
            "stopwatch" -> StopwatchBlock
            "countdown" -> CountdownBlock(o.optInt("sec", 180))
            else -> null
        }
    }
}
