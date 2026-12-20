package app.chalk.timer.engine

import app.chalk.timer.model.AltEmomBlock
import app.chalk.timer.model.AmrapBlock
import app.chalk.timer.model.Block
import app.chalk.timer.model.CountdownBlock
import app.chalk.timer.model.DeathByBlock
import app.chalk.timer.model.IntervalsBlock
import app.chalk.timer.model.StopwatchBlock
import app.chalk.timer.model.EmomBlock
import app.chalk.timer.model.ForTimeBlock
import app.chalk.timer.model.RestBlock
import app.chalk.timer.model.TabataBlock
import app.chalk.timer.model.Workout

enum class Phase { PREP, WORK, REST, SET_REST }

/**
 * One continuous stretch of the clock. [durationMs] null means open-ended
 * (For Time with no cap): it only ends when the athlete taps Finish.
 */
data class Segment(
    val blockIndex: Int,
    val block: Block?,
    val phase: Phase,
    val durationMs: Long?,
    val round: Int,
    val rounds: Int,
    val set: Int = 1,
    val sets: Int = 1,
)

fun buildTimeline(workout: Workout, prepSec: Int): List<Segment> {
    val out = mutableListOf<Segment>()
    if (prepSec > 0) out += Segment(-1, null, Phase.PREP, prepSec * 1000L, 0, 0)
    workout.blocks.forEachIndexed { i, b ->
        when (b) {
            is ForTimeBlock -> out += Segment(i, b, Phase.WORK, b.capSec?.let { it * 1000L }, 1, b.rounds)
            is AmrapBlock -> out += Segment(i, b, Phase.WORK, b.capSec * 1000L, 1, 1)
            is EmomBlock -> for (r in 1..b.rounds) out += Segment(i, b, Phase.WORK, b.everySec * 1000L, r, b.rounds)
            is TabataBlock -> for (s in 1..b.sets) {
                for (r in 1..b.rounds) {
                    out += Segment(i, b, Phase.WORK, b.workSec * 1000L, r, b.rounds, s, b.sets)
                    if (b.restSec > 0) out += Segment(i, b, Phase.REST, b.restSec * 1000L, r, b.rounds, s, b.sets)
                }
                if (s < b.sets && b.setRestSec > 0) {
                    out += Segment(i, b, Phase.SET_REST, b.setRestSec * 1000L, b.rounds, b.rounds, s, b.sets)
                }
            }
            is RestBlock -> out += Segment(i, b, Phase.REST, b.sec * 1000L, 1, 1)
            is AltEmomBlock -> for (r in 1..b.rounds) out += Segment(i, b, Phase.WORK, b.everySec * 1000L, r, b.rounds)
            is DeathByBlock -> for (r in 1..DeathByBlock.MAX_ROUNDS) {
                out += Segment(i, b, Phase.WORK, b.everySec * 1000L, r, DeathByBlock.MAX_ROUNDS)
            }
            // round = which interval in the list, set = which time through the list.
            is IntervalsBlock -> for (s in 1..b.repeats) {
                b.items.forEachIndexed { k, it ->
                    out += Segment(i, b, Phase.WORK, it.workSec * 1000L, k + 1, b.items.size, s, b.repeats)
                    if (it.restSec > 0) out += Segment(i, b, Phase.REST, it.restSec * 1000L, k + 1, b.items.size, s, b.repeats)
                }
            }
            is StopwatchBlock -> out += Segment(i, b, Phase.WORK, null, 1, 1)
            is CountdownBlock -> out += Segment(i, b, Phase.WORK, b.sec * 1000L, 1, 1)
        }
    }
    return out
}

sealed interface TimerEvent {
    /** A new segment began (index into the timeline). */
    data class SegmentStarted(val index: Int, val segment: Segment) : TimerEvent
    /** n seconds left in a timed segment (3, 2, 1). */
    data class CountdownTick(val secondsLeft: Int, val segment: Segment) : TimerEvent
    data object Halfway : TimerEvent
    data object OneMinuteLeft : TimerEvent
    data object Finished : TimerEvent
}

/**
 * Clock for one workout. All times are taken from a monotonic clock passed in by
 * the caller (SystemClock.elapsedRealtime), so the timer stays correct even if the
 * screen updates late.
 */
class TimerEngine(val workout: Workout, prepSec: Int) {
    val segments: List<Segment> = buildTimeline(workout, prepSec)

    var index = 0
        private set
    /** Workout-clock time (ms) when the current segment began. */
    private var segStartMs = 0L
    private var accumulatedMs = 0L
    private var runningSince: Long? = null
    var finished = false
        private set

    /** Workout-clock time each block began, for splits. */
    private val blockStartMs = mutableMapOf<Int, Long>()
    private val blockEndMs = mutableMapOf<Int, Long>()
    /** Lap marks per block, in ms since that block began. */
    val laps = mutableMapOf<Int, MutableList<Long>>()

    private var lastCountdownSecond = Int.MAX_VALUE
    private var halfwayFired = false
    private var oneMinuteFired = false

    val isRunning get() = runningSince != null && !finished
    val current: Segment? get() = segments.getOrNull(index)

    fun clockMs(now: Long): Long = accumulatedMs + (runningSince?.let { now - it } ?: 0L)

    fun start(now: Long): List<TimerEvent> {
        runningSince = now
        current?.let { noteBlockStart(it, 0L) }
        return listOfNotNull(current?.let { TimerEvent.SegmentStarted(0, it) })
    }

    fun pause(now: Long) {
        if (runningSince == null) return
        accumulatedMs = clockMs(now)
        runningSince = null
    }

    fun resume(now: Long) {
        if (runningSince != null || finished) return
        runningSince = now
    }

    fun elapsedInSegmentMs(now: Long): Long = clockMs(now) - segStartMs

    fun remainingInSegmentMs(now: Long): Long? =
        current?.durationMs?.let { (it - elapsedInSegmentMs(now)).coerceAtLeast(0) }

    /** Time spent since the get-ready countdown ended. */
    fun workoutElapsedMs(now: Long): Long {
        val prep = segments.firstOrNull()?.takeIf { it.phase == Phase.PREP }?.durationMs ?: 0L
        return (clockMs(now) - prep).coerceAtLeast(0)
    }

    fun blockElapsedMs(now: Long, blockIndex: Int): Long =
        blockStartMs[blockIndex]?.let { clockMs(now) - it } ?: 0L

    /** Advance past any segments that have run out. Returns cue events. */
    fun update(now: Long): List<TimerEvent> {
        if (finished) return emptyList()
        val events = mutableListOf<TimerEvent>()
        val clock = clockMs(now)
        while (true) {
            val seg = current ?: break
            val dur = seg.durationMs ?: break
            if (clock - segStartMs < dur) break
            segStartMs += dur
            advance(events)
        }
        if (!finished) cuesFor(now, events)
        return events
    }

    /** End the current segment now (Finish, or Skip countdown). */
    fun endSegment(now: Long): List<TimerEvent> {
        if (finished) return emptyList()
        val events = mutableListOf<TimerEvent>()
        segStartMs = clockMs(now)
        advance(events)
        return events
    }

    /**
     * Death by in a longer workout: you failed, so drop the rest of this block's rounds and go
     * straight on to whatever follows. Returns cue events for what starts next.
     */
    fun endBlock(now: Long): List<TimerEvent> {
        if (finished) return emptyList()
        val block = current?.blockIndex ?: return emptyList()
        cutAt[block] = index
        segStartMs = clockMs(now)
        val events = mutableListOf<TimerEvent>()
        while (!finished && current?.blockIndex == block) { events.clear(); advance(events) }
        lastCountdownSecond = Int.MAX_VALUE
        return events
    }

    /** Where [endBlock] cut a block short: the index of the round you failed. */
    private val cutAt = mutableMapOf<Int, Int>()

    /** Record a completed round for the current block (AMRAP / For Time). */
    fun lap(now: Long) {
        val seg = current ?: return
        if (seg.blockIndex < 0) return
        laps.getOrPut(seg.blockIndex) { mutableListOf() } += blockElapsedMs(now, seg.blockIndex)
    }

    fun undoLap() {
        val seg = current ?: return
        laps[seg.blockIndex]?.removeLastOrNull()
    }

    fun lapCount(blockIndex: Int): Int = laps[blockIndex]?.size ?: 0

    /** Split durations for a block, from its lap marks. */
    fun splits(blockIndex: Int): List<Long> {
        val marks = laps[blockIndex] ?: return emptyList()
        return marks.mapIndexed { i, t -> t - (if (i == 0) 0L else marks[i - 1]) }
    }

    /** Stop the workout early (Finish from the pause screen). */
    fun stop(now: Long) {
        if (finished) return
        pause(now)
        current?.let { if (it.blockIndex >= 0) blockEndMs[it.blockIndex] = clockMs(now) }
        finished = true
    }

    /** How long a block actually ran, once it has ended. */
    fun blockDurationMs(blockIndex: Int): Long? {
        val start = blockStartMs[blockIndex] ?: return null
        val end = blockEndMs[blockIndex] ?: return null
        return end - start
    }

    /** Work intervals of a block that ran to the end (EMOM minutes, Tabata rounds). */
    fun completedWork(blockIndex: Int): Int =
        segments.take(minOf(index, cutAt[blockIndex] ?: index)).count { it.blockIndex == blockIndex && it.phase == Phase.WORK }

    private fun advance(events: MutableList<TimerEvent>) {
        current?.let { prev ->
            val next = segments.getOrNull(index + 1)
            if (prev.blockIndex >= 0 && (next == null || next.blockIndex != prev.blockIndex)) {
                blockEndMs[prev.blockIndex] = segStartMs
            }
        }
        index++
        lastCountdownSecond = Int.MAX_VALUE
        val seg = current
        if (seg == null) {
            finished = true
            events += TimerEvent.Finished
            return
        }
        val prevBlock = segments.getOrNull(index - 1)?.blockIndex
        if (seg.blockIndex != prevBlock) {
            noteBlockStart(seg, segStartMs)
            halfwayFired = false
            oneMinuteFired = false
        }
        events += TimerEvent.SegmentStarted(index, seg)
    }

    private fun noteBlockStart(seg: Segment, at: Long) {
        if (seg.blockIndex >= 0 && seg.blockIndex !in blockStartMs) blockStartMs[seg.blockIndex] = at
    }

    private fun cuesFor(now: Long, events: MutableList<TimerEvent>) {
        val seg = current ?: return
        val dur = seg.durationMs ?: return
        val remaining = dur - elapsedInSegmentMs(now)
        val secLeft = ((remaining + 999) / 1000).toInt()
        if (secLeft in 1..3 && secLeft < lastCountdownSecond) {
            lastCountdownSecond = secLeft
            events += TimerEvent.CountdownTick(secLeft, seg)
        }
        // Halfway and one-minute calls for long single segments (AMRAP, capped For Time, rests).
        if (seg.phase == Phase.WORK && dur >= 4 * 60_000L && seg.block !is CountdownBlock) {
            if (!halfwayFired && remaining <= dur / 2) {
                halfwayFired = true
                events += TimerEvent.Halfway
            }
            if (!oneMinuteFired && remaining <= 60_000L && remaining > 57_000L) {
                oneMinuteFired = true
                events += TimerEvent.OneMinuteLeft
            }
        }
    }
}
