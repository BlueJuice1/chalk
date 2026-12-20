package app.chalk.timer.cues

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** [pips] > 1 plays that many short pips with gaps (used for halfway / 1 minute left). */
enum class Beep(val hz: Double, val ms: Int, val pips: Int = 1) {
    SHORT(880.0, 160),
    GO(1320.0, 650),
    REST(660.0, 650),
    END(1320.0, 1200),
    DOUBLE(1100.0, 360, 2),
}

/**
 * Beeps are generated on the phone as sine tones (no sound files, no network).
 * They play on the media volume (so the volume buttons control them, together with
 * any music), and music is briefly turned down under each beep so it cuts through.
 * The 3-2-1 pips keep it down until the beep after them has finished, so it doesn't pump back up between pips.
 */
class Cues(context: Context) {
    private val app = context.applicationContext
    private val sampleRate = 44_100
    private val tracks = mutableMapOf<Beep, AudioTrack>()
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    // Ask other apps (music) to duck while beeps play; let go shortly after the last beep.
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener { }
        .build()
    private val handler = Handler(Looper.getMainLooper())
    private val releaseFocus = Runnable { audio.abandonAudioFocusRequest(focus) }

    private fun duck(ms: Int) {
        handler.removeCallbacks(releaseFocus)
        audio.requestAudioFocus(focus)
        handler.postDelayed(releaseFocus, ms + 400L)
    }

    fun beep(b: Beep) {
        // A 3-2-1 pip is always followed by another sound within a second: hold the music down through the gap.
        duck(if (b == Beep.SHORT) b.ms + 1_300 else b.ms)
        val t = tracks.getOrPut(b) { makeTrack(b) }
        try {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        } catch (_: IllegalStateException) {
        }
    }

    fun buzz(ms: Long) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun release() {
        handler.removeCallbacks(releaseFocus)
        audio.abandonAudioFocusRequest(focus)
        tracks.values.forEach { it.release() }
        tracks.clear()
    }

    private fun makeTrack(b: Beep): AudioTrack {
        val n = sampleRate * b.ms / 1000
        val data = ShortArray(n)
        val fade = sampleRate / 100 // 10 ms fade in/out so it doesn't click
        // Split into pips: each pip is on for 60% of its slot, silent for the rest.
        val slot = n / b.pips
        val on = if (b.pips == 1) slot else slot * 6 / 10
        for (i in 0 until n) {
            val j = i % slot
            if (j >= on) continue
            val env = min(1.0, min(j, on - 1 - j).toDouble() / fade)
            data[i] = (sin(2 * PI * b.hz * i / sampleRate) * env * 0.8 * Short.MAX_VALUE).toInt().toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(n * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(data, 0, n)
        return track
    }
}
