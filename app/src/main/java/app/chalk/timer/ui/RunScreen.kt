package app.chalk.timer.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chalk.timer.cues.Beep
import app.chalk.timer.cues.Cues
import app.chalk.timer.data.Settings
import app.chalk.timer.engine.Phase
import app.chalk.timer.engine.Segment
import app.chalk.timer.engine.TimerEngine
import app.chalk.timer.engine.TimerEvent
import app.chalk.timer.model.AmrapBlock
import app.chalk.timer.model.EmomBlock
import app.chalk.timer.model.ForTimeBlock
import app.chalk.timer.model.RestBlock
import app.chalk.timer.model.TabataBlock
import app.chalk.timer.model.Workout
import app.chalk.timer.model.fmt
import app.chalk.timer.model.fmtMs
import kotlinx.coroutines.delay

/** What the big clock and its labels show right now. */
private data class View(
    val digits: String,
    val top: String,
    val caption: String,
    val info: String,
    val progress: Float,
    val color: Color,
    val bg: Color,
    val track: Color,
    val canFinish: Boolean,
    val isPrep: Boolean,
    val segments: Pair<Int, Int>?, // (done, total) for EMOM/Tabata bars
)

private fun ceilSec(ms: Long) = ((ms + 999) / 1000).toInt()

private fun viewFor(e: TimerEngine, now: Long): View {
    val seg = e.current ?: e.segments.last()
    val w = e.workout
    val blockTag = if (w.isMix && seg.blockIndex >= 0) "BLOCK ${seg.blockIndex + 1}/${w.blocks.size} · " else ""
    val rem = e.remainingInSegmentMs(now) ?: 0L
    val el = e.elapsedInSegmentMs(now)
    val dur = seg.durationMs
    val frac = if (dur != null && dur > 0) (el.toFloat() / dur) else 0f

    if (seg.phase == Phase.PREP) {
        val c = (w.blocks.first().mode).color()
        return View("${ceilSec(rem)}", w.header, "GET READY", "", 1f - frac, c, C.Bg, C.Track, false, true, null)
    }
    val b = seg.block!!
    val mode = b.mode
    val tabataLike = b is TabataBlock
    val isRest = seg.phase == Phase.REST || seg.phase == Phase.SET_REST
    val color = if (isRest) C.Rest else mode.color()
    val bg = when {
        tabataLike && !isRest -> C.TabataBg
        isRest -> C.RestBg
        else -> C.Bg
    }
    val track = if (tabataLike && !isRest) C.TabataTrack else C.Track
    val top = if (w.isMix) blockTag + mode.tag else w.header

    return when (b) {
        is ForTimeBlock -> {
            val info = if (dur != null) "${fmt(ceilSec(rem))} to cap" else "Tap Finish when done"
            val p = if (dur != null) frac else (el % 60_000L) / 60_000f
            View(fmtMs(el), top, if (b.capSec != null) "CAP ${fmt(b.capSec)}" else "FOR TIME", info, p, color, bg, track, true, false, null)
        }
        is AmrapBlock -> {
            View(fmt(ceilSec(rem)), top, "REMAINING", "of ${fmt(b.capSec)}", 1f - frac, color, bg, track, false, false, null)
        }
        is EmomBlock -> View(
            fmt(ceilSec(rem)), top, "EVERY ${fmt(b.everySec)}", "Round ${seg.round} of ${seg.rounds}",
            1f - frac, color, bg, track, false, false, Pair(seg.round - 1, seg.rounds),
        )
        is TabataBlock -> {
            val cap = when (seg.phase) {
                Phase.WORK -> "WORK"
                Phase.SET_REST -> "SET REST"
                else -> "REST"
            }
            val setInfo = if (seg.sets > 1) " · SET ${seg.set}/${seg.sets}" else ""
            val done = seg.round - (if (seg.phase == Phase.WORK) 1 else 0)
            View(
                fmt(ceilSec(rem)), top, cap + setInfo, "Round ${seg.round} of ${seg.rounds}",
                1f - frac, color, bg, track, false, false, Pair(done, seg.rounds),
            )
        }
        is RestBlock -> View(fmt(ceilSec(rem)), top, "REST", "Next block coming up", 1f - frac, color, bg, track, false, false, null)
    }
}

/** Plays the beep / voice / buzz for each engine event. */
private class CuePlayer(val cues: Cues, val s: Settings) {
    var muted = false

    fun handle(events: List<TimerEvent>, workout: Workout) {
        for (ev in events) when (ev) {
            is TimerEvent.SegmentStarted -> started(ev.segment, workout)
            is TimerEvent.CountdownTick -> beep(Beep.SHORT)
            TimerEvent.Halfway -> if (s.calls) say("Halfway")
            TimerEvent.OneMinuteLeft -> if (s.calls) say("One minute left")
            TimerEvent.Finished -> {
                beep(Beep.END)
                say("Time")
                buzz(600)
            }
        }
    }

    private fun started(seg: Segment, w: Workout) {
        when (seg.phase) {
            Phase.PREP -> say("Get ready")
            Phase.WORK -> {
                beep(Beep.GO)
                buzz(300)
                val b = seg.block
                val first = seg.round == 1 && seg.set == 1
                when {
                    b is EmomBlock -> when {
                        first -> say("Go")
                        seg.round == seg.rounds -> say("Last round")
                    }
                    b is TabataBlock -> if (first) say("Go") else if (seg.round == seg.rounds) say("Last round")
                    w.isMix && b != null -> say(b.mode.title)
                    else -> say("Go")
                }
            }
            Phase.REST, Phase.SET_REST -> {
                beep(Beep.REST)
                buzz(150)
                if (seg.block is RestBlock || seg.phase == Phase.SET_REST) say("Rest")
            }
        }
    }

    private fun beep(b: Beep) { if (!muted && s.beeps) cues.beep(b) }
    private fun say(t: String) { if (!muted && s.voice) cues.say(t) }
    private fun buzz(ms: Long) { if (s.vibrate) cues.buzz(ms) }
}

@Composable
fun RunScreen(
    workout: Workout,
    settings: Settings,
    cues: Cues,
    onExit: () -> Unit,
) {
    val engine = remember { TimerEngine(workout, settings.prepSec) }
    val player = remember { CuePlayer(cues, settings) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var paused by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    // Keep the screen awake and allow sideways while a workout is on.
    val activity = LocalContext.current as? Activity
    DisposableEffect(settings.keepScreenOn, settings.rotate) {
        if (settings.keepScreenOn) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        activity?.requestedOrientation =
            if (settings.rotate) ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    LaunchedEffect(Unit) {
        if (settings.voice) cues.warmUpVoice()
        player.handle(engine.start(SystemClock.elapsedRealtime()), workout)
        while (!engine.finished) {
            delay(40)
            now = SystemClock.elapsedRealtime()
            if (!paused) player.handle(engine.update(now), workout)
        }
        done = true
    }

    BackHandler(enabled = !done) {
        if (!paused) { engine.pause(SystemClock.elapsedRealtime()); paused = true }
    }

    if (done) {
        FinishedScreen(engine, onDone = onExit)
        return
    }

    val t = now
    val v = viewFor(engine, t)

    fun pause() { engine.pause(SystemClock.elapsedRealtime()); paused = true }
    fun finishBlock() { player.handle(engine.endSegment(SystemClock.elapsedRealtime()), workout); now = SystemClock.elapsedRealtime() }
    fun skipPrep() { if (v.isPrep) finishBlock() }

    if (paused) {
        PausedScreen(
            v, engine.workoutElapsedMs(t),
            onResume = { engine.resume(SystemClock.elapsedRealtime()); paused = false },
            onFinish = { engine.stop(SystemClock.elapsedRealtime()); paused = false },
            onDiscard = onExit,
        )
        return
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(v.bg).systemBarsPadding()
            .clickable(remember { MutableInteractionSource() }, null, enabled = v.isPrep) { skipPrep() },
    ) {
        val wide = maxWidth > maxHeight
        HideBarsWhen(wide)
        val toggleSound = { muted = !muted; player.muted = muted }
        if (wide) {
            WideLayout(v, maxWidth, maxHeight, muted, ::pause, toggleSound, ::finishBlock, workout.isMix)
        } else {
            TallLayout(v, maxWidth, maxHeight, muted, ::pause, toggleSound, ::finishBlock, workout.isMix, engine)
        }
    }
}

@Composable
private fun Digits(text: String, size: TextUnit, color: Color = C.Text, weight: FontWeight = FontWeight.Light) {
    Text(
        text, color = color, fontFamily = Poppins, fontWeight = weight, fontSize = size,
        maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
        style = TextStyle(fontFeatureSettings = "tnum", lineHeight = size * 1.05f),
    )
}

/** Fit a clock string into a width: Poppins Light digits are about 0.62 em wide. */
private fun fitSize(text: String, width: Dp, max: Float): TextUnit {
    val ems = text.sumOf { if (it == ':') 0.32 else 0.62 }.toFloat()
    return minOf(max, width.value / ems).sp
}

@Composable
private fun TopRow(v: View, muted: Boolean, onClose: () -> Unit, onSound: () -> Unit, chip: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CircleButton(Icons.Close, "Pause", onClose, bg = chip)
        T(v.top, 20.sp, FontWeight.SemiBold, C.Text, Modifier.weight(1f).padding(horizontal = 8.dp), align = TextAlign.Center, spacing = 0.5.sp, maxLines = 1)
        CircleButton(if (muted) Icons.SoundOff else Icons.SoundOn, if (muted) "Sound on" else "Mute", onSound, bg = chip)
    }
}

@Composable
private fun TallLayout(
    v: View, w: Dp, h: Dp, muted: Boolean,
    onPause: () -> Unit, onSound: () -> Unit, onFinish: () -> Unit,
    isMix: Boolean, engine: TimerEngine,
) {
    val chip = if (v.bg == C.TabataBg) C.TabataChip else C.Card
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TopRow(v, muted, onPause, onSound, chip)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val ring = minOf(w - 40.dp, h * 0.52f)
            Ring(v.progress, v.color, v.track, ring, stroke = 12.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T(v.caption, 18.sp, FontWeight.SemiBold, v.color, spacing = 1.5.sp, maxLines = 1)
                    Digits(v.digits, fitSize(v.digits, ring * 0.78f, if (v.isPrep) 140f else 96f))
                    T(v.info, if (v.isPrep) 16.sp else 24.sp, FontWeight.SemiBold, if (v.isPrep) C.Muted else C.Text, maxLines = 1)
                }
            }
        }
        v.segments?.let { (doneN, total) ->
            if (total in 2..40) {
                SegmentBar(total, doneN, v.color, if (v.bg == C.TabataBg) C.TabataChip else C.Chip, C.Text)
                Spacer(Modifier.height(20.dp))
            }
        }
        if (v.isPrep) {
            T("Tap anywhere to skip", 14.sp, color = C.Faint)
            Spacer(Modifier.height(24.dp))
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleButton(Icons.Pause, "Pause", onPause, bg = chip, size = 72.dp, iconSize = 26.dp)
                if (v.canFinish) {
                    SecondaryButton(if (isMix) "Next block" else "Finish", onFinish, Modifier.weight(1f), height = 72.dp, bg = chip)
                }
            }
        }
    }
}

@Composable
private fun WideLayout(
    v: View, w: Dp, h: Dp, muted: Boolean,
    onPause: () -> Unit, onSound: () -> Unit, onFinish: () -> Unit, isMix: Boolean,
) {
    val chip = if (v.bg == C.TabataBg) C.TabataChip else C.Card
    Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(v.top, 22.sp, FontWeight.SemiBold, C.Text, maxLines = 1)
                T("   " + v.caption, 22.sp, FontWeight.SemiBold, v.color, spacing = 1.sp, maxLines = 1)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Digits(v.digits, fitSize(v.digits, w - 180.dp, h.value * 0.46f))
            }
            T(v.info, 34.sp, FontWeight.SemiBold, if (v.isPrep) C.Muted else C.Text, maxLines = 1)
            Spacer(Modifier.height(10.dp))
            val seg = v.segments
            if (seg != null && seg.second in 2..40) {
                SegmentBar(seg.second, seg.first, v.color, if (v.bg == C.TabataBg) C.TabataChip else C.Chip, C.Text)
            } else {
                ProgressBar(v.progress, v.color, v.track)
            }
        }
        Spacer(Modifier.width(20.dp))
        Column(
            Modifier.fillMaxHeight().width(112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircleButton(if (muted) Icons.SoundOff else Icons.SoundOn, if (muted) "Sound on" else "Mute", onSound, bg = chip)
                CircleButton(Icons.Pause, "Pause", onPause, bg = chip)
            }
            if (v.canFinish) SecondaryButton(if (isMix) "Next" else "Finish", onFinish, Modifier.fillMaxWidth(), height = 52.dp, bg = chip)
            if (v.isPrep) T("Tap to skip", 13.sp, color = C.Faint)
        }
    }
}

@Composable
private fun HideBarsWhen(hide: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(hide) {
        val c = androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (hide) {
            c.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { c.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun PausedScreen(v: View, elapsedMs: Long, onResume: () -> Unit, onFinish: () -> Unit, onDiscard: () -> Unit) {
    var confirmDiscard by remember { mutableStateOf(false) }
    val discard = { if (confirmDiscard) onDiscard() else confirmDiscard = true }
    val discardLabel = if (confirmDiscard) "Tap to confirm" else "Discard"

    @Composable
    fun Info() {
        T("PAUSED", 15.sp, FontWeight.SemiBold, C.Muted, spacing = 2.sp)
        Spacer(Modifier.height(6.dp))
        Digits(v.digits, 88.sp, C.Text)
        T(v.info, 22.sp, FontWeight.SemiBold, C.Text, align = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        T("Workout time ${fmtMs(elapsedMs)}", 14.sp, color = C.Faint)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(C.Bg).systemBarsPadding()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Info() }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.width(280.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Resume", v.color, onResume)
                    SecondaryButton("Finish & save", onFinish, Modifier.fillMaxWidth(), height = 52.dp)
                    SecondaryButton(discardLabel, discard, Modifier.fillMaxWidth(), height = 52.dp, color = C.Danger)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) { Info() }
                PrimaryButton("Resume", v.color, onResume)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Finish & save", onFinish, Modifier.weight(1f), height = 52.dp)
                    SecondaryButton(discardLabel, discard, Modifier.weight(1f), height = 52.dp, color = C.Danger)
                }
            }
        }
    }
}

// ---------------- Finished ----------------

private data class Result(val big: String, val sub: String)

private fun resultOf(e: TimerEngine): Result {
    val w = e.workout
    val total = e.blockTotal()
    if (w.isMix) return Result(fmtMs(total), "${w.blocks.size} blocks")
    return when (val b = w.blocks.first()) {
        is ForTimeBlock -> {
            val d = e.blockDurationMs(0) ?: total
            val capped = b.capSec != null && d >= b.capSec * 1000L
            Result(if (capped) "Capped" else fmtMs(d), if (capped) "Time cap ${fmt(b.capSec!!)}" else "Your time")
        }
        is AmrapBlock -> Result(fmtMs(e.blockDurationMs(0) ?: total), "AMRAP")
        is EmomBlock -> Result("${e.completedWork(0)}/${b.rounds}", "rounds · every ${fmt(b.everySec)}")
        is TabataBlock -> Result("${e.completedWork(0)}/${b.rounds * b.sets}", "rounds · ${fmtMs(total)}")
        is RestBlock -> Result(fmtMs(total), "")
    }
}

private fun TimerEngine.blockTotal(): Long =
    workout.blocks.indices.sumOf { blockDurationMs(it) ?: 0L }

@Composable
private fun FinishedScreen(e: TimerEngine, onDone: () -> Unit) {
    val r = remember { resultOf(e) }
    val color = e.workout.mode.color()
    Screen {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            T(e.workout.header, 16.sp, FontWeight.SemiBold, color, spacing = 1.sp)
            Spacer(Modifier.height(16.dp))
            T("DONE", 15.sp, FontWeight.SemiBold, C.Muted, spacing = 2.sp)
            Digits(r.big, fitSize(r.big, 320.dp, 80f), C.Text, FontWeight.Medium)
            T(r.sub, 16.sp, color = C.Muted, align = TextAlign.Center)
        }
        PrimaryButton("Done", color, onDone, icon = null)
    }
}
