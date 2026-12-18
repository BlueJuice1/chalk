package app.chalk.timer.model

import java.util.Locale

enum class Mode(val title: String, val tag: String) {
    FOR_TIME("For Time", "FOR TIME"),
    AMRAP("AMRAP", "AMRAP"),
    EMOM("EMOM", "EMOM"),
    TABATA("Tabata", "TABATA"),
    MIX("Mix", "MIX"),
    REST("Rest", "REST"),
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
            b.mode.tag + " · " + b.headerDetail()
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
}

fun Block.describe(): String = when (this) {
    is ForTimeBlock -> capSec?.let { "Cap ${fmt(it)}" } ?: "No cap"
    is AmrapBlock -> "Cap ${fmt(capSec)}"
    is EmomBlock -> "${fmt(everySec)} × $rounds"
    is TabataBlock -> "$workSec/$restSec × $rounds" + if (sets > 1) " × $sets sets" else ""
    is RestBlock -> "Rest"
}

fun Block.headerDetail(): String = when (this) {
    is ForTimeBlock -> capSec?.let { "CAP ${fmt(it)}" } ?: "NO CAP"
    is AmrapBlock -> fmt(capSec)
    is EmomBlock -> "${fmt(everySec)} × $rounds"
    is TabataBlock -> "$workSec/$restSec × $rounds" + if (sets > 1) " × $sets" else ""
    is RestBlock -> fmt(sec)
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

fun fmtMs(ms: Long): String = fmt((ms / 1000).toInt())
