package io.github.srejitk.elio.session

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** A session when the store or Health Connect refuses: never a crash, never a stuck screen, always a plain word. */
class SessionWorstCaseTest {
    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private class FlakyStore : Store {
        var fail = false
        val sessions = mutableMapOf<String, ActivitySession>()
        override fun profile() = Profile(35, true, 70.0)
        override fun saveProfile(p: Profile) {}
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = sessions.values.toList()
        override fun upsertSession(s: ActivitySession) { if (fail) throw java.io.IOException("disk full"); sessions[s.id] = s }
        override fun deleteSession(id: String) { if (fail) throw java.io.IOException("disk full"); sessions.remove(id) }
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    private class Health : HealthSource {
        var failWrite = false
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant) = emptyList<SleepRecord>()
        override suspend fun heartRate(from: Instant, to: Instant) = emptyList<HrSample>()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant) = emptyList<ActivitySession>()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> = emptyMap()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) { if (failWrite) throw SecurityException("denied") }
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private val clock = MutableClock(Instant.parse("2026-10-22T10:00:00Z"))
    private val store = FlakyStore()
    private val health = Health()
    private val uncaught = mutableListOf<Throwable>()
    private val scope = CoroutineScope(Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> uncaught += e })
    private val tasks = mutableListOf<() -> Unit>()
    private val problems = mutableListOf<String>()
    private val c = SessionController(store, health, clock, scope) { _, block -> tasks += block; { } }.also { it.onProblem = { m -> problems += m } }
    private val p = HrParams(55.0, 190.0, true)

    @Test fun startThatTheStoreRefusesChangesNothingAndThrowsForTheCaller() {
        store.fail = true
        try { c.start(Activity.RUN, p); fail("expected the store failure") } catch (e: java.io.IOException) { }
        assertNull(c.live.value)
        store.fail = false
        c.start(Activity.RUN, p)
        assertNotNull(c.live.value)
    }

    @Test fun storeFailingAtTheEndOfTheUndoWindowClosesTheSessionAndReportsInsteadOfCrashing() {
        c.start(Activity.RUN, p)
        c.end()
        store.fail = true
        tasks.single().invoke()
        assertNull("the session is over, not stuck open", c.live.value)
        assertEquals(listOf(SessionController.NOT_SAVED), problems)
        assertTrue(uncaught.isEmpty())
    }

    @Test fun healthConnectWriteFailureIsReportedNotSwallowed() {
        health.failWrite = true
        c.start(Activity.RUN, p)
        c.end()
        tasks.single().invoke()
        assertEquals(listOf(SessionController.NOT_IN_HEALTH_CONNECT), problems)
        assertTrue(uncaught.isEmpty())
    }

    @Test fun aSessionThatSavesEverywhereReportsNothing() {
        c.start(Activity.RUN, p)
        c.end()
        tasks.single().invoke()
        assertTrue(problems.isEmpty())
    }

    @Test fun discardStopsTheSessionEvenWhenTheStoreCannotForgetIt() {
        c.start(Activity.RUN, p)
        store.fail = true
        try { c.discard(); fail("expected the store failure") } catch (e: java.io.IOException) { }
        assertNull(c.live.value)
    }

    @Test fun deletingTheOpenSessionStopsItEvenWhenTheStoreRefuses() {
        val s = c.start(Activity.RUN, p)
        store.fail = true
        try { c.delete(s.id); fail("expected the store failure") } catch (e: java.io.IOException) { }
        assertNull(c.live.value)
    }

    @Test fun reportWithNoListenerIsSafe() {
        val bare = SessionController(store, health, clock, scope) { _, _ -> { } }
        bare.report("anything")
    }
}
