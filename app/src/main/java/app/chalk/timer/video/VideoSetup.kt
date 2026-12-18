package app.chalk.timer.video

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** For me: pause works as normal. Competition: the clock can't be paused; you can only stop. */
enum class FilmMode { FOR_ME, COMPETITION }

data class VideoSetup(
    val mode: FilmMode = FilmMode.FOR_ME,
    val front: Boolean = false,
    val athlete: String = "",
    val event: String = "",
    val hd1080: Boolean = true,
    val audio: Boolean = true, // false if the microphone permission was refused: silent video
)

/**
 * Whether the next workout is filmed. Switched on from the camera icon on a setup screen and
 * switched off again once a filmed workout starts, so you never film by accident next time.
 * The sheet's choices (camera, names, quality) are remembered on the phone.
 */
class FilmState(context: Context) {
    private val prefs = context.getSharedPreferences("video", Context.MODE_PRIVATE)
    var on by mutableStateOf<VideoSetup?>(null)

    fun last() = VideoSetup(
        mode = if (prefs.getString("mode", "") == "competition") FilmMode.COMPETITION else FilmMode.FOR_ME,
        front = prefs.getBoolean("front", false),
        athlete = prefs.getString("athlete", "") ?: "",
        event = prefs.getString("event", "") ?: "",
        hd1080 = prefs.getBoolean("hd1080", true),
    )

    fun remember(v: VideoSetup) {
        prefs.edit()
            .putString("mode", if (v.mode == FilmMode.COMPETITION) "competition" else "forme")
            .putBoolean("front", v.front).putString("athlete", v.athlete).putString("event", v.event)
            .putBoolean("hd1080", v.hd1080).apply()
    }
}

val LocalFilm = staticCompositionLocalOf<FilmState> { error("no FilmState") }
