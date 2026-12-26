package io.github.srejitk.elio.notify

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NudgeSchedulerTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val t1 = Instant.parse("2030-01-01T10:00:00Z")
    private val t2 = Instant.parse("2030-01-01T12:00:00Z")
    private fun a() = Nudge(NudgeKind.WIND_DOWN, t1, "A", "a")
    private fun b() = Nudge(NudgeKind.PEAK, t2, "B", "b")
    private fun alarms() = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms

    @Test fun syncSchedulesEach() {
        NudgeScheduler.sync(app, listOf(a(), b()))
        assertEquals(setOf(t1.toEpochMilli(), t2.toEpochMilli()), alarms().map { it.triggerAtMs }.toSet())
        assertEquals(2, alarms().size)
    }

    @Test fun syncCancelsDropped() {
        NudgeScheduler.sync(app, listOf(a(), b()))
        NudgeScheduler.sync(app, listOf(a()))
        assertEquals(listOf(t1.toEpochMilli()), alarms().map { it.triggerAtMs })
    }

    @Test fun napReminderSurvivesReplan() {
        NudgeScheduler.scheduleOne(app, Nudge(NudgeKind.NAP, t2, "Nap", "n"))
        NudgeScheduler.sync(app, listOf(a()))
        assertEquals(setOf(t1.toEpochMilli(), t2.toEpochMilli()), alarms().map { it.triggerAtMs }.toSet())
    }

    @Test fun canPostNeedsPermissionOnAndroid13() {
        assertFalse(NudgeScheduler.canPost(app))
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS")
        assertTrue(NudgeScheduler.canPost(app))
    }

    private fun intent(kind: NudgeKind) = Intent(app, NudgeReceiver::class.java)
        .putExtra("kind", kind.id).putExtra("title", "T").putExtra("text", "X")

    private fun posted() = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).allNotifications

    @Test fun receiverPostsOnChannel() {
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS")
        NudgeReceiver().onReceive(app, intent(NudgeKind.PEAK))
        val n = posted().single()
        assertEquals("nudges", n.channelId)
        assertEquals("T", n.extras.getString("android.title"))
        assertEquals("X", n.extras.getString("android.text"))
    }

    @Test fun stillUpNeedsScreenOn() {
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS")
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(pm).setIsInteractive(false)
        NudgeReceiver().onReceive(app, intent(NudgeKind.STILL_UP))
        assertTrue(posted().isEmpty())
        shadowOf(pm).setIsInteractive(true)
        NudgeReceiver().onReceive(app, intent(NudgeKind.STILL_UP))
        assertNotNull(posted().singleOrNull())
    }

    @Test fun lastNightInPostsQuietlyOnItsOwnChannel() {
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS")
        assertTrue(NudgeScheduler.post(app, NudgeKind.LAST_NIGHT_IN, "Last night is in", "Slept 7h 12."))
        val n = posted().single()
        assertEquals("daily", n.channelId)
        assertEquals("Last night is in", n.extras.getString("android.title"))
    }

    @Test fun postIsRefusedWithoutNotificationPermission() {
        shadowOf(app).denyPermissions("android.permission.POST_NOTIFICATIONS")
        assertFalse(NudgeScheduler.post(app, NudgeKind.LAST_NIGHT_IN, "T", "X"))
        assertTrue(posted().isEmpty())
    }
}
