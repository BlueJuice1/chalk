package app.chalk.timer.engine

import app.chalk.timer.model.AmrapBlock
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
}
