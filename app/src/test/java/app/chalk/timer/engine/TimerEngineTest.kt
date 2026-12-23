package app.chalk.timer.engine

import app.chalk.timer.model.AltEmomBlock
import app.chalk.timer.model.AmrapBlock
import app.chalk.timer.model.CountdownBlock
import app.chalk.timer.model.DeathByBlock
import app.chalk.timer.model.Interval
import app.chalk.timer.model.IntervalsBlock
import app.chalk.timer.model.StopwatchBlock
import app.chalk.timer.model.EmomBlock
import app.chalk.timer.model.ForTimeBlock
import app.chalk.timer.model.RestBlock
import app.chalk.timer.model.TabataBlock
import app.chalk.timer.model.Workout
import app.chalk.timer.model.fmt
import app.chalk.timer.model.totalSec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerEngineTest {
    @Test fun formatsTimes() {
        assertEquals("0:00", fmt(0))
        assertEquals("1:05", fmt(65))
        assertEquals("20:00", fmt(1200))
        assertEquals("1:00:01", fmt(3601))
        assertEquals("99:00", app.chalk.timer.model.fmtMin(99 * 60))
    }

    @Test fun classicTabataIsFourMinutes() {
        assertEquals(240, TabataBlock(20, 10, 8, 1, 60).totalSec())
        assertEquals(16, buildTimeline(Workout(listOf(TabataBlock(20, 10, 8, 1, 60)), false), 0).size)
    }

    @Test fun prepThenAmrapCountsDown() {
        val e = TimerEngine(Workout(listOf(AmrapBlock(60)), false), prepSec = 10)
        e.start(0)
        assertEquals(Phase.PREP, e.current!!.phase)
        e.update(10_000)
        assertEquals(Phase.WORK, e.current!!.phase)
        assertEquals(60_000L, e.remainingInSegmentMs(10_000))
        e.update(40_000)
        assertEquals(30_000L, e.remainingInSegmentMs(40_000))
        val ev = e.update(70_000)
        assertTrue(e.finished)
        assertTrue(ev.contains(TimerEvent.Finished))
    }

    @Test fun pauseStopsTheClock() {
        val e = TimerEngine(Workout(listOf(AmrapBlock(60)), false), prepSec = 0)
        e.start(0)
        e.update(20_000)
        e.pause(20_000)
        e.update(50_000)
        assertEquals(40_000L, e.remainingInSegmentMs(50_000))
        e.resume(50_000)
        e.update(60_000)
        assertEquals(30_000L, e.remainingInSegmentMs(60_000))
    }

    @Test fun emomAdvancesRounds() {
        val e = TimerEngine(Workout(listOf(EmomBlock(60, 3)), false), prepSec = 0)
        e.start(0)
        e.update(125_000)
        assertEquals(3, e.current!!.round)
        assertEquals(55_000L, e.remainingInSegmentMs(125_000))
    }

    @Test fun forTimeFinishRecordsSplits() {
        val e = TimerEngine(Workout(listOf(ForTimeBlock(null, 3)), false), prepSec = 0)
        e.start(0)
        e.lap(100_000)
        e.lap(250_000)
        e.lap(330_000)
        val ev = e.endSegment(330_000)
        assertTrue(e.finished)
        assertTrue(ev.contains(TimerEvent.Finished))
        assertEquals(listOf(100_000L, 150_000L, 80_000L), e.splits(0))
    }

    @Test fun countdownBeepsFireOnce() {
        val e = TimerEngine(Workout(listOf(AmrapBlock(10)), false), prepSec = 0)
        e.start(0)
        val ticks = mutableListOf<Int>()
        var t = 0L
        while (t <= 10_000) {
            e.update(t).filterIsInstance<TimerEvent.CountdownTick>().forEach { ticks += it.secondsLeft }
            t += 50
        }
        assertEquals(listOf(3, 2, 1), ticks)
    }

    @Test fun mixRunsBlocksInOrder() {
        val w = Workout(listOf(AmrapBlock(60), RestBlock(30), EmomBlock(60, 2)), true)
        assertEquals(210, w.totalSec)
        val e = TimerEngine(w, prepSec = 0)
        e.start(0)
        e.update(70_000)
        assertEquals(1, e.current!!.blockIndex)
        e.update(100_000)
        assertEquals(2, e.current!!.blockIndex)
        assertEquals(10_000L, e.blockElapsedMs(100_000, 2))
    }
}

class VersionTest {
    @org.junit.Test fun comparesVersions() {
        val u = app.chalk.timer.update.Updater
        org.junit.Assert.assertTrue(u.isNewer("1.0.1", "1.0.0"))
        org.junit.Assert.assertTrue(u.isNewer("1.10.0", "1.9.9"))
        org.junit.Assert.assertFalse(u.isNewer("1.0.0", "1.0.0"))
        org.junit.Assert.assertFalse(u.isNewer("0.9.0", "1.0.0"))
        org.junit.Assert.assertTrue(u.isNewer("1.0.0", "0.0.0-dev"))
    }

    @Test fun alternatingEmomCyclesThroughMovements() {
        val b = AltEmomBlock(60, 7, listOf("Row", "", "Burpees"))
        assertEquals(listOf("A", "B", "C", "A", "B", "C", "A"), (1..7).map { b.letter(it) })
        assertEquals("Row", b.label(4))
        assertEquals("Round B", b.label(2))
        assertEquals(7, buildTimeline(Workout(listOf(b), false), 0).size)
        assertEquals(420, b.totalSec())
    }

    @Test fun deathByLaddersUpUntilStopped() {
        val b = DeathByBlock(60, startReps = 2, stepReps = 2, movement = "Thrusters")
        assertEquals(listOf(2, 4, 6), (1..3).map { b.reps(it) })
        assertEquals(12, b.totalReps(3))
        val e = TimerEngine(Workout(listOf(b), false), prepSec = 0)
        e.start(0)
        e.update(3 * 60_000L + 20_000)
        assertEquals(4, e.current!!.round)
        e.stop(3 * 60_000L + 20_000)
        assertTrue(e.finished)
        assertEquals(3, e.completedWork(0))
    }

    @Test fun customIntervalsRunEachWorkAndRestInTurn() {
        val b = IntervalsBlock(listOf(Interval(40, 20), Interval(30, 0)), repeats = 2)
        assertEquals(180, b.totalSec())
        val t = buildTimeline(Workout(listOf(b), false), 0)
        assertEquals(listOf(Phase.WORK, Phase.REST, Phase.WORK, Phase.WORK, Phase.REST, Phase.WORK), t.map { it.phase })
        assertEquals(listOf(40_000L, 20_000L, 30_000L, 40_000L, 20_000L, 30_000L), t.map { it.durationMs })
        assertEquals(listOf(1, 1, 2, 1, 1, 2), t.map { it.round })
        assertEquals(listOf(1, 1, 1, 2, 2, 2), t.map { it.set })
        val e = TimerEngine(Workout(listOf(b), false), prepSec = 0)
        e.start(0)
        val ev = e.update(180_000)
        assertTrue(ev.contains(TimerEvent.Finished))
        assertEquals(4, e.completedWork(0))
    }

    @Test fun stopwatchRunsUntilStoppedAndKeepsLaps() {
        val e = TimerEngine(Workout(listOf(StopwatchBlock), false), prepSec = 0)
        e.start(0)
        e.update(10 * 60 * 60_000L)
        assertTrue(!e.finished)
        e.lap(65_000)
        e.lap(130_500)
        assertEquals(listOf(65_000L, 65_500L), e.splits(0))
        assertEquals(null, Workout(listOf(StopwatchBlock), false).totalSec)
    }

    @Test fun countdownHasNoHalfwayCall() {
        val e = TimerEngine(Workout(listOf(CountdownBlock(10 * 60)), false), prepSec = 0)
        e.start(0)
        val ev = (1..600).flatMap { e.update(it * 1000L) }
        assertTrue(ev.none { it == TimerEvent.Halfway || it == TimerEvent.OneMinuteLeft })
        assertTrue(ev.contains(TimerEvent.Finished))
    }

    @Test fun headersForNewTimers() {
        assertEquals("DEATH BY THRUSTERS", Workout(listOf(DeathByBlock(60, 1, 1, "Thrusters")), false).header)
        assertEquals("STOPWATCH", Workout(listOf(StopwatchBlock), false).header)
        assertEquals("INTERVALS · 3:00", Workout(listOf(IntervalsBlock(listOf(Interval(60, 30)), 2)), false).header)
        assertEquals("COUNTDOWN · 3:00", Workout(listOf(CountdownBlock(180)), false).header)
    }

    @Test fun failingADeathByGoesOnToTheNextTimer() {
        val d = DeathByBlock(60, 1, 1, "")
        val w = Workout(listOf(d, RestBlock(120), d), false)
        val e = TimerEngine(w, prepSec = 0)
        e.start(0)
        e.update(2 * 60_000L + 30_000) // in round 3 of the first Death by
        val ev = e.endBlock(2 * 60_000L + 30_000)
        assertEquals(1, e.current!!.blockIndex) // straight to the rest
        assertTrue(ev.single() is TimerEvent.SegmentStarted)
        assertEquals(2, e.completedWork(0)) // the failed round doesn't count
        e.update(4 * 60_000L + 30_000) // rest over: second Death by
        assertEquals(2, e.current!!.blockIndex)
        assertEquals(1, e.current!!.round)
        e.update(5 * 60_000L + 40_000)
        e.stop(5 * 60_000L + 40_000)
        assertEquals(1, e.completedWork(2))
        assertTrue(e.finished)
    }

    @Test fun twoAlternatingEmomsWithARest() {
        val a = AltEmomBlock(60, 4, listOf("Row", "Burpees"))
        val w = Workout(listOf(a, RestBlock(60), a), false)
        assertEquals(9 * 60, w.totalSec)
        assertEquals("2 × EMOM · 9:00", w.header)
    }
}
