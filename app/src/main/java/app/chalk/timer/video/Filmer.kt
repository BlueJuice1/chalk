package app.chalk.timer.video

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Log
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.effects.Frame
import androidx.camera.effects.OverlayEffect
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.LifecycleOwner
import app.chalk.timer.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where the timer is right now, as the video should show it. Written by the UI, read by the camera thread. */
data class OverlaySnap(
    val title: String = "",
    val digits: String = "",
    val caption: String = "",
    val line: String = "",
    val paused: Boolean = false,
)

/**
 * Records the workout with the clock burned into every frame (so the video stands on its own as proof).
 * Uses CameraX on the phone only: the file goes to Movies/chalk and nothing is uploaded anywhere.
 */
class Filmer(private val context: Context, private val setup: VideoSetup) {
    @Volatile var snap = OverlaySnap()

    private val thread = HandlerThread("chalk-overlay").apply { start() }
    private val handler = Handler(thread.looper)
    private var provider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var discard = false
    @Volatile private var stamp = "" // set when recording starts
    private val labelTop = listOf(setup.athlete.trim(), setup.event.trim()).filter { it.isNotEmpty() }.joinToString(" · ")

    private val effect = OverlayEffect(CameraEffect.VIDEO_CAPTURE, 0, handler) { Log.w("chalk", "overlay", it) }
        .apply { setOnDrawListener { frame -> draw(frame); true } }

    /** Shows the camera in [view] and gets the recorder ready. [onError] gets a short message. */
    fun bind(owner: LifecycleOwner, view: PreviewView, onError: (String) -> Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val p = future.get().also { provider = it }
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val quality = if (setup.hd1080) Quality.FHD else Quality.HD
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality)))
                    .build()
                val vc = VideoCapture.withOutput(recorder).also { videoCapture = it }
                val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(vc).addEffect(effect).build()
                val selector = if (setup.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                p.unbindAll()
                p.bindToLifecycle(owner, selector, group)
            } catch (t: Throwable) {
                Log.w("chalk", "camera", t)
                onError("Couldn't open the camera")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /** Start recording. [rotation] is the screen's Surface.ROTATION_* so the video comes out the right way up. */
    @SuppressLint("MissingPermission") // checked by the caller; audio only if granted
    fun start(rotation: Int, withAudio: Boolean, onSaved: (Uri?) -> Unit) {
        val vc = videoCapture ?: return onSaved(null)
        vc.targetRotation = rotation
        stamp = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault()).format(Date())
        val name = "chalk-" + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/chalk")
        }
        val out = MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values).build()
        val pending = vc.output.prepareRecording(context, out).let { if (withAudio) it.withAudioEnabled() else it }
        recording = pending.start(ContextCompat.getMainExecutor(context)) { ev ->
            if (ev is VideoRecordEvent.Finalize) {
                val uri = ev.outputResults.outputUri.takeIf { it != Uri.EMPTY }
                if (discard && uri != null) {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    onSaved(null)
                } else {
                    if (ev.hasError()) Log.w("chalk", "record error ${ev.error}", ev.cause)
                    onSaved(uri)
                }
            }
        }
    }

    val isRecording get() = recording != null

    /** Stop and keep the video. */
    fun stop() { recording?.stop(); recording = null }

    /** Stop and delete the video (left during the get-ready countdown). */
    fun cancel() { discard = true; stop() }

    fun release() {
        stop()
        provider?.unbindAll()
        effect.close()
        thread.quitSafely()
    }

    // ---------------- Drawing the clock into the video ----------------

    private fun font(id: Int) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT
    private val regular = font(R.font.poppins_regular)
    private val semibold = font(R.font.poppins_semibold)
    private val bold = font(R.font.poppins_bold)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 15, 17, 19) }
    private val accent = Color.rgb(255, 159, 67)

    private fun draw(frame: Frame) {
        val c = frame.overlayCanvas
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val crop = frame.cropRect
        val rot = frame.rotationDegrees
        // Draw in "as watched" coordinates (upright, cropped) and map that onto the raw buffer.
        val w = if (rot % 180 == 0) crop.width() else crop.height()
        val h = if (rot % 180 == 0) crop.height() else crop.width()
        val toScreen = Matrix().apply {
            postTranslate(-crop.left.toFloat(), -crop.top.toFloat())
            postRotate(rot.toFloat())
            val r = RectF(0f, 0f, crop.width().toFloat(), crop.height().toFloat()).also { mapRect(it) }
            postTranslate(-r.left, -r.top)
            if (frame.isMirroring) { postScale(-1f, 1f); postTranslate(w.toFloat(), 0f) }
        }
        val toBuffer = Matrix().also { toScreen.invert(it) }
        c.save()
        c.concat(toBuffer)
        drawUpright(c, w.toFloat(), h.toFloat())
        c.restore()
    }

    private fun drawUpright(c: Canvas, w: Float, h: Float) {
        val s = snap
        val u = minOf(w, h) / 100f // 1 unit = 1% of the short side
        val pad = 3f * u

        // Bottom right: the clock.
        val digitsSize = 16f * u
        val small = 3.4f * u
        paint.typeface = regular; paint.textSize = digitsSize
        val digitsW = paint.measureText(s.digits)
        paint.typeface = semibold; paint.textSize = small
        val titleW = paint.measureText(s.title)
        val lineText = if (s.paused) "PAUSED" else s.line
        val lineW = paint.measureText(lineText)
        val bw = maxOf(digitsW, titleW, lineW) + 2 * pad
        val bh = digitsSize + 2 * small + 3 * pad
        val box1 = RectF(w - pad - bw, h - pad - bh, w - pad, h - pad)
        c.drawRoundRect(box1, 3f * u, 3f * u, box)
        paint.textAlign = Paint.Align.RIGHT
        val right = box1.right - pad
        var y = box1.top + pad + small
        paint.color = accent; paint.typeface = semibold; paint.textSize = small
        c.drawText(s.title, right, y, paint)
        y += digitsSize * 0.95f
        paint.color = Color.WHITE; paint.typeface = regular; paint.textSize = digitsSize
        c.drawText(s.digits, right, y, paint)
        y += small + pad * 0.6f
        paint.typeface = semibold; paint.textSize = small
        paint.color = if (s.paused) accent else Color.WHITE
        if (lineText.isNotEmpty()) c.drawText(lineText, right, y, paint)

        // Top left: who, where, when.
        paint.textAlign = Paint.Align.LEFT
        val t1 = if (labelTop.isNotEmpty()) labelTop else null
        paint.textSize = 3.2f * u
        val tw = maxOf(t1?.let { paint.apply { typeface = semibold }.measureText(it) } ?: 0f, paint.apply { typeface = regular }.measureText(stamp))
        val th = (if (t1 != null) 2 else 1) * 4.2f * u + pad
        c.drawRoundRect(RectF(pad, pad, pad + tw + 2 * pad, pad + th), 2f * u, 2f * u, box)
        var ty = pad + pad * 0.5f + 3.2f * u
        if (t1 != null) {
            paint.typeface = semibold; paint.color = Color.WHITE
            c.drawText(t1, 2 * pad, ty, paint); ty += 4.2f * u
        }
        paint.typeface = regular; paint.color = Color.argb(200, 255, 255, 255)
        c.drawText(stamp, 2 * pad, ty, paint)

        // Bottom left: a small mark.
        paint.typeface = bold; paint.textSize = 4f * u; paint.color = Color.argb(210, 255, 255, 255)
        c.drawText("chalk", pad, h - pad, paint)
        val cw = paint.measureText("chalk")
        paint.color = accent
        c.drawText(".", pad + cw, h - pad, paint)
    }
}
