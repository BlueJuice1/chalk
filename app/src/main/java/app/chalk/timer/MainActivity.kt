package app.chalk.timer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.chalk.timer.cues.Cues
import app.chalk.timer.data.Store
import app.chalk.timer.model.Mode
import app.chalk.timer.model.StopwatchBlock
import app.chalk.timer.model.Workout
import app.chalk.timer.ui.ChalkTheme
import app.chalk.timer.ui.HomeScreen
import app.chalk.timer.ui.LastWorkout
import app.chalk.timer.ui.LocalLastWorkout
import app.chalk.timer.ui.MixBuilder
import app.chalk.timer.ui.RunScreen
import app.chalk.timer.ui.SettingsScreen
import app.chalk.timer.ui.SetupAmrap
import app.chalk.timer.ui.SetupCountdown
import app.chalk.timer.ui.SetupEmom
import app.chalk.timer.ui.SetupForTime
import app.chalk.timer.ui.SetupTabata
import app.chalk.timer.video.FilmState
import app.chalk.timer.video.LocalFilm
import app.chalk.timer.video.VideoSetup

object BuildConfigInfo {
    var versionName: String = ""
}

private sealed interface Route {
    data object Home : Route
    data class Setup(val mode: Mode, val last: Workout? = null) : Route
    data class Run(val workout: Workout, val from: Mode, val video: VideoSetup? = null) : Route
    data object Settings : Route
}

class MainActivity : ComponentActivity() {
    private lateinit var cues: Cues

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Volume buttons always set the media volume here (that's what the beeps use).
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        // Menus stay upright; the workout screen turns with the phone (see RunScreen).
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        BuildConfigInfo.versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull() ?: ""
        val store = Store(this).also { it.dropOldLog() }
        cues = Cues(this)
        setContent { ChalkTheme { App(store, cues) } }
    }

    override fun onDestroy() {
        cues.release()
        super.onDestroy()
    }
}

@Composable
private fun App(store: Store, cues: Cues) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var route by remember { mutableStateOf<Route>(Route.Home) }
    var settings by remember { mutableStateOf(store.loadSettings()) }

    val home = { route = Route.Home }
    val film = remember { FilmState(context) }
    var startNow by remember { mutableStateOf(false) } // …already going, rather than on its start screen
    val start = { mode: Mode -> { w: Workout -> startNow = false; store.saveLast(mode, w); route = Route.Run(w, mode, film.on) } }
    var runId by remember { androidx.compose.runtime.mutableIntStateOf(0) } // goes up to start the same timer afresh

    BackHandler(enabled = route !is Route.Home && route !is Route.Run) { route = Route.Home }

    // Android 13+: ask once, before the first workout, to show the running clock as a notification.
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) {}
    val onRun = route is Route.Run
    androidx.compose.runtime.LaunchedEffect(onRun) {
        if (onRun && android.os.Build.VERSION.SDK_INT >= 33 && !store.askedNotifications &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            store.askedNotifications = true
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Setup screens offer the last multi-part workout back, until you're already editing one.
    val last = (route as? Route.Setup)?.takeIf { it.last == null }?.let { r ->
        remember(r) { store.loadLast(r.mode) }?.let { w -> LastWorkout(w) { route = Route.Setup(r.mode, w) } }
    }
    CompositionLocalProvider(LocalFilm provides film, LocalLastWorkout provides last) {
    when (val r = route) {
        Route.Home -> HomeScreen(
            onMode = { route = Route.Setup(it) },
            onStopwatch = { startNow = false; route = Route.Run(Workout(listOf(StopwatchBlock), false), Mode.STOPWATCH, film.on) },
            onSettings = { route = Route.Settings },
        )
        is Route.Setup -> androidx.compose.runtime.key(r) { when (r.mode) {
            Mode.FOR_TIME -> SetupForTime(store, r.last, home, start(r.mode))
            Mode.AMRAP -> SetupAmrap(store, r.last, home, start(r.mode))
            Mode.EMOM -> SetupEmom(store, r.last, home, start(r.mode))
            Mode.TABATA -> SetupTabata(store, r.last, home, start(r.mode))
            Mode.COUNTDOWN -> SetupCountdown(store, r.last, home, start(r.mode))
            Mode.MIX, Mode.REST, Mode.STOPWATCH -> MixBuilder(store, r.last, home, start(Mode.MIX))
        } }
        is Route.Run -> {
          // Stopwatch and Countdown: their own get-ready switch, shown on the start screen.
          val tool = when (r.from) { Mode.STOPWATCH -> "stopwatch"; Mode.COUNTDOWN -> "countdown"; else -> null }
          androidx.compose.runtime.key(runId) { RunScreen(
            workout = r.workout,
            settings = settings,
            toolPrep = tool?.let { store.toolPrep(it) },
            onToolPrep = { on -> tool?.let { store.setToolPrep(it, on) } },
            cues = cues,
            // Stopwatch has no setup screen: back from it goes home.
            onExit = { route = if (r.from == Mode.STOPWATCH) Route.Home else Route.Setup(r.from, r.workout) },
            onCancelled = { film.on = r.video }, // the film choice is still wanted too
            onAgain = { now -> startNow = now; runId++; route = r.copy(video = film.on) },
            startNow = startNow,
            video = r.video,
            onFilmingStarted = { film.on = null }, // filming is per workout: off again for the next one
          ) }
        }
        Route.Settings -> SettingsScreen(settings, { settings = it; store.saveSettings(it) }, home)
    }
    }
}
