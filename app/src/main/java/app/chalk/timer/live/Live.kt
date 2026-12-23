package app.chalk.timer.live

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.chalk.timer.MainActivity
import app.chalk.timer.R

/** What the running-timer notification shows. */
data class LiveStatus(
    val title: String,
    val caption: String,
    val info: String,
    /** Static clock text, shown while paused. */
    val digits: String,
    /** Chronometer base on the elapsedRealtime clock: the moment it reads zero. */
    val base: Long,
    val countDown: Boolean,
    val running: Boolean,
    /** 0..1000, or -1 for no bar. */
    val progress: Int,
    val rounds: Int?,
    val roundWord: String,
    /** Label of the notification's +1 button, or null for none. */
    val roundAction: String?,
    val filming: Boolean,
    /** Accent for the caption, or null to keep the system text colour. */
    val color: Int?,
)

/**
 * Keeps a workout going with the screen locked or another app in front: a foreground service holds
 * the app awake (and a partial wake lock keeps the CPU on, so beeps stay on time), and shows the
 * clock as a notification on the lock screen. Nothing leaves the phone.
 */
object Live {
    private const val CHANNEL = "workout"
    private const val ID = 7
    const val ACTION_ROUND = "app.chalk.timer.ROUND"

    @Volatile var status: LiveStatus? = null
        private set
    /** Called when +1 round is tapped in the notification. */
    var onRound: (() -> Unit)? = null
    private var running = false

    fun show(context: Context, s: LiveStatus) {
        val ctx = context.applicationContext
        status = s
        if (!running) {
            running = true
            ensureChannel(ctx)
            ContextCompat.startForegroundService(ctx, Intent(ctx, WorkoutService::class.java))
        } else if (canPost(ctx)) {
            runCatching { NotificationManagerCompat.from(ctx).notify(ID, build(ctx, s)) }
        }
    }

    fun stop(context: Context) {
        val ctx = context.applicationContext
        status = null
        onRound = null
        if (running) {
            running = false
            ctx.stopService(Intent(ctx, WorkoutService::class.java))
        }
    }

    private fun canPost(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        // Default importance so it shows on the lock screen; no sound or buzz of its own (the timer beeps).
        val ch = NotificationChannel(CHANNEL, "Workout timer", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "The running clock, shown while a workout is on"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    internal fun build(ctx: Context, s: LiveStatus): Notification {
        val open = PendingIntent.getActivity(
            ctx, 0,
            // Back to the running timer: MainActivity is singleTask, so this never opens a second copy.
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val small = RemoteViews(ctx.packageName, R.layout.notif_small)
        val big = RemoteViews(ctx.packageName, R.layout.notif_big)
        for (rv in listOf(small, big)) {
            rv.setTextViewText(R.id.caption, s.caption)
            s.color?.let { rv.setTextColor(R.id.caption, it) }
            if (s.running) {
                rv.setViewVisibility(R.id.clock, View.VISIBLE)
                rv.setViewVisibility(R.id.still, View.GONE)
                rv.setChronometer(R.id.clock, s.base, null, true)
                rv.setChronometerCountDown(R.id.clock, s.countDown)
            } else {
                rv.setViewVisibility(R.id.clock, View.GONE)
                rv.setViewVisibility(R.id.still, View.VISIBLE)
                rv.setTextViewText(R.id.still, s.digits)
            }
            rv.setTextViewText(R.id.info, s.info)
            rv.setViewVisibility(R.id.info, if (s.info.isBlank()) View.GONE else View.VISIBLE)
            rv.setViewVisibility(R.id.roundsBox, if (s.rounds == null) View.GONE else View.VISIBLE)
            rv.setTextViewText(R.id.rounds, (s.rounds ?: 0).toString())
        }
        big.setTextViewText(R.id.roundWord, s.roundWord)
        big.setViewVisibility(R.id.bar, if (s.progress < 0) View.GONE else View.VISIBLE)
        big.setProgressBar(R.id.bar, 1000, s.progress.coerceAtLeast(0), false)

        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_chalk)
            .setSubText(s.title)
            .setContentTitle(s.caption)
            .setContentText(s.info)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(small)
            .setCustomBigContentView(big)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
        // No Pause here on purpose: pausing stays behind the slider, so a pocket tap can't stop the clock.
        // While filming there are no buttons at all.
        if (!s.filming) {
            s.roundAction?.let {
                val round = PendingIntent.getService(
                    ctx, 1, Intent(ctx, WorkoutService::class.java).setAction(ACTION_ROUND),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                b.addAction(0, it, round)
            }
            b.addAction(0, "Open", open)
        }
        return b.build()
    }

    internal const val NOTIFICATION_ID = ID
}

class WorkoutService : Service() {
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "chalk:workout")
            .apply { setReferenceCounted(false); acquire(12 * 60 * 60 * 1000L) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Live.ACTION_ROUND) {
            Live.onRound?.invoke()
            return START_NOT_STICKY
        }
        val s = Live.status
        val n = if (s != null) Live.build(this, s) else
            NotificationCompat.Builder(this, "workout").setSmallIcon(R.drawable.ic_stat_chalk).setContentTitle("chalk.").build()
        ServiceCompat.startForeground(
            this, Live.NOTIFICATION_ID, n,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        if (s == null) stopSelf()
        return START_NOT_STICKY
    }

    /** Swiping chalk. away from recent apps ends the workout, so don't leave a stale clock behind. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
    }

    override fun onDestroy() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        wake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }
}
