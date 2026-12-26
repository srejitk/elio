package io.github.srejitk.elio.session

import android.app.Notification
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.R
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.notify.NudgeScheduler
import io.github.srejitk.elio.ui.screens.session.LiveDesign
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionNotificationTest {
    @Test fun pausedUnderHour() {
        assertEquals("Paused · 2 min active", pausedNotificationText(167))
    }

    @Test fun pausedOverHour() {
        assertEquals("Paused · 1h 15 active", pausedNotificationText(4503))
    }

    @Test fun pausedNegativeClamps() {
        assertEquals("Paused · ${io.github.srejitk.elio.ui.theme.Format.duration(0)} active", pausedNotificationText(-5))
    }

    @Test fun runningTextUnchanged() {
        assertEquals("Run · 1h 15 · 1,240 pts", notificationText("Run", 75, 1240, paused = false))
        assertEquals("Walk · 4 min · 30 pts", notificationText("Walk", 4, 30, paused = false))
    }

    @Test fun retryEmits() = runTest {
        val controller = SessionController(
            store = EmptyStore,
            health = EmptyHealth,
            clock = Clock.fixed(Instant.parse("2026-12-17T09:00:00Z"), ZoneId.of("UTC")),
            scope = this,
        )
        val next = async(start = CoroutineStart.UNDISPATCHED) { controller.strapRetries.first() }
        controller.retryStrap()
        next.await()
    }

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun tappingThePlainNotificationOpensTheSession() {
        val n = plainSessionNotification(ctx, "Run · 4 min · 30 pts")
        val intent = shadowOf(n.contentIntent).savedIntent
        assertEquals(io.github.srejitk.elio.MainActivity::class.java.name, intent.component?.className)
        assertEquals("session", intent.getStringExtra(NudgeScheduler.EXTRA_ROUTE))
        // the session's heart, not the system Bluetooth icon
        assertEquals(R.drawable.ic_notif_session, n.smallIcon.resId)
        assertNotEquals(android.R.drawable.stat_sys_data_bluetooth, n.smallIcon.resId)
    }

    @Test fun liveUpdateCarriesTheBarTheChronometerAndPause() {
        val notice = SessionNotice.live(LiveDesign.story, 1_000_000L, dark = false)
        val n = sessionNotification(ctx, notice, SessionService.CHANNEL)
        assertEquals(SessionService.CHANNEL, n.channelId)
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertEquals("Ease off in 11 min", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Table tennis", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(1_000_000L - (14 * 60 + 35) * 1000L, n.`when`)
        // before Android 16 the bar is a plain progress bar of the same length
        assertEquals(280, n.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(82, n.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(listOf("Pause"), n.actions.map { it.title.toString() })
        val pause = shadowOf(n.actions[0].actionIntent).savedIntent
        assertEquals(SessionService.ACTION_PAUSE, pause.action)
        assertEquals("session", shadowOf(n.contentIntent).savedIntent.getStringExtra(NudgeScheduler.EXTRA_ROUTE))
    }

    @Test fun theEaseOffUpdateIsAllowedToAlert() {
        val notice = SessionNotice.live(LiveDesign.pastLine, 0L, dark = false)
        val n = sessionNotification(ctx, notice, SessionService.ALERT_CHANNEL)
        assertEquals(SessionService.ALERT_CHANNEL, n.channelId)
        assertEquals(0, n.flags and Notification.FLAG_ONLY_ALERT_ONCE)
    }

    @Test fun pausedOffersResume() {
        val n = sessionNotification(ctx, SessionNotice.live(LiveDesign.paused, 0L, dark = false), SessionService.CHANNEL)
        assertEquals(listOf("Resume"), n.actions.map { it.title.toString() })
        assertEquals(SessionService.ACTION_RESUME, shadowOf(n.actions[0].actionIntent).savedIntent.action)
        assertFalse(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
    }

    @Test fun theSummaryOpensThatSessionAndSwipesAway() {
        val notice = SessionNotice.ended(Activity.TABLE_TENNIS, 264, 280, "20:00", "20:45", dark = false)
        val n = sessionNotification(ctx, notice, SessionService.CHANNEL, sessionId = "abc")
        assertEquals(0, n.flags and Notification.FLAG_ONGOING_EVENT)
        assertTrue(n.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals("after/abc", shadowOf(n.contentIntent).savedIntent.getStringExtra(NudgeScheduler.EXTRA_ROUTE))
        assertEquals(listOf("See the summary"), n.actions.map { it.title.toString() })
    }

    private object EmptyStore : Store {
        override fun profile(): Profile? = null
        override fun saveProfile(p: Profile) {}
        override fun doses(from: Instant): List<CaffeineDose> = emptyList()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant): List<EnergyCheckIn> = emptyList()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant): List<ActivitySession> = emptyList()
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts(): Map<LocalDate, Int> = emptyMap()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    private object EmptyHealth : HealthSource {
        override suspend fun available(): Boolean = false
        override suspend fun hasAllPermissions(): Boolean = false
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> = emptyList()
        override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> = emptyList()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals> = emptyList()
        override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> = emptyList()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> = emptyMap()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }
}
