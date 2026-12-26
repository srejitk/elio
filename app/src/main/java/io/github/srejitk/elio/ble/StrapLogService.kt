package io.github.srejitk.elio.ble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import io.github.srejitk.elio.app.AppContainer
import io.github.srejitk.elio.app.ElioApp
import io.github.srejitk.elio.data.db.HrMinuteRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Listens to the strap all day and files its heart rate by the minute, so Elio does not wait for Zepp's
 * twice-a-day delivery to Health Connect. Off until the user turns it on ([StrapLog.setEnabled]).
 */
class StrapLogService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val bucketer = MinuteBucketer()
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!StrapLog.enabled(this)) { stopSelf(); return START_NOT_STICKY }
        if (started) return START_STICKY
        val room = (application as? ElioApp)?.container?.let { AppContainer.roomOf(it) }
        if (room == null || !goForeground("Waiting for your strap")) { stopSelf(); return START_NOT_STICKY }
        started = true
        fun save(rows: List<MinuteHr>) { if (rows.isNotEmpty()) runCatching { room.putHrMinutes(rows.map { HrMinuteRow(it.minuteMs, it.bpm, it.samples) }) } }
        scope.launch {
            // Searching and reconnecting are StrapHr's job; if its flow ends or throws, wait and start it again.
            while (true) {
                try {
                    StrapHr(applicationContext).events().collect { e ->
                        when (e) {
                            is StrapEvent.Bpm -> { save(bucketer.add(e.bpm, System.currentTimeMillis())); notify("Heart rate ${e.bpm}") }
                            is StrapEvent.Connected -> notify("Connected to ${e.name}")
                            StrapEvent.Searching -> notify("Looking for your strap")
                            StrapEvent.Lost -> { save(bucketer.flush(System.currentTimeMillis())); notify("Strap out of range") }
                            is StrapEvent.Unavailable -> notify(e.reason)
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // the loop retries after RETRY_MS; the warning says why it had to
                    io.github.srejitk.elio.data.Diag.failed("Strap log", e)
                }
                delay(RETRY_MS)
            }
        }
        scope.launch { while (true) { delay(60_000L); save(bucketer.flush(System.currentTimeMillis())) } }
        return START_STICKY
    }

    private fun goForeground(text: String): Boolean = try {
        if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, notification(text), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(NOTIF_ID, notification(text))
        true
    } catch (_: RuntimeException) { false }

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Live heart rate", NotificationManager.IMPORTANCE_LOW))
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(applicationInfo.icon).setContentTitle("Elio is listening to your strap")
            .setContentText(text).setOngoing(true).build()
    }

    private fun notify(text: String) = runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(text)) }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private companion object {
        const val CHANNEL = "elio_strap_log"
        const val NOTIF_ID = 4202
        const val RETRY_MS = 30_000L
    }
}

/** The opt-in switch for [StrapLogService], remembered across restarts. */
object StrapLog {
    private fun prefs(c: Context) = c.getSharedPreferences("elio_strap", Context.MODE_PRIVATE)

    fun enabled(c: Context): Boolean = prefs(c).getBoolean("live_log", false)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("live_log", on).apply()
        if (on) start(c) else c.stopService(Intent(c, StrapLogService::class.java))
    }

    /** Starts the listener if the user turned it on; call when the app starts. A refused background start is harmless. */
    fun start(c: Context) {
        if (!enabled(c)) return
        runCatching { c.startForegroundService(Intent(c, StrapLogService::class.java)) }
    }
}
