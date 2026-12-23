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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import app.chalk.timer.model.AltEmomBlock
import app.chalk.timer.model.AmrapBlock
import app.chalk.timer.model.CountdownBlock
import app.chalk.timer.model.DeathByBlock
import app.chalk.timer.model.IntervalsBlock
import app.chalk.timer.model.StopwatchBlock
import app.chalk.timer.model.EmomBlock
import app.chalk.timer.model.ForTimeBlock
import app.chalk.timer.model.RestBlock
import app.chalk.timer.model.TabataBlock
import app.chalk.timer.model.Workout
import app.chalk.timer.model.fmt
import app.chalk.timer.model.fmtMin
import app.chalk.timer.model.fmtMs
import app.chalk.timer.model.headerDetail
import app.chalk.timer.live.Live
import app.chalk.timer.live.LiveStatus
import app.chalk.timer.video.Filmer
import app.chalk.timer.video.OverlaySnap
import app.chalk.timer.video.VideoSetup
import android.net.Uri
import androidx.camera.view.PreviewView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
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
    val countsDown: Boolean = true,
    val rounds: Int? = null, // AMRAP: rounds counted so far (shows the +1 round button)
    val roundWord: String = "ROUNDS", // under the count ("LAPS" for the stopwatch)
    val roundLabel: String = "+1 round", // on the big button ("Lap" for the stopwatch)
    val badge: String? = null, // a big line above the clock: this round's movement, Death by reps
    val slideStops: Boolean = false, // Death by: the slider ends the workout instead of pausing
    val slideText: String = "SLIDE TO PAUSE",
    val laps: List<LapRow>? = null, // stopwatch: every lap so far, the running one last
) {
    /** How full the ring / bar is: time used, so it always fills clockwise / left to right. */
    val fill get() = if (countsDown) 1f - progress else progress
}

private fun ceilSec(ms: Long) = ((ms + 999) / 1000).toInt()

/** m:ss.t, for the stopwatch. */
private fun fmtTenths(ms: Long) = fmtMs(ms) + "." + (ms % 1000) / 100

/** One stopwatch lap: its own time, and the overall time when it ended. */
private data class LapRow(val n: Int, val ms: Long, val at: Long)

/** The stopwatch's logged laps, plus the one still running. */
private fun lapRows(e: TimerEngine, now: Long): List<LapRow> {
    val marks = e.laps[0].orEmpty()
    val logged = marks.mapIndexed { i, t -> LapRow(i + 1, t - (marks.getOrNull(i - 1) ?: 0L), t) }
    val total = e.blockElapsedMs(now, 0)
    return logged + LapRow(marks.size + 1, total - (marks.lastOrNull() ?: 0L), total)
}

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
    val tabataLike = b is TabataBlock || b is IntervalsBlock
    val isRest = seg.phase == Phase.REST || seg.phase == Phase.SET_REST
    val color = if (isRest) C.Rest else mode.color()
    val bg = when {
        tabataLike && !isRest -> C.TabataBg
        isRest -> C.RestBg
        else -> C.Bg
    }
    val track = if (tabataLike && !isRest) C.TabataTrack else C.Track
    val top = when {
        w.isMix -> blockTag + mode.tag
        w.isRepeat -> "${mode.tag} ${w.workNumber(seg.blockIndex)} of ${w.workBlocks.size} · ${b.headerDetail()}"
        else -> w.header
    }

    return when (b) {
        is ForTimeBlock -> {
            val info = "" // the cap is already shown in the caption; no countdown-to-cap here
            val p = if (dur != null) frac else (el % 60_000L) / 60_000f
            View(fmtMs(el), top, if (b.capSec != null) "CAP ${fmt(b.capSec)}" else "FOR TIME", info, p, color, bg, track, true, false, null, countsDown = false)
        }
        is AmrapBlock -> {
            View(fmt(ceilSec(rem)), top, "REMAINING", "", 1f - frac, color, bg, track, false, false, null, rounds = e.lapCount(seg.blockIndex))
        }
        is EmomBlock -> View(
            fmtMin(ceilSec(rem)), top, "EVERY ${fmtMin(b.everySec)}", "Round ${seg.round} of ${seg.rounds}",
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
        is AltEmomBlock -> {
            val name = b.names[b.slot(seg.round)].trim()
            View(
                fmtMin(ceilSec(rem)), top, "EVERY ${fmtMin(b.everySec)}", "Round ${seg.round} of ${seg.rounds}",
                1f - frac, color, bg, track, false, false, Pair(seg.round - 1, seg.rounds),
                badge = b.letter(seg.round) + if (name.isNotEmpty()) " · $name" else "",
            )
        }
        is DeathByBlock -> {
            val reps = b.reps(seg.round)
            val what = b.movement.trim().ifEmpty { if (reps == 1) "rep" else "reps" }
            View(
                fmtMin(ceilSec(rem)), top, "ROUND ${seg.round}", if (seg.round > 1) "Last full round: ${seg.round - 1}" else "",
                1f - frac, color, bg, track, false, false, null,
                badge = "$reps $what", slideStops = true, slideText = "SLIDE WHEN YOU FAIL",
            )
        }
        is IntervalsBlock -> {
            val work = seg.phase == Phase.WORK
            val rep = if (seg.sets > 1) " · ROUND ${seg.set}/${seg.sets}" else ""
            val info = if (work) "Interval ${seg.round} of ${seg.rounds}" else {
                val next = when {
                    seg.round < seg.rounds -> b.items[seg.round]
                    seg.set < seg.sets -> b.items[0]
                    else -> null
                }
                next?.let { "Next: ${fmt(it.workSec)} work" } ?: "Last one done"
            }
            View(
                fmt(ceilSec(rem)), top, (if (work) "WORK" else "REST") + rep, info,
                1f - frac, color, bg, track, false, false, Pair(seg.round - (if (work) 1 else 0), seg.rounds),
            )
        }
        is StopwatchBlock -> {
            val rows = lapRows(e, now)
            View(
                fmtTenths(el), top, "TOTAL", "Lap ${rows.last().n} · ${fmtTenths(rows.last().ms)}", (el % 60_000L) / 60_000f, color, bg, track,
                false, false, null, countsDown = false,
                rounds = e.lapCount(seg.blockIndex), roundWord = "LAPS", roundLabel = "Lap", laps = rows,
            )
        }
        is CountdownBlock -> View(fmt(ceilSec(rem)), top, "COUNTDOWN", "", 1f - frac, color, bg, track, false, false, null)
        is RestBlock -> {
            val next = w.blocks.getOrNull(seg.blockIndex + 1)
            val (t, info) = if (w.isRepeat && next != null) {
                "REST" to "Next: ${next.mode.tag} ${w.workNumber(seg.blockIndex + 1)} · ${next.headerDetail()}"
            } else top to "Next block coming up"
            View(fmt(ceilSec(rem)), t, "REST", info, 1f - frac, color, bg, track, false, false, null)
        }
    }
}

/** What the lock-screen notification shows for this moment of the workout. */
private fun liveStatus(e: TimerEngine, v: View, now: Long, paused: Boolean, filming: Boolean): LiveStatus {
    val countDown = v.countsDown && e.current?.durationMs != null
    val base = if (countDown) now + (e.remainingInSegmentMs(now) ?: 0L) + 999 else now - e.elapsedInSegmentMs(now)
    val neutral = v.color == C.Mix || v.color == C.Rest
    val caption = when {
        v.isPrep -> "GET READY"
        v.badge != null -> v.caption + " · " + v.badge.uppercase()
        else -> v.caption
    }
    return LiveStatus(
        title = e.workout.header,
        caption = if (paused) "PAUSED · $caption" else caption,
        // The notification's text isn't redrawn every tick, so it shows the last finished lap, not the running one.
        info = if (v.laps != null) v.laps.dropLast(1).lastOrNull()?.let { "Lap ${it.n}: ${fmtTenths(it.ms)}" } ?: "" else v.info,
        digits = v.digits,
        base = base,
        countDown = countDown,
        running = !paused,
        progress = if (e.current?.durationMs != null) (v.fill * 1000).toInt().coerceIn(0, 1000) else -1,
        rounds = v.rounds.takeIf { !v.isPrep },
        roundWord = v.roundWord,
        roundAction = if (v.rounds != null && !v.isPrep) (if (v.roundWord == "LAPS") "Lap" else "+1 round") else null,
        filming = filming,
        color = if (neutral) null else v.color.toArgb(),
    )
}

/** Plays the beep / buzz for each engine event. Beeps only, no voice. */
private class CuePlayer(val cues: Cues, val s: Settings) {
    var muted = false

    fun handle(events: List<TimerEvent>, workout: Workout) {
        for (ev in events) when (ev) {
            is TimerEvent.SegmentStarted -> started(ev.segment, workout)
            is TimerEvent.CountdownTick -> beep(Beep.SHORT)
            TimerEvent.Halfway, TimerEvent.OneMinuteLeft -> if (s.calls) beep(Beep.DOUBLE)
            TimerEvent.Finished -> {
                beep(Beep.END)
                buzz(600)
            }
        }
    }

    private fun started(seg: Segment, w: Workout) {
        when (seg.phase) {
            Phase.PREP -> {}
            Phase.WORK -> {
                beep(Beep.GO)
                buzz(300)
            }
            Phase.REST, Phase.SET_REST -> {
                beep(Beep.REST)
                buzz(150)
            }
        }
    }

    private fun beep(b: Beep) { if (!muted && s.beeps) cues.beep(b) }
    private fun buzz(ms: Long) { if (s.vibrate) cues.buzz(ms) }
}

@Composable
fun RunScreen(
    workout: Workout,
    settings: Settings,
    cues: Cues,
    toolPrep: Boolean? = null, // Stopwatch / Countdown: their own get-ready switch (null for every other timer)
    onToolPrep: (Boolean) -> Unit = {},
    onExit: () -> Unit,
    onCancelled: () -> Unit = {}, // left during get-ready: nothing was done, so nothing should be lost
    onAgain: (startNow: Boolean) -> Unit, // the same timer afresh (Stopwatch / Countdown): on its start screen, or already going
    startNow: Boolean = false,
    video: VideoSetup? = null, // filming this workout
    onFilmingStarted: () -> Unit = {},
) {
    var prepOn by remember { mutableStateOf(toolPrep ?: false) }
    val prepSec = when {
        toolPrep == null -> settings.prepSec
        prepOn -> settings.prepSec.takeIf { it > 0 } ?: 10
        else -> 0
    }
    // Made again if the get-ready switch changes; it's only ever changed before the start.
    val engine = remember(prepSec) { TimerEngine(workout, prepSec) }
    val player = remember { CuePlayer(cues, settings) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var paused by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    // Ready, not running: the timer waits here until you tap the screen.
    var started by remember { mutableStateOf(startNow) }
    var endedEarly by remember { mutableStateOf(false) }
    val isStopwatch = !workout.isMix && workout.blocks.first() is StopwatchBlock
    // One step back: to the setup screen with this workout still in it. The stopwatch has no setup, so to its start screen.
    fun leave() { if (isStopwatch) onAgain(false) else onExit() }

    val context = LocalContext.current
    val activity = context as? Activity
    val filmer = remember { video?.let { Filmer(context, it) } }
    // Filming uses competition rules: no pausing, only stopping, so the video is proof.
    val competition = video != null
    var recStart by remember { mutableLongStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }
    var camError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(filmer) { onDispose { filmer?.release() } }

    // Keep the screen awake and allow sideways while a workout is on.
    DisposableEffect(settings.keepScreenOn, settings.rotate) {
        if (settings.keepScreenOn || filmer != null) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        activity?.requestedOrientation =
            if (settings.rotate || filmer != null) ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // The lock-screen notification goes away whenever this screen does.
    DisposableEffect(Unit) { onDispose { Live.stop(context) } }

    LaunchedEffect(started) {
        if (!started) return@LaunchedEffect
        player.handle(engine.start(SystemClock.elapsedRealtime()), workout)
        var lastKey: Any? = null
        var lastPost = 0L
        while (!engine.finished) {
            delay(40)
            now = SystemClock.elapsedRealtime()
            if (!paused) player.handle(engine.update(now), workout)
            if (engine.finished) break
            // Keep the notification in step: at once on any change, otherwise every few seconds for the bar.
            val v = viewFor(engine, now)
            val key = listOf(engine.index, paused, v.rounds)
            if (key != lastKey || now - lastPost > 5_000) {
                Live.show(context, liveStatus(engine, v, now, paused, filmer != null))
                lastKey = key
                lastPost = now
            }
        }
        Live.stop(context)
        filmer?.stop()
        // Stopwatch and Countdown have no summary: the stopped clock already showed it. (Filmed: still need the video card.)
        if (toolPrep != null && filmer == null) {
            if (endedEarly) leave() else onAgain(false)
        } else done = true
    }

    fun begin() {
        if (filmer != null) {
            // The video keeps the way the phone is held now; turning it mid-workout won't flip the video.
            @Suppress("DEPRECATION") val rotation = activity?.windowManager?.defaultDisplay?.rotation ?: 0
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
            saving = true
            recStart = SystemClock.elapsedRealtime()
            filmer.start(rotation, video!!.audio) { uri -> savedUri = uri; saving = false }
            onFilmingStarted()
        }
        started = true
    }
    fun cancelPrep() { filmer?.cancel(); onCancelled(); leave() }
    fun pause() { engine.pause(SystemClock.elapsedRealtime()); paused = true }
    fun stopAll() { endedEarly = true; engine.stop(SystemClock.elapsedRealtime()); paused = false }
    fun addRound() { engine.lap(SystemClock.elapsedRealtime()); now = SystemClock.elapsedRealtime() }
    fun undoRound() { engine.undoLap(); now = SystemClock.elapsedRealtime() }
    // +1 round from the notification (AMRAP, and Lap on the stopwatch). Ignored while paused.
    Live.onRound = { if (started && !paused && !engine.finished) addRound() }
    // Death by: you failed. With another timer after it, go on to that; otherwise the workout is over.
    fun failBlock() { player.handle(engine.endBlock(SystemClock.elapsedRealtime()), workout); now = SystemClock.elapsedRealtime() }
    fun finishBlock() { player.handle(engine.endSegment(SystemClock.elapsedRealtime()), workout); now = SystemClock.elapsedRealtime() }

    BackHandler(enabled = !started) { onExit() }
    BackHandler(enabled = started && !done) {
        when {
            engine.current?.phase == Phase.PREP -> cancelPrep()
            competition -> {} // competition: only the slider stops the clock
            !paused -> pause()
            toolPrep != null -> stopAll() // paused Stopwatch / Countdown: back to where it was set up
        }
    }
    BackHandler(enabled = done) { leave() }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        // The camera sits underneath everything else, so pausing or rotating never interrupts the recording.
        if (filmer != null && !done) CameraLayer(filmer) { camError = it }

        when {
            done -> FinishedScreen(engine, onDone = ::leave, filmed = filmer != null, saving = saving, saved = savedUri)
            !started -> WaitingScreen(
                workout, prepSec, ::begin, onExit, video, camError,
                prepSwitch = if (toolPrep == null) null else (settings.prepSec.takeIf { it > 0 } ?: 10),
                onPrepSwitch = { prepOn = !prepOn; onToolPrep(prepOn) },
            )
            else -> {
                val t = now
                val v = viewFor(engine, t)
                filmer?.snap = OverlaySnap(
                    title = if (v.isPrep) workout.header else v.top,
                    digits = v.digits,
                    line = when {
                        v.isPrep -> "GET READY"
                        v.badge != null -> v.badge
                        v.laps != null -> v.info
                        v.rounds != null -> v.rounds.toString() + " " + v.roundWord.lowercase()
                        else -> v.info
                    },
                    paused = paused,
                )
                if (paused && isStopwatch) {
                    StoppedScreen(
                        v, onBack = ::stopAll, onRestart = { onAgain(true) },
                        onResume = { engine.resume(SystemClock.elapsedRealtime()); paused = false },
                    )
                } else if (paused) {
                    PausedScreen(
                        v, engine.workoutElapsedMs(t),
                        onResume = { engine.resume(SystemClock.elapsedRealtime()); paused = false },
                        onEnd = ::stopAll,
                        endText = if (toolPrep != null) "End countdown" else "End workout",
                        showWorkoutTime = toolPrep == null,
                    )
                } else {
                    val toggleSound = { muted = !muted; player.muted = muted }
                    // Finish ends this timer; if another follows, the button says Next instead.
                    val hasNext = (engine.current?.blockIndex ?: 0) < workout.blocks.lastIndex
                    if (filmer != null) {
                        FilmingLayout(
                            v, muted, t - recStart, competition,
                            onCancel = ::cancelPrep,
                            onSlide = when {
                                v.slideStops && hasNext -> ::failBlock
                                competition -> ::stopAll
                                else -> ::pause
                            },
                            onSound = toggleSound, onFinish = ::finishBlock,
                            onRound = ::addRound, onUndoRound = ::undoRound, hasNext = hasNext,
                        )
                    } else {
                        BoxWithConstraints(Modifier.fillMaxSize().background(v.bg).systemBarsPadding()) {
                            val wide = maxWidth > maxHeight
                            HideBarsWhen(wide)
                            // Slide to pause (no tap-anywhere, so a stray tap never pauses). During get-ready, X leaves.
                            val close: () -> Unit = { if (v.isPrep) cancelPrep() else pause() }
                            val slide: () -> Unit = when {
                                !v.slideStops -> ::pause
                                hasNext -> ::failBlock
                                else -> ::stopAll
                            }
                            if (wide) {
                                WideLayout(v, muted, close, slide, toggleSound, ::finishBlock, ::addRound, ::undoRound, hasNext)
                            } else {
                                TallLayout(v, muted, close, slide, toggleSound, ::finishBlock, ::addRound, ::undoRound, hasNext)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraLayer(filmer: Filmer, onError: (String) -> Unit) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                filmer.bind(owner, this, onError)
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** While filming: the camera fills the screen; clock in a corner, buttons kept small and to the side. */
@Composable
private fun FilmingLayout(
    v: View, muted: Boolean, recMs: Long, competition: Boolean,
    onCancel: () -> Unit, onSlide: () -> Unit, onSound: () -> Unit, onFinish: () -> Unit,
    onRound: () -> Unit, onUndoRound: () -> Unit, hasNext: Boolean,
) {
    val glass = C.Bg.copy(alpha = 0.78f)
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().padding(14.dp)) {
        val wide = maxWidth > maxHeight
        HideBarsWhen(wide)
        // Top: leave (get-ready only) or the recording light, and sound.
        Row(Modifier.fillMaxWidth().align(Alignment.TopStart), verticalAlignment = Alignment.CenterVertically) {
            if (v.isPrep) CircleButton(Icons.Close, "Back", onCancel, bg = glass)
            else Row(
                Modifier.clip(RoundedCornerShape(50)).background(glass).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFF5C5C)))
                Spacer(Modifier.width(8.dp))
                T("REC " + fmtMs(recMs), 14.sp, FontWeight.SemiBold, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            CircleButton(if (muted) Icons.SoundOff else Icons.SoundOn, if (muted) "Sound on" else "Mute", onSound, bg = glass)
        }

        @Composable
        fun Clock() {
            Column(
                Modifier.clip(RoundedCornerShape(18.dp)).background(glass).padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.End,
            ) {
                T(if (v.isPrep) "GET READY" else v.top, 13.sp, FontWeight.SemiBold, v.color, spacing = 1.sp, maxLines = 1)
                Digits(v.digits, if (wide) 72.sp else 60.sp, weight = FontWeight.Normal)
                val line = if (v.rounds != null && v.laps == null) "${v.rounds} rounds" else v.info
                if (line.isNotBlank()) T(line, 15.sp, FontWeight.SemiBold, maxLines = 1)
            }
        }

        @Composable
        fun Controls(modifier: Modifier) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (v.isPrep) {
                    T("Recording. Tap ✕ to go back (the clip is deleted)", 13.sp, color = C.Text,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(glass).padding(horizontal = 10.dp, vertical = 6.dp))
                    return@Column
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (v.rounds != null) RoundButton(v.color, onRound, onUndoRound, Modifier.size(width = 120.dp, height = 64.dp), "+1")
                    if (v.canFinish) SecondaryButton(if (hasNext) "Next" else "Finish", onFinish, Modifier.width(120.dp), height = 64.dp, bg = glass)
                }
                if (v.laps != null) StopButton(onSlide, Modifier.width(280.dp).height(64.dp))
                else SlideToPause(onSlide, glass, Modifier.width(280.dp), height = 56.dp, text = if (competition) "SLIDE TO STOP" else "SLIDE TO PAUSE")
            }
        }

        if (wide) {
            Controls(Modifier.align(Alignment.BottomStart))
            Box(Modifier.align(Alignment.BottomEnd)) { Clock() }
        } else {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.End) {
                Clock()
                Spacer(Modifier.height(12.dp))
                Controls(Modifier.fillMaxWidth())
            }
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
    v: View, muted: Boolean,
    onClose: () -> Unit, onPause: () -> Unit, onSound: () -> Unit, onFinish: () -> Unit,
    onRound: () -> Unit, onUndoRound: () -> Unit,
    hasNext: Boolean,
) {
    val chip = if (v.bg == C.TabataBg) C.TabataChip else C.Card
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TopRow(v, muted, onClose, onSound, chip)
        if (v.badge != null && !v.isPrep) {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.clip(RoundedCornerShape(18.dp)).background(chip).padding(horizontal = 20.dp, vertical = 8.dp)) {
                T(v.badge, 28.sp, FontWeight.SemiBold, v.color, maxLines = 1)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val ring = minOf(maxWidth, maxHeight - 8.dp)
            Ring(v.fill, v.color, v.track, ring, stroke = 12.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T(v.caption, 18.sp, FontWeight.SemiBold, v.color, spacing = 1.5.sp, maxLines = 1)
                    Digits(v.digits, fitSize(v.digits, ring * 0.78f, if (v.isPrep) 140f else 96f))
                    if (v.laps != null) Digits(v.info, 26.sp, weight = FontWeight.SemiBold)
                    else if (v.info.isNotBlank()) T(v.info, if (v.isPrep) 16.sp else 24.sp, FontWeight.SemiBold, if (v.isPrep) C.Muted else C.Text, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        v.segments?.let { (doneN, total) ->
            if (total in 2..40) {
                SegmentBar(total, doneN, v.color, if (v.bg == C.TabataBg) C.TabataChip else C.Chip, C.Text)
                Spacer(Modifier.height(20.dp))
            }
        }
        if (v.isPrep) {
            T("Tap ✕ to go back", 14.sp, color = C.Faint)
            Spacer(Modifier.height(8.dp))
            return@Column
        }
        v.laps?.let { rows ->
            // Always the same height, so nothing jumps when the first lap is logged.
            val h = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.17f).dp
            Column(Modifier.fillMaxWidth().height(h).verticalScroll(rememberScrollState())) {
                if (rows.size > 1) LapList(rows.dropLast(1))
            }
            Spacer(Modifier.height(12.dp))
        }
        v.rounds?.let { n ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T("$n", 40.sp, FontWeight.SemiBold, C.Text, maxLines = 1)
                    T(v.roundWord, 11.sp, FontWeight.SemiBold, C.Muted, spacing = 1.5.sp)
                }
                Spacer(Modifier.width(12.dp))
                RoundButton(v.color, onRound, onUndoRound, Modifier.weight(1f).height(76.dp), v.roundLabel)
            }
            T("Hold to undo", 12.sp, color = C.Faint, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(14.dp))
        }
        if (v.canFinish) {
            SecondaryButton(if (hasNext) "Next" else "Finish", onFinish, Modifier.fillMaxWidth(), height = 64.dp, bg = chip)
            Spacer(Modifier.height(12.dp))
        }
        if (v.laps != null) StopButton(onPause, Modifier.fillMaxWidth().height(84.dp))
        else SlideToPause(onPause, chip, Modifier.fillMaxWidth(), height = 60.dp, text = v.slideText)
    }
}

/** Sideways: like a gym wall clock. Digits fill the screen; everything else is a thin line top and bottom. */
@Composable
private fun WideLayout(
    v: View, muted: Boolean,
    onClose: () -> Unit, onPause: () -> Unit, onSound: () -> Unit, onFinish: () -> Unit,
    onRound: () -> Unit, onUndoRound: () -> Unit, hasNext: Boolean,
) {
    val chip = if (v.bg == C.TabataBg) C.TabataChip else C.Card
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.Close, if (v.isPrep) "Back" else "Pause", onClose, bg = chip, size = 44.dp, iconSize = 18.dp)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                T(v.top, 22.sp, FontWeight.SemiBold, C.Text, maxLines = 1)
                T("   " + v.caption, 22.sp, FontWeight.SemiBold, v.color, spacing = 1.sp, maxLines = 1)
            }
            CircleButton(if (muted) Icons.SoundOff else Icons.SoundOn, if (muted) "Sound on" else "Mute", onSound, bg = chip, size = 44.dp, iconSize = 18.dp)
        }
        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                // As big as fits: limited by width, or by the height left between the top and bottom lines.
                val byHeight = maxHeight.value / 1.08f
                val size = fitSize(v.digits, maxWidth, byHeight)
                // Poppins puts digits low in their line box; lift by ~0.14 em so the numbers sit dead centre.
                Box(Modifier.offset(y = (-0.14f * size.value).dp)) {
                    Digits(v.digits, size, weight = FontWeight.Normal)
                }
            }
            if (!v.isPrep) v.rounds?.let { n ->
                Spacer(Modifier.width(16.dp))
                Column(Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T("$n", 52.sp, FontWeight.SemiBold, C.Text, maxLines = 1)
                    T(v.roundWord, 11.sp, FontWeight.SemiBold, C.Muted, spacing = 1.5.sp)
                    Spacer(Modifier.height(10.dp))
                    RoundButton(v.color, onRound, onUndoRound, Modifier.fillMaxWidth().height(110.dp), if (v.roundWord == "LAPS") "Lap" else "+1")
                    T("Hold to undo", 11.sp, color = C.Faint, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (v.badge != null && !v.isPrep) {
                T(v.badge, 22.sp, FontWeight.SemiBold, v.color, maxLines = 1)
                Spacer(Modifier.width(18.dp))
            }
            if (v.laps != null) {
                Digits(v.info, 22.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.width(18.dp))
            } else if (v.info.isNotBlank()) {
                T(v.info, 22.sp, FontWeight.SemiBold, if (v.isPrep) C.Muted else C.Text, maxLines = 1)
                Spacer(Modifier.width(18.dp))
            }
            Box(Modifier.weight(1f)) {
                val seg = v.segments
                if (seg != null && seg.second in 2..40) {
                    SegmentBar(seg.second, seg.first, v.color, if (v.bg == C.TabataBg) C.TabataChip else C.Chip, C.Text)
                } else {
                    ProgressBar(v.fill, v.color, v.track)
                }
            }
            Spacer(Modifier.width(18.dp))
            if (v.isPrep) {
                T("Tap ✕ to go back", 14.sp, color = C.Faint, maxLines = 1)
            } else {
                if (v.canFinish) {
                    SecondaryButton(if (hasNext) "Next" else "Finish", onFinish, Modifier.width(120.dp), height = 48.dp, bg = chip)
                    Spacer(Modifier.width(12.dp))
                }
                if (v.laps != null) StopButton(onPause, Modifier.width(260.dp).height(52.dp))
                else SlideToPause(onPause, chip, Modifier.width(260.dp), height = 48.dp, text = v.slideText)
            }
        }
    }
}

/** Tap to count a round; press and hold to take one off. A short buzz confirms either. */
@Composable
private fun RoundButton(color: Color, onRound: () -> Unit, onUndo: () -> Unit, modifier: Modifier, label: String) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        modifier.clip(RoundedCornerShape(20.dp)).background(color)
            .semantics { role = Role.Button; contentDescription = "Add a round. Hold to undo." }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onRound() },
                    onLongPress = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onUndo() },
                )
            },
        contentAlignment = Alignment.Center,
    ) { T(label, 24.sp, FontWeight.Bold, C.Bg, maxLines = 1) }
}

/** Stopwatch only: stops the clock the moment a finger lands, not when it lifts, so the time is as exact as it can be. */
@Composable
private fun StopButton(onStop: () -> Unit, modifier: Modifier) {
    val action by androidx.compose.runtime.rememberUpdatedState(onStop)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFFFF5C5C))
            .semantics { role = Role.Button; contentDescription = "Stop"; onClick { action(); true } }
            .pointerInput(Unit) {
                detectTapGestures(onPress = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); action() })
            },
        contentAlignment = Alignment.Center,
    ) { T("Stop", 24.sp, FontWeight.Bold, C.Bg, maxLines = 1) }
}

/** Drag the knob all the way right to pause. A short or accidental drag springs back. */
@Composable
private fun SlideToPause(onPause: () -> Unit, track: Color, modifier: Modifier, height: Dp, text: String = "SLIDE TO PAUSE") {
    // The drag handler outlives recompositions: always call what the slider does now
    // (Death by → rest: "you failed" becomes "pause"), not what it did when the drag handler was set up.
    val action by androidx.compose.runtime.rememberUpdatedState(onPause)
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    var widthPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val knobPx = with(density) { (height - 8.dp).toPx() }
    val maxX = (widthPx - knobPx - with(density) { 8.dp.toPx() }).coerceAtLeast(1f)
    Box(
        modifier.height(height).clip(RoundedCornerShape(50)).background(track)
            .onSizeChanged { widthPx = it.width }
            .semantics { contentDescription = text.lowercase().replaceFirstChar { it.uppercase() }; role = Role.Button; onClick { action(); true } },
        contentAlignment = Alignment.CenterStart,
    ) {
        T(text, 13.sp, FontWeight.SemiBold, C.Muted, Modifier.fillMaxWidth().padding(start = height), align = TextAlign.Center, spacing = 1.5.sp, maxLines = 1)
        Box(
            Modifier.padding(4.dp).offset { IntOffset(x.value.roundToInt(), 0) }.size(height - 8.dp)
                .clip(CircleShape).background(C.Text)
                .pointerInput(maxX) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (x.value > maxX * 0.85f) { x.snapTo(0f); action() } else x.animateTo(0f)
                            }
                        },
                        onDragCancel = { scope.launch { x.animateTo(0f) } },
                    ) { change, dx ->
                        change.consume()
                        scope.launch { x.snapTo((x.value + dx).coerceIn(0f, maxX)) }
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Pause, null, tint = C.Bg, modifier = Modifier.size(18.dp)) }
    }
}

/** Stopwatch / Countdown: small corner switch for the get-ready countdown. Lit when on. */
@Composable
private fun PrepSwitch(sec: Int, on: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).widthIn(min = 44.dp).clip(CircleShape)
            .background(if (on) color else C.Card)
            .semantics { stateDescription = if (on) "On" else "Off" }
            .clickable(onClickLabel = if (on) "Turn off" else "Turn on", role = Role.Switch, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$sec second get-ready countdown" }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { T("${sec}s", 15.sp, FontWeight.SemiBold, if (on) C.Bg else C.Faint, maxLines = 1) }
}

/**
 * After Ready: the timer screen, waiting. Prop the phone up, then tap anywhere to start
 * (the get-ready countdown runs first). Back returns to setup to change anything.
 */
@Composable
private fun WaitingScreen(
    workout: Workout, prepSec: Int, onStart: () -> Unit, onBack: () -> Unit, video: VideoSetup? = null, camError: String? = null,
    prepSwitch: Int? = null, // Stopwatch / Countdown: seconds the corner get-ready switch gives when on
    onPrepSwitch: () -> Unit = {},
) {
    val color = workout.mode.color()
    val time = fmt(workout.totalSec ?: 0)
    val wideHint = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val hint = camError ?: when {
        video != null && wideHint -> "Recording starts when you tap · the clock can't be paused"
        video != null -> "Want it sideways? Turn the phone now: the video keeps the way it's held when you tap"
        prepSec > 0 -> "${prepSec} s get-ready countdown first"
        else -> "Starts straight away"
    }
    // Filming: the camera shows through, so you can frame yourself before starting.
    BoxWithConstraints(
        Modifier.fillMaxSize().background(if (video != null) C.Bg.copy(alpha = 0.35f) else C.Bg).systemBarsPadding()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Start", onClick = onStart),
    ) {
        val wide = maxWidth > maxHeight
        HideBarsWhen(wide)
        if (wide) {
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(Icons.Back, "Back to settings", onBack, size = 44.dp, iconSize = 18.dp)
                    T(workout.header, 22.sp, FontWeight.SemiBold, C.Text, Modifier.weight(1f), align = TextAlign.Center, maxLines = 1)
                    if (prepSwitch != null) PrepSwitch(prepSwitch, prepSec > 0, color, onPrepSwitch) else Spacer(Modifier.width(44.dp))
                }
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(150.dp).clip(CircleShape).background(C.Card), contentAlignment = Alignment.Center) {
                        Icon(Icons.Play, null, tint = color, modifier = Modifier.size(70.dp).offset(x = 5.dp))
                    }
                    Spacer(Modifier.width(36.dp))
                    Column {
                        Digits(time, 120.sp, weight = FontWeight.Normal)
                        T("Tap anywhere to start", 22.sp, FontWeight.SemiBold, color)
                        T(hint, 15.sp, color = C.Faint)
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(Icons.Back, "Back to settings", onBack)
                    T(workout.header, 20.sp, FontWeight.SemiBold, C.Text, Modifier.weight(1f).padding(horizontal = 8.dp), align = TextAlign.Center, spacing = 0.5.sp, maxLines = 1)
                    if (prepSwitch != null) PrepSwitch(prepSwitch, prepSec > 0, color, onPrepSwitch) else Spacer(Modifier.width(44.dp))
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val ring = minOf(maxWidth, maxHeight - 8.dp)
                    Ring(0f, color, C.Track, ring, stroke = 12.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Play, null, tint = color, modifier = Modifier.size(ring * 0.28f).offset(x = ring * 0.02f))
                            Spacer(Modifier.height(14.dp))
                            T("Tap to start", 24.sp, FontWeight.SemiBold, C.Text)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                T(hint, 15.sp, color = C.Muted)
                // Stopwatch / Countdown: the corner switch is the only setting here, so no hint needed.
                if (prepSwitch == null) {
                    Spacer(Modifier.height(6.dp))
                    T("‹ to change settings", 14.sp, color = C.Faint)
                }
                Spacer(Modifier.height(8.dp))
            }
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

/** Stopwatch laps, newest first: lap number, lap time, overall time. */
@Composable
private fun LapList(rows: List<LapRow>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        T("LAP", 11.sp, FontWeight.SemiBold, C.Faint, Modifier.weight(1f), spacing = 1.5.sp)
        T("TIME", 11.sp, FontWeight.SemiBold, C.Faint, Modifier.width(104.dp), align = TextAlign.End, spacing = 1.5.sp)
        T("TOTAL", 11.sp, FontWeight.SemiBold, C.Faint, Modifier.width(104.dp), align = TextAlign.End, spacing = 1.5.sp)
    }
    CardBox(Modifier.fillMaxWidth()) {
        rows.asReversed().forEachIndexed { i, r ->
            if (i > 0) Divider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                T("${r.n}", 15.sp, color = C.Muted, modifier = Modifier.weight(1f))
                T(fmtTenths(r.ms), 18.sp, FontWeight.Medium, modifier = Modifier.width(104.dp), align = TextAlign.End, maxLines = 1)
                T(fmtTenths(r.at), 14.sp, color = C.Faint, modifier = Modifier.width(104.dp), align = TextAlign.End, maxLines = 1)
            }
        }
    }
}

/** The stopwatch, stopped: the time, every lap (including the one you stopped in), and straight into another go. */
@Composable
private fun StoppedScreen(v: View, onBack: () -> Unit, onRestart: () -> Unit, onResume: () -> Unit) {
    @Composable
    fun Info() {
        T("FINISHED", 15.sp, FontWeight.SemiBold, C.Muted, spacing = 2.sp)
        Spacer(Modifier.height(6.dp))
        Digits(v.digits, fitSize(v.digits, 320.dp, 96f), C.Text)
        if (v.laps != null && v.laps.size > 1) {
            Spacer(Modifier.height(16.dp))
            LapList(v.laps)
        }
    }

    // Stop is hit in a hurry: ignore the buttons for a moment, so a second tap can't wipe the time.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(500); armed = true }

    @Composable
    fun Buttons() {
        PrimaryButton("Tap to start again", v.color, { if (armed) onRestart() }, height = 84.dp)
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Resume", { if (armed) onResume() }, Modifier.fillMaxWidth(), height = 52.dp)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(C.Bg).systemBarsPadding()) {
        val wide = maxWidth > maxHeight
        HideBarsWhen(wide)
        if (wide) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.align(Alignment.Top)) { CircleButton(Icons.Back, "Back", onBack, bg = C.Card) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { Info() }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.width(280.dp)) { Buttons() }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                CircleButton(Icons.Back, "Back", onBack, bg = C.Card)
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) { Info() }
                Buttons()
            }
        }
    }
}

@Composable
private fun PausedScreen(
    v: View, elapsedMs: Long, onResume: () -> Unit, onEnd: () -> Unit,
    endText: String = "End workout", showWorkoutTime: Boolean = true,
) {

    @Composable
    fun Info() {
        T("PAUSED", 15.sp, FontWeight.SemiBold, C.Muted, spacing = 2.sp)
        Spacer(Modifier.height(6.dp))
        Digits(v.digits, fitSize(v.digits, 320.dp, 88f), C.Text)
        if (v.info.isNotBlank()) T(v.info, 22.sp, FontWeight.SemiBold, C.Text, align = TextAlign.Center)
        if (showWorkoutTime) {
            Spacer(Modifier.height(4.dp))
            T("Workout time ${fmtMs(elapsedMs)}", 14.sp, color = C.Faint)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(C.Bg).systemBarsPadding()) {
        HideBarsWhen(maxWidth > maxHeight)
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { Info() }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.width(280.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Resume", v.color, onResume)
                    SecondaryButton(endText, onEnd, Modifier.fillMaxWidth(), height = 52.dp)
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
                SecondaryButton(endText, onEnd, Modifier.fillMaxWidth(), height = 52.dp)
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
        is AmrapBlock -> {
            val n = e.lapCount(0)
            if (n > 0) Result("$n", if (n == 1) "round · ${fmt(b.capSec)}" else "rounds · ${fmt(b.capSec)}")
            else Result(fmtMs(e.blockDurationMs(0) ?: total), "AMRAP")
        }
        is EmomBlock -> Result("${e.completedWork(0)}/${b.rounds}", "rounds · every ${fmtMin(b.everySec)}")
        is TabataBlock -> Result("${e.completedWork(0)}/${b.rounds * b.sets}", "rounds · ${fmtMs(total)}")
        is RestBlock -> Result(fmtMs(total), "")
        is AltEmomBlock -> Result("${e.completedWork(0)}/${b.rounds}", "rounds · every ${fmtMin(b.everySec)}")
        is DeathByBlock -> {
            val n = e.completedWork(0)
            val what = b.movement.trim().ifEmpty { "reps" }
            Result("$n", (if (n == 1) "full round" else "full rounds") + " · ${b.totalReps(n)} $what")
        }
        is IntervalsBlock -> Result("${e.completedWork(0)}/${b.items.size * b.repeats}", "intervals · ${fmtMs(total)}")
        is StopwatchBlock -> {
            val n = e.lapCount(0)
            Result(fmtMs(e.blockDurationMs(0) ?: total), if (n == 0) "Stopwatch" else if (n == 1) "1 lap" else "$n laps")
        }
        is CountdownBlock -> Result(fmt(b.sec), "Countdown done")
    }
}

/** One line per timer in a "2 × AMRAP" style workout: (setting, result). */
private fun repeatLines(e: TimerEngine): List<Pair<String, String>> {
    val w = e.workout
    return w.blocks.mapIndexedNotNull { i, b ->
        when (b) {
            is AmrapBlock -> {
                val n = e.lapCount(i)
                fmt(b.capSec) to if (n == 1) "1 round" else "$n rounds"
            }
            is ForTimeBlock -> {
                val d = e.blockDurationMs(i)
                val capped = b.capSec != null && d != null && d >= b.capSec * 1000L
                (b.capSec?.let { "cap ${fmt(it)}" } ?: "no cap") to when {
                    d == null -> "—"
                    capped -> "Capped"
                    else -> fmtMs(d)
                }
            }
            is EmomBlock -> "${fmtMin(b.everySec)} × ${b.rounds}" to "${e.completedWork(i)}/${b.rounds} rounds"
            is AltEmomBlock -> "${fmtMin(b.everySec)} × ${b.rounds} · " + b.names.indices.joinToString("/") { ('A' + it).toString() } to
                "${e.completedWork(i)}/${b.rounds} rounds"
            is DeathByBlock -> {
                val n = e.completedWork(i)
                (b.movement.trim().ifEmpty { "Death by" }) to (if (n == 1) "1 round" else "$n rounds")
            }
            else -> null
        }
    }
}

private fun TimerEngine.blockTotal(): Long =
    workout.blocks.indices.sumOf { blockDurationMs(it) ?: 0L }

@Composable
private fun FinishedScreen(e: TimerEngine, onDone: () -> Unit, filmed: Boolean = false, saving: Boolean = false, saved: Uri? = null) {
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
            if (e.workout.isRepeat) {
                val lines = remember { repeatLines(e) }
                Spacer(Modifier.height(16.dp))
                CardBox(Modifier.fillMaxWidth()) {
                    lines.forEachIndexed { i, (setting, result) ->
                        if (i > 0) Divider()
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                                T("${i + 1}", 14.sp, FontWeight.Bold, C.Bg)
                            }
                            T(setting, 15.sp, color = C.Muted, modifier = Modifier.weight(1f), maxLines = 1)
                            T(result, 24.sp, FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                T("Total time ${fmtMs(e.blockTotal())}", 15.sp, color = C.Muted)
            } else {
                Digits(r.big, fitSize(r.big, 320.dp, 80f), C.Text, FontWeight.Medium)
                T(r.sub, 16.sp, color = C.Muted, align = TextAlign.Center)
                val splits = remember { if (e.workout.blocks.first() is StopwatchBlock) e.splits(0) else emptyList() }
                if (splits.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    CardBox(Modifier.fillMaxWidth()) {
                        var at = 0L
                        splits.forEachIndexed { i, d ->
                            at += d
                            if (i > 0) Divider()
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                T("Lap ${i + 1}", 15.sp, color = C.Muted, modifier = Modifier.weight(1f))
                                // Tenths, so the laps visibly add up to the running total.
                                T(fmtTenths(d), 18.sp, FontWeight.Medium)
                                T(fmtTenths(at), 14.sp, color = C.Faint, modifier = Modifier.width(84.dp), align = TextAlign.End)
                            }
                        }
                    }
                }
            }
        }
        if (filmed) {
            val ctx = LocalContext.current
            CardBox(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T(
                            when { saving -> "Saving video…"; saved != null -> "Video saved"; else -> "Video couldn't be saved" },
                            16.sp, FontWeight.SemiBold,
                        )
                        if (saved != null) T("Gallery › Movies › chalk", 14.sp, color = C.Muted)
                    }
                    if (saved != null) SecondaryButton("Share", {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("video/mp4")
                            .putExtra(android.content.Intent.EXTRA_STREAM, saved)
                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        ctx.startActivity(android.content.Intent.createChooser(send, null))
                    }, Modifier.width(110.dp), bg = C.Chip)
                }
            }
        }
        PrimaryButton("Done", color, onDone, icon = null)
    }
}
