package io.github.srejitk.elio.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import io.github.srejitk.elio.data.DayModel
import java.time.Duration
import java.time.Instant

object NudgeScheduler {
    const val CHANNEL_ID = "nudges"
    const val QUIET_CHANNEL_ID = "daily"
    const val EXTRA_KIND = "kind"
    const val EXTRA_ROUTE = "route"
    const val EXTRA_TITLE = "title"
    const val EXTRA_TEXT = "text"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    const val EXTRA_CODE = "code"

    /**
     * Android may deliver these alarms up to an hour after their time. A plan made in that hour must not cancel one that
     * is still on its way; past this it is taken as lost (the phone was off).
     */
    private val LATE = Duration.ofMinutes(90)

    /** Most alarms of one kind at once (water reminders); the first uses the kind's own id, later ones a derived one. */
    private const val SLOTS = 5

    /** The snapshot time of the newest model planned from, so an older one finishing late does not undo it. */
    private var plannedFrom: Instant? = null

    private fun code(kind: NudgeKind, slot: Int): Int = if (slot == 0) kind.id else kind.id * 10 + slot

    private fun pending(context: Context, code: Int, extras: Intent.() -> Unit = {}): PendingIntent =
        PendingIntent.getBroadcast(context, code, Intent(context, NudgeReceiver::class.java).apply(extras), FLAGS)

    /** Alarm time by request code, for each alarm set and not yet delivered. AlarmManager itself cannot be asked. */
    private fun waiting(context: Context) = context.getSharedPreferences("elio_nudges", Context.MODE_PRIVATE)

    /** The alarm with request code [code] has gone off. */
    internal fun delivered(context: Context, code: Int) = waiting(context).edit().remove("$code").apply()

    /**
     * Sets the nudges for [m], from the open app or from a background sync. Does nothing when a newer model has already
     * been planned. A nudge whose time has just passed is left alone if it is still in the plan and not delivered yet.
     */
    @Synchronized fun replan(context: Context, m: DayModel, now: Instant) {
        val last = plannedFrom
        // a time later than now means the phone's clock was set back: that model says nothing about which is newer
        if (last != null && !last.isAfter(now) && m.snapshot.now.isBefore(last)) return
        plannedFrom = m.snapshot.now
        val late = NudgePlanner.plan(m, now.minus(LATE)).filter { !it.at.isAfter(now) }.map { it.kind }.toSet()
        sync(context, NudgePlanner.plan(m, now), late, now)
    }

    /** Replaces every planned alarm with [nudges], keeping one of a kind in [late] that is due and not delivered yet. */
    @Synchronized fun sync(context: Context, nudges: List<Nudge>, late: Set<NudgeKind> = emptySet(), now: Instant = Instant.now()) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = waiting(context)
        // a nap reminder is set by the user's tap, not planned from the model, so a re-plan leaves it alone
        val codes = NudgeKind.values().filter { it != NudgeKind.NAP }.associateWith { k -> (0 until SLOTS).map { code(k, it) } }
        val kept = codes.filterKeys { it in late }.values.flatten().filter { c ->
            val at = prefs.getLong("$c", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
            at != null && !at.isAfter(now) && at.isAfter(now.minus(LATE))
        }.toSet()
        val edit = prefs.edit()
        codes.values.flatten().filter { it !in kept }.forEach { am.cancel(pending(context, it)); edit.remove("$it") }
        nudges.groupBy { it.kind }.forEach { (kind, ofKind) ->
            val free = codes[kind].orEmpty().filter { it !in kept }
            ofKind.zip(free).forEach { (n, c) ->
                val pi = pending(context, c) {
                    putExtra(EXTRA_CODE, c)
                    putExtra(EXTRA_KIND, n.kind.id)
                    putExtra(EXTRA_TITLE, n.title)
                    putExtra(EXTRA_TEXT, n.text)
                    n.route?.let { putExtra(EXTRA_ROUTE, it) }
                }
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.at.toEpochMilli(), pi)
                edit.putLong("$c", n.at.toEpochMilli())
            }
        }
        edit.apply()
    }
}

/** True when a notification posted now would show: before Android 13 always, after it only with the permission. */
fun NudgeScheduler.canPost(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/** Sets one alarm for [n] that [NudgeScheduler.sync] does not cancel; it replaces an earlier one of the same kind. */
fun NudgeScheduler.scheduleOne(context: Context, n: Nudge) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pi = PendingIntent.getBroadcast(
        context, n.kind.id,
        Intent(context, NudgeReceiver::class.java).apply {
            putExtra(NudgeScheduler.EXTRA_KIND, n.kind.id)
            putExtra(NudgeScheduler.EXTRA_TITLE, n.title)
            putExtra(NudgeScheduler.EXTRA_TEXT, n.text)
            n.route?.let { putExtra(NudgeScheduler.EXTRA_ROUTE, it) }
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.at.toEpochMilli(), pi)
}

/** Shows a nudge notification now. False when notifications are not allowed. */
fun NudgeScheduler.post(context: Context, kind: NudgeKind, title: String, text: String, route: String? = null): Boolean {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return false
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    // the morning summary is quiet; nudges that ask for action use the default channel
    val quiet = kind == NudgeKind.LAST_NIGHT_IN
    val channel = if (quiet) NudgeScheduler.QUIET_CHANNEL_ID else NudgeScheduler.CHANNEL_ID
    if (Build.VERSION.SDK_INT >= 26) {
        nm.createNotificationChannel(
            if (quiet) NotificationChannel(channel, "Daily summary", NotificationManager.IMPORTANCE_LOW)
            else NotificationChannel(channel, "Nudges", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
    val open = launch?.let {
        route?.let { r ->
            it.putExtra(NudgeScheduler.EXTRA_ROUTE, r)
            // with the task already running, a plain launch only fronts it and drops the route; deliver to onNewIntent
            it.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        // a request code per route, so a routed intent is never merged into the plain launcher one
        PendingIntent.getActivity(context, route?.hashCode() ?: 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    val n = NotificationCompat.Builder(context, channel)
        .setSmallIcon(context.applicationInfo.icon)
        .setContentTitle(title)
        .setContentText(text)
        .setContentIntent(open)
        .setAutoCancel(true)
        .build()
    nm.notify(kind.id, n)
    return true
}

class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NudgeScheduler.delivered(context, intent.getIntExtra(NudgeScheduler.EXTRA_CODE, -1))
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val id = intent.getIntExtra(NudgeScheduler.EXTRA_KIND, -1)
        val kind = NudgeKind.values().firstOrNull { it.id == id } ?: return
        if (kind == NudgeKind.STILL_UP) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive) return
        }
        NudgeScheduler.post(
            context, kind, intent.getStringExtra(NudgeScheduler.EXTRA_TITLE) ?: "",
            intent.getStringExtra(NudgeScheduler.EXTRA_TEXT) ?: "",
            intent.getStringExtra(NudgeScheduler.EXTRA_ROUTE),
        )
    }
}
