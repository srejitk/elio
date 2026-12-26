package io.github.srejitk.elio.notify

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.app.AppContainer
import io.github.srejitk.elio.app.backgroundRun
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.*

/** Days the app is never opened: only the hourly background sync runs, and it has to set the day's nudges itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClosedAppNudgesTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("UTC")
    private val monday = LocalDate.of(2030, 1, 7)
    private fun at(d: LocalDate, h: Int, m: Int = 0): Instant = d.atTime(h, m).atZone(zone).toInstant()

    private class TestClock(var now: Instant, private val z: ZoneId) : Clock() {
        override fun getZone() = z
        override fun withZone(zone: ZoneId) = this
        override fun instant() = now
    }

    /** Three weeks of 23:00 to 07:00 nights, each showing up once it has ended. */
    private inner class Health : HealthSource {
        var denied = false
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> {
            if (denied) throw SecurityException("no background read")
            return (-20L..5L).map { monday.plusDays(it) }
                .map { SleepRecord(at(it.minusDays(1), 23), at(it, 7), 470) }
                .filter { it.end.isAfter(from) && !it.end.isAfter(to) }
        }
        override suspend fun heartRate(from: Instant, to: Instant) = emptyList<HrSample>()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant) = emptyList<ActivitySession>()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId) = emptyMap<LocalDate, Int>()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
        override suspend fun changeToken(): String? = null
    }

    private val db = ElioDatabase.inMemory(app)
    private val store = RoomStore(db).apply {
        saveProfile(Profile(40, true, 75.0, windDownReminder = true, goalBed = LocalTime.of(23, 0), targetWake = LocalTime.of(7, 0)))
    }
    private val clock = TestClock(at(monday, 8), zone)
    private val health = Health()
    private val run = backgroundRun(app, AppContainer(store, health, clock))

    @After fun tearDown() { db.close() }

    @Test fun theStrapReminderIsSetEachNightOfItsWeek() {
        fun strapAlarm(): Long = app.getSharedPreferences("elio_nudges", Context.MODE_PRIVATE).getLong("${NudgeKind.STRAP.id}", 0L)
        syncAt(at(monday, 8))
        assertEquals(0L, strapAlarm())
        store.saveWeekFocus(WeekFocus(FocusTopic.STRAP, monday))
        syncAt(at(monday, 9))
        assertEquals(at(monday, 22, 45).toEpochMilli(), strapAlarm())
        syncAt(at(monday.plusDays(1), 9))
        assertEquals(at(monday.plusDays(1), 22, 45).toEpochMilli(), strapAlarm())
        store.saveWeekFocus(null)
        syncAt(at(monday.plusDays(1), 10))
        assertEquals(0L, strapAlarm())
    }

    private fun syncAt(t: Instant) { clock.now = t; runBlocking { run(t.atZone(zone).toLocalDate(), zone) } }

    private fun alarms() = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms
    private fun kindOf(a: org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm): Int =
        shadowOf(a.operation).savedIntent.getIntExtra(NudgeScheduler.EXTRA_KIND, -1)
    private fun times(k: NudgeKind) = alarms().filter { kindOf(it) == k.id }.map { Instant.ofEpochMilli(it.triggerAtMs) }.sorted()

    @Test fun everyDayGetsItsNudgesFromTheBackgroundSyncAlone() {
        for (day in listOf(monday, monday.plusDays(1), monday.plusDays(2))) {
            syncAt(at(day, 8))
            assertEquals("wind-down on $day", listOf(at(day, 22, 15)), times(NudgeKind.WIND_DOWN))
            assertEquals("still up on $day", listOf(at(day, 23, 30)), times(NudgeKind.STILL_UP))
            assertEquals("water on $day", listOf(at(day, 10, 30), at(day, 13), at(day, 15, 30)), times(NudgeKind.HYDRATE))
            assertEquals("last call on $day", listOf(day), times(NudgeKind.LAST_CALL).map { it.atZone(zone).toLocalDate() })
        }
    }

    private fun posted() = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).allNotifications
        .map { it.extras.getString("android.title") }

    /** The system delivers the alarm of [k] set for [t]. */
    private fun deliver(k: NudgeKind, t: Instant) {
        val a = alarms().single { kindOf(it) == k.id && it.triggerAtMs == t.toEpochMilli() }
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(shadowOf(a.operation).savedIntent)
        am.cancel(a.operation!!)
        NudgeReceiver().onReceive(app, intent)
    }

    @Test fun aNudgeAndroidIsLateWithSurvivesTheNextSync() {
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS")
        syncAt(at(monday, 21, 40))
        // due 22:15 but Android has not delivered it when the 22:40 sync plans the day again
        syncAt(at(monday, 22, 40))
        assertEquals(listOf(at(monday, 22, 15)), times(NudgeKind.WIND_DOWN))
        deliver(NudgeKind.WIND_DOWN, at(monday, 22, 15))
        assertEquals(listOf("Start winding down"), posted())
        // and once delivered it does not come back
        syncAt(at(monday, 23, 10))
        assertTrue(times(NudgeKind.WIND_DOWN).isEmpty())
    }

    @Test fun aLateDailyNudgeDoesNotTakeTomorrowsPlace() {
        syncAt(at(monday, 7, 10))
        syncAt(at(monday, 7, 40)) // daylight is due at 07:20
        assertEquals(listOf(at(monday, 7, 20), at(monday.plusDays(1), 7, 20)), times(NudgeKind.MORNING_LIGHT))
        syncAt(at(monday, 9)) // over 90 minutes late: lost, not waiting
        assertEquals(listOf(at(monday.plusDays(1), 7, 20)), times(NudgeKind.MORNING_LIGHT))
    }

    @Test fun aLateNudgeSwitchedOffIsCancelled() {
        syncAt(at(monday, 21, 40))
        store.saveProfile(store.profile()!!.copy(nudgesOff = setOf(NudgeKind.WIND_DOWN.name)))
        syncAt(at(monday, 22, 40))
        assertTrue(times(NudgeKind.WIND_DOWN).isEmpty())
    }

    @Test fun waterAlreadyLoggedQuietsTheNextReminder() {
        syncAt(at(monday, 8))
        store.addWater(WaterEntry(at(monday, 8, 30), 1000))
        syncAt(at(monday, 9))
        assertFalse(at(monday, 10, 30) in times(NudgeKind.HYDRATE))
    }

    @Test fun aRefusedBackgroundReadLeavesTheNudgesAlone() {
        syncAt(at(monday, 8))
        val before = alarms().map { it.triggerAtMs }.sorted()
        health.denied = true
        clock.now = at(monday, 9)
        assertTrue(runCatching { runBlocking { run(monday, zone) } }.exceptionOrNull() is SecurityException)
        assertEquals(before, alarms().map { it.triggerAtMs }.sorted())
    }

    @Test fun anOlderModelDoesNotUndoANewerPlan() {
        syncAt(at(monday, 8))
        val old = runBlocking { AppContainer(store, health, clock).publisher.publish() }!!
        store.saveProfile(store.profile()!!.copy(nudgesOff = setOf(NudgeKind.WIND_DOWN.name)))
        syncAt(at(monday, 8, 5))
        NudgeScheduler.replan(app, old, at(monday, 8, 6))
        assertTrue(times(NudgeKind.WIND_DOWN).isEmpty())
    }
}
