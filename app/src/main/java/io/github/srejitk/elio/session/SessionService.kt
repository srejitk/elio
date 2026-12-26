package io.github.srejitk.elio.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.srejitk.elio.MainActivity
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ble.StrapEvent
import io.github.srejitk.elio.ble.StrapHr
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.notify.NudgeScheduler
import io.github.srejitk.elio.ui.state.LiveMode
import io.github.srejitk.elio.ui.state.LiveSessionState
import io.github.srejitk.elio.ui.theme.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobs = emptyList<Job>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = controllerProvider?.invoke()
        if (controller == null) { stopSelf(); return START_NOT_STICKY }
        // the notification's own button: pause or resume, and nothing else restarts
        when (intent?.action) {
            ACTION_PAUSE -> { controller.pause(); return START_NOT_STICKY }
            ACTION_RESUME -> { controller.resume(); return START_NOT_STICKY }
        }
        ensureChannel()
        val first = notification(controller, liveStateProvider?.invoke())
        if (canForeground(this)) {
            try {
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    startForeground(NOTIF_ID, first, foregroundType(android.os.Build.VERSION.SDK_INT))
                } else startForeground(NOTIF_ID, first)
            } catch (e: RuntimeException) {
                // Android refused a foreground service (restricted background start): the session still runs in the app.
                controller.report(SessionController.BACKGROUND_BLOCKED)
            }
        }
        jobs.forEach { it.cancel() }
        val nm = getSystemService(NotificationManager::class.java)
        jobs = listOf(
            scope.launch {
                // A revoked permission or a Bluetooth stack error must not crash the app mid-session.
                try {
                    StrapHr(applicationContext).events(controller.strapRetries).collect { e ->
                        when (e) {
                            is StrapEvent.Bpm -> controller.onBpm(e.bpm)
                            is StrapEvent.Connected -> controller.onStrap(true)
                            StrapEvent.Lost, StrapEvent.Searching -> controller.onStrap(false)
                            is StrapEvent.Unavailable -> { controller.onStrap(false); controller.report(e.reason) }
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    controller.onStrap(false)
                    controller.report(STRAP_FAILED)
                }
            },
            scope.launch {
                var last: LiveSessionState? = null
                var lastId: String? = null
                var alerted: String? = null
                while (isActive) {
                    controller.tick()
                    val l = controller.live.value
                    if (l == null) {
                        // saved, not discarded: leave a quiet pointer to its summary
                        controller.lastSaved?.takeIf { it.id == lastId }?.let { postSummary(it, last) }
                        stopSelf(); break
                    }
                    lastId = l.session.id
                    // inside the undo window after ending, the last state stands rather than a plain line
                    val state = if (l.session.end == null) liveStateProvider?.invoke() else last
                    if (state != null) last = state
                    // crossing the ease-off line is the one update that buzzes, once a session
                    val crossing = state != null && state.mode == LiveMode.LIVE && state.spentPts >= state.easeOffPts && alerted != l.session.id
                    if (crossing) alerted = l.session.id
                    nm.notify(NOTIF_ID, notification(controller, state, alert = crossing))
                    delay(1000)
                }
            },
        )
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Live session", NotificationManager.IMPORTANCE_LOW))
        }
        if (nm.getNotificationChannel(ALERT_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(ALERT_CHANNEL, "Ease off", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "One buzz when a session reaches its ease-off line"
                    enableVibration(true)
                    setSound(null, null)
                },
            )
        }
    }

    private fun dark(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun notification(controller: SessionController, state: LiveSessionState?, alert: Boolean = false): Notification {
        if (state != null) {
            return sessionNotification(this, SessionNotice.live(state, System.currentTimeMillis(), dark()), if (alert) ALERT_CHANNEL else CHANNEL)
        }
        // without the app's model (it was closed) the plan is unknown: a plain line, as before
        val l = controller.live.value
        val text = when {
            l == null -> "Session"
            l.paused -> pausedNotificationText(l.elapsedSec)
            else -> notificationText(name(l.session.activity), (l.elapsedSec / 60).toInt(), l.spentPts, false)
        }
        return plainSessionNotification(this, text)
    }

    private fun postSummary(done: ActivitySession, last: LiveSessionState?) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val zone = java.time.ZoneId.systemDefault()
        val end = done.end ?: return
        val n = SessionNotice.ended(done.activity, done.pts, last?.planPts, Format.time(done.start, zone), Format.time(end, zone), dark())
        getSystemService(NotificationManager::class.java).notify(done.id, SUMMARY_ID, sessionNotification(this, n, CHANNEL, sessionId = done.id))
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** Set by the app container (T32); the service has no DI. */
        var controllerProvider: (() -> SessionController)? = null
        internal const val CHANNEL = "elio_session"
        internal const val ALERT_CHANNEL = "elio_session_ease_off"
        private const val NOTIF_ID = 4201

        /** The finished session's summary notification, tagged with its session id. */
        internal const val SUMMARY_ID = 4202
        internal const val ACTION_PAUSE = "io.github.srejitk.elio.session.PAUSE"
        internal const val ACTION_RESUME = "io.github.srejitk.elio.session.RESUME"

        /**
         * The live session as the session screen sees it, from the app's view model while it exists. Without it the
         * notification falls back to one plain line.
         */
        @Volatile var liveStateProvider: (() -> LiveSessionState?)? = null

        /** Clears the summary of session [id] once its summary has been opened. */
        fun clearSummary(context: Context, id: String) {
            context.getSystemService(NotificationManager::class.java).cancel(id, SUMMARY_ID)
        }
        internal const val STRAP_FAILED = "Couldn't reach the strap. Check Bluetooth and its permission."

        fun name(a: Activity): String = when (a) {
            Activity.TABLE_TENNIS -> "Table tennis"
            else -> a.name.lowercase().replaceFirstChar { it.uppercase() }
        }

        fun start(context: Context, activity: Activity) {
            val i = Intent(context, SessionService::class.java).putExtra("activity", activity.name)
            if (canForeground(context)) context.startForegroundService(i) else context.startService(i)
        }

        /** connectedDevice needs BLUETOOTH_CONNECT granted on API 34+; without it startForeground throws. */
        fun canForeground(context: Context): Boolean = foregroundAllowed(
            android.os.Build.VERSION.SDK_INT,
            context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
}

/** The ongoing notification's line while running: "Run · 1h 15 · 1,240 pts", with "Paused" after the name if asked. */
internal fun notificationText(activityName: String, elapsedMin: Int, spentPts: Int, paused: Boolean): String =
    listOfNotNull(activityName, "Paused".takeIf { paused }, Format.duration(elapsedMin), "${Format.count(spentPts)} pts").joinToString(" · ")

/** The paused notification's line: "Paused · 2 min active"; the clock keeps counting active time only. */
internal fun pausedNotificationText(elapsedSec: Long): String =
    "Paused · ${Format.duration((elapsedSec.coerceAtLeast(0) / 60).toInt())} active"

/** Opens the app on [route]: the live session, or a finished one's summary. */
private fun openRoute(context: Context, route: String): PendingIntent = PendingIntent.getActivity(
    context, route.hashCode(),
    Intent(context, MainActivity::class.java)
        .putExtra(NudgeScheduler.EXTRA_ROUTE, route)
        // with the task already running, a plain launch only fronts it and drops the route; deliver to onNewIntent
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

/** The ongoing session notification without the app's model: one line. Tapping it opens the session. */
internal fun plainSessionNotification(context: Context, text: String): Notification =
    NotificationCompat.Builder(context, SessionService.CHANNEL)
        .setSmallIcon(R.drawable.ic_notif_session)
        .setContentTitle("Elio")
        .setContentText(text)
        .setContentIntent(openRoute(context, "session"))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setRequestPromotedOngoing(true)
        .build()

/**
 * [n] as a notification: a Live Update while it runs (promoted, with a progress bar and a chronometer chip), a plain
 * dismissible one once it is over. On a channel that alerts, this one update buzzes.
 */
internal fun sessionNotification(context: Context, n: SessionNotice, channel: String, sessionId: String? = null): Notification {
    val style = NotificationCompat.ProgressStyle()
        .setStyledByProgress(true)
        .setProgressSegments(n.segments.map { NotificationCompat.ProgressStyle.Segment(it.pts).setColor(it.color) })
        .setProgressPoints(listOfNotNull(n.point?.let { NotificationCompat.ProgressStyle.Point(it.pts).setColor(it.color) }))
        .setProgress(n.progress)
    if (n.ongoing) style.setProgressTrackerIcon(trackerDot(n.accent))
    val b = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notif_session)
        .setColor(n.accent)
        .setSubText(n.subText)
        .setContentTitle(n.title)
        .setContentText(n.text)
        .setStyle(style)
        .setCategory(if (n.ongoing) NotificationCompat.CATEGORY_WORKOUT else NotificationCompat.CATEGORY_STATUS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOngoing(n.ongoing)
        .setAutoCancel(!n.ongoing)
        .setOnlyAlertOnce(channel != SessionService.ALERT_CHANNEL)
        .setContentIntent(openRoute(context, if (n.ongoing || sessionId == null) "session" else "after/$sessionId"))
    if (n.ongoing) b.setRequestPromotedOngoing(true)
    val from = n.chronometerFromMs
    if (from != null) b.setWhen(from).setShowWhen(true).setUsesChronometer(true) else b.setShowWhen(false)
    n.chipText?.let { b.setShortCriticalText(it) }
    when (n.action) {
        SessionNotice.Action.PAUSE -> b.addAction(0, "Pause", serviceAction(context, SessionService.ACTION_PAUSE))
        SessionNotice.Action.RESUME -> b.addAction(0, "Resume", serviceAction(context, SessionService.ACTION_RESUME))
        // the summary's own button, the same place a tap goes
        SessionNotice.Action.SUMMARY -> sessionId?.let { b.addAction(0, "See the summary", openRoute(context, "after/$it")) }
    }
    return b.build()
}

private fun serviceAction(context: Context, action: String): PendingIntent = PendingIntent.getService(
    context, action.hashCode(), Intent(context, SessionService::class.java).setAction(action),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

private val trackerDots = java.util.concurrent.ConcurrentHashMap<Int, IconCompat>()

/** The bar's tracker: a dot in [color], drawn once per colour. */
private fun trackerDot(color: Int): IconCompat = trackerDots.getOrPut(color) {
    val px = 48
    val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    android.graphics.Canvas(bmp).drawCircle(px / 2f, px / 2f, px / 2f, paint)
    IconCompat.createWithBitmap(bmp)
}

// CONNECTED_DEVICE only: HEALTH needs a runtime permission Elio does not request (SecurityException on 14+).
internal fun foregroundType(sdkInt: Int): Int =
    if (sdkInt >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0

internal fun foregroundAllowed(sdkInt: Int, btConnectGranted: Boolean): Boolean = sdkInt < 31 || btConnectGranted
