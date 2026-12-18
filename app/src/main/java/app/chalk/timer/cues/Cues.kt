package app.chalk.timer.cues

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

enum class Beep(val hz: Double, val ms: Int) {
    SHORT(880.0, 160),
    GO(1320.0, 650),
    REST(660.0, 650),
    END(1320.0, 1200),
}

/**
 * Beeps are generated on the phone as sine tones (no sound files, no network).
 * Voice uses the phone's own text-to-speech engine.
 */
class Cues(context: Context) {
    private val app = context.applicationContext
    private val sampleRate = 44_100
    private val tracks = mutableMapOf<Beep, AudioTrack>()
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun warmUpVoice() {
        if (tts != null) return
        tts = TextToSpeech(app) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setAudioAttributes(attrs)
                ttsReady = true
            }
        }
    }

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun beep(b: Beep) {
        val t = tracks.getOrPut(b) { makeTrack(b) }
        try {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        } catch (_: IllegalStateException) {
        }
    }

    fun say(text: String) {
        if (!ttsReady) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "chalk")
    }

    fun buzz(ms: Long) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun release() {
        tracks.values.forEach { it.release() }
        tracks.clear()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    private fun makeTrack(b: Beep): AudioTrack {
        val n = sampleRate * b.ms / 1000
        val data = ShortArray(n)
        val fade = sampleRate / 100 // 10 ms fade in/out so it doesn't click
        for (i in 0 until n) {
            val env = min(1.0, min(i, n - 1 - i).toDouble() / fade)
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
