package app.chalk.timer.model

import java.util.Locale

enum class Mode(val title: String, val tag: String) {
    FOR_TIME("For Time", "FOR TIME"),
    AMRAP("AMRAP", "AMRAP"),
    EMOM("EMOM", "EMOM"),
    TABATA("Tabata", "TABATA"),
    MIX("Mix", "MIX"),
    REST("Rest", "REST"),
    STOPWATCH("Stopwatch", "STOPWATCH"),
    COUNTDOWN("Countdown", "COUNTDOWN"),
}

/** One timer in a workout. A plain workout has one block; a Mix has several. */
sealed interface Block {
    val mode: Mode
}

data class ForTimeBlock(val capSec: Int?, val rounds: Int) : Block {
    override val mode get() = Mode.FOR_TIME
}

data class AmrapBlock(val capSec: Int) : Block {
    override val mode get() = Mode.AMRAP
}

data class EmomBlock(val everySec: Int, val rounds: Int) : Block {
    override val mode get() = Mode.EMOM
}

data class TabataBlock(
    val workSec: Int,
    val restSec: Int,
    val rounds: Int,
    val sets: Int,
    val setRestSec: Int,
) : Block {
    override val mode get() = Mode.TABATA
}

data class RestBlock(val sec: Int) : Block {
    override val mode get() = Mode.REST
}

/** EMOM where each round is the next movement in turn: A, B, C, A, B, C… Blank names show their letter. */
data class AltEmomBlock(val everySec: Int, val rounds: Int, val names: List<String>) : Block {
    override val mode get() = Mode.EMOM
    fun slot(round: Int): Int = (round - 1) % names.size
    fun letter(round: Int): String = ('A' + slot(round)).toString()
    fun label(round: Int): String = names[slot(round)].trim().ifEmpty { "Round ${letter(round)}" }
}

/**
 * Death by: every [everySec], [startReps] reps, then [stepReps] more each round, until you can't
 * finish them in time. It runs until you stop it (up to [MAX_ROUNDS]).
 */
data class DeathByBlock(val everySec: Int, val startReps: Int, val stepReps: Int, val movement: String) : Block {
    override val mode get() = Mode.EMOM
    fun reps(round: Int): Int = startReps + (round - 1) * stepReps
    /** Reps done over the first [rounds] full rounds. */
    fun totalReps(rounds: Int): Int = (1..rounds).sumOf { reps(it) }
    companion object { const val MAX_ROUNDS = 99 }
}

/** One custom interval: [workSec] of work then [restSec] of rest (rest may be 0). */
data class Interval(val workSec: Int, val restSec: Int)

/** Your own intervals, each with its own work and rest, the whole list done [repeats] times. */
data class IntervalsBlock(val items: List<Interval>, val repeats: Int) : Block {
    override val mode get() = Mode.TABATA
}

/** Counts up with laps until you stop it. */
data object StopwatchBlock : Block {
    override val mode get() = Mode.STOPWATCH
}

/** A single count-down. */
data class CountdownBlock(val sec: Int) : Block {
    override val mode get() = Mode.COUNTDOWN
}

/**
 * A workout. Mix: any blocks in any order. Otherwise one timer type, possibly repeated
 * ("2 × AMRAP") with optional rests between, e.g. [AMRAP, Rest, AMRAP].
 */
data class Workout(val blocks: List<Block>, val isMix: Boolean) {
    val mode: Mode get() = if (isMix) Mode.MIX else blocks.first().mode

    /** The timers themselves, without the rests between them. */
    val workBlocks: List<Block> get() = blocks.filter { it !is RestBlock }

    /** Several of the same timer (not a Mix). */
    val isRepeat: Boolean get() = !isMix && workBlocks.size > 1

    /** 1-based number of the block at [blockIndex] among the timers (rests not counted). */
    fun workNumber(blockIndex: Int): Int = blocks.take(blockIndex + 1).count { it !is RestBlock }

    /** Total planned length in seconds, or null if open-ended (For Time with no cap). */
    val totalSec: Int?
        get() {
            var sum = 0
            for (b in blocks) sum += b.totalSec() ?: return null
            return sum
        }

    /** Short header line, e.g. "AMRAP · 20:00". */
    val header: String
        get() = if (isMix) {
            "MIX · " + (totalSec?.let { fmt(it) } ?: "${blocks.size} blocks")
        } else if (isRepeat) {
            "${workBlocks.size} × ${mode.tag}" + (totalSec?.let { " · " + fmt(it) } ?: "")
        } else {
            val b = blocks.first()
            val d = b.headerDetail()
            when {
                b is DeathByBlock -> d
                b is IntervalsBlock -> "INTERVALS · " + fmt(b.totalSec() ?: 0)
                d.isEmpty() -> b.mode.tag
                else -> b.mode.tag + " · " + d
            }
        }

    val detail: String
        get() = if (isMix) "${blocks.size} blocks" else blocks.first().describe()
}

fun Block.totalSec(): Int? = when (this) {
    is ForTimeBlock -> capSec
    is AmrapBlock -> capSec
    is EmomBlock -> everySec * rounds
    is TabataBlock -> sets * rounds * (workSec + restSec) + (sets - 1) * setRestSec
    is RestBlock -> sec
    is AltEmomBlock -> everySec * rounds
    is DeathByBlock -> null
    is IntervalsBlock -> repeats * items.sumOf { it.workSec + it.restSec }
    is StopwatchBlock -> null
    is CountdownBlock -> sec
}

fun Block.describe(): String = when (this) {
    is ForTimeBlock -> capSec?.let { "Cap ${fmt(it)}" } ?: "No cap"
    is AmrapBlock -> "Cap ${fmt(capSec)}"
    is EmomBlock -> "${fmtMin(everySec)} × $rounds"
    is TabataBlock -> "$workSec/$restSec × $rounds" + if (sets > 1) " × $sets sets" else ""
    is RestBlock -> "Rest"
    is AltEmomBlock -> "${fmtMin(everySec)} × $rounds · " + names.indices.joinToString("/") { ('A' + it).toString() }
    is DeathByBlock -> "Death by" + (movement.trim().takeIf { it.isNotEmpty() }?.let { " $it" } ?: "")
    is IntervalsBlock -> "${items.size} intervals" + if (repeats > 1) " × $repeats" else ""
    is StopwatchBlock -> "Stopwatch"
    is CountdownBlock -> fmt(sec)
}

fun Block.headerDetail(): String = when (this) {
    is ForTimeBlock -> capSec?.let { "CAP ${fmt(it)}" } ?: "NO CAP"
    is AmrapBlock -> fmt(capSec)
    is EmomBlock -> "${fmtMin(everySec)} × $rounds"
    is TabataBlock -> "$workSec/$restSec × $rounds" + if (sets > 1) " × $sets" else ""
    is RestBlock -> fmt(sec)
    is AltEmomBlock -> "${fmtMin(everySec)} × $rounds"
    is DeathByBlock -> "DEATH BY" + (movement.trim().takeIf { it.isNotEmpty() }?.let { " " + it.uppercase() } ?: "")
    is IntervalsBlock -> "${items.size} INTERVALS" + if (repeats > 1) " × $repeats" else ""
    is StopwatchBlock -> ""
    is CountdownBlock -> fmt(sec)
}

/** m:ss, or h:mm:ss for an hour or more. */
fun fmt(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
    else String.format(Locale.ROOT, "%d:%02d", m, sec)
}

/** EMOM rounds stay in minutes even past the hour (99:00, not 1:39:00), like the Min buttons that set them. */
fun fmtMin(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

fun fmtMs(ms: Long): String = fmt((ms / 1000).toInt())
