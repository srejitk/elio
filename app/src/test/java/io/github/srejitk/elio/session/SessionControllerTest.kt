package io.github.srejitk.elio.session

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class SessionControllerTest {
    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
        fun advance(sec: Long) { now = now.plusSeconds(sec) }
    }

    private class FakeStore : Store {
        val sessions = mutableMapOf<String, ActivitySession>()
        override fun profile() = Profile(35, true, 70.0)
        override fun saveProfile(p: Profile) {}
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = sessions.values.toList()
        override fun upsertSession(s: ActivitySession) { sessions[s.id] = s }
        override fun deleteSession(id: String) { sessions.remove(id) }
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    private class FakeHealth : HealthSource {
        val written = mutableListOf<ActivitySession>()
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
        override suspend fun writeSession(s: ActivitySession) { written += s }
        val deleted = mutableListOf<String>()
        override suspend fun deleteSession(id: String) { deleted += id }
        override suspend fun writeCaffeine(d: CaffeineDose) {}
        val hrWritten = mutableListOf<Pair<String, List<HrSample>>>()
        var hrFailure: Exception? = null
        override suspend fun writeHeartRate(sessionId: String, samples: List<HrSample>) {
            hrFailure?.let { throw it }
            hrWritten += sessionId to samples
        }
    }

    /** Manual scheduler: tasks run when [advance] passes their due time. */
    private class ManualScheduler(val clock: MutableClock) : Scheduler {
        private class Task(val due: Instant, val block: () -> Unit, var cancelled: Boolean = false)
        private val tasks = mutableListOf<Task>()
        override fun schedule(delayMs: Long, block: () -> Unit): () -> Unit {
            val t = Task(clock.now.plusMillis(delayMs), block); tasks += t; return { t.cancelled = true }
        }
        fun advance(sec: Long) {
            clock.advance(sec)
            tasks.filter { !it.cancelled && !it.due.isAfter(clock.now) }.forEach { tasks.remove(it); it.block() }
        }
    }

    private val p = HrParams(55.0, 190.0, true)
    private lateinit var clock: MutableClock
    private lateinit var store: FakeStore
    private lateinit var health: FakeHealth
    private lateinit var sched: ManualScheduler
    private lateinit var c: SessionController

    @Before fun setUp() {
        clock = MutableClock(Instant.parse("2026-10-22T10:00:00Z"))
        store = FakeStore(); health = FakeHealth(); sched = ManualScheduler(clock)
        c = SessionController(store, health, clock, CoroutineScope(Dispatchers.Unconfined), sched)
    }

    private fun feed(seconds: Int, bpm: Int) = repeat(seconds) { sched.advance(1); c.onBpm(bpm) }

    @Test fun startPersistsOpenSession() {
        val s = c.start(Activity.RUN, p)
        assertNull(store.sessions[s.id]!!.end)
        assertEquals(Source.ELIO, s.source)
        assertEquals(0L, c.live.value!!.elapsedSec)
        assertEquals(5, c.live.value!!.zoneSeconds.size)
    }

    @Test fun pausedTimeExcluded() {
        c.start(Activity.RUN, p)
        feed(60, 150)
        c.pause()
        sched.advance(300)
        c.onBpm(170)
        assertEquals(60L, c.live.value!!.elapsedSec)
        assertTrue(c.live.value!!.paused)
        assertEquals(150, c.live.value!!.bpm)
        c.resume()
        sched.advance(30)
        c.tick()
        assertEquals(90L, c.live.value!!.elapsedSec)
    }

    @Test fun ptsFromBpmMinutes() {
        c.start(Activity.RUN, p)
        feed(600, 123) // 10 minutes
        val x = (123 - 55) / 135.0
        val expected = Math.round(10 * x * 0.64 * Math.exp(1.92 * x) * 4).toInt()
        assertEquals(expected, c.live.value!!.spentPts)
        assertEquals(600, c.live.value!!.zoneSeconds.sum())
        assertEquals(600, c.live.value!!.zoneSeconds[LoadEngine.zone(123, p) - 1])
    }

    @Test fun strapHrKeptAtRealTimesForTheSummary() {
        val s = c.start(Activity.WALK, p)
        val t0 = clock.now
        feed(30, 100)
        assertEquals(30, c.recordedHr(s.id).size)
        assertTrue(c.recordedHr(s.id).all { !it.at.isBefore(t0) && !it.at.isAfter(clock.now) })
        c.end()
        sched.advance(6) // past the undo window: saved
        assertEquals(30, c.recordedHr(s.id).size)
        assertTrue(c.recordedHr("other").isEmpty())
    }

    @Test fun runsFollowZonesForTheRibbon() {
        c.start(Activity.TABLE_TENNIS, p)
        feed(60, 110) // zone 1
        feed(30, 140) // zone 3
        feed(30, 110) // back to zone 1: a new run, not the first one grown
        val runs = c.live.value!!.runs
        assertEquals(listOf(1, 3, 1), runs.map { it.zone })
        assertEquals(60.0, runs[0].sec, 1.5)
        assertEquals(30.0, runs[1].sec, 0.5)
        assertEquals(runs[0].startSec + runs[0].sec, runs[1].startSec, 0.01)
        // harder minutes carry more load per second
        assertTrue(runs[1].load / runs[1].sec > runs[0].load / runs[0].sec)
    }

    @Test fun runsResetWithANewSession() {
        c.start(Activity.WALK, p)
        feed(20, 110)
        c.discard()
        c.start(Activity.WALK, p)
        assertTrue(c.live.value!!.runs.isEmpty())
    }

    @Test fun meditationZeroPts() {
        c.start(Activity.MEDITATION, p)
        feed(300, 100)
        assertEquals(0, c.live.value!!.spentPts)
        assertEquals(0, c.end()!!.pts)
    }

    @Test fun endWritesHcAfter5sUndoWindow() {
        val s = c.start(Activity.RUN, p)
        feed(120, 140)
        val ended = c.end()!!
        assertNotNull(ended.end)
        sched.advance(4)
        assertTrue(health.written.isEmpty())
        assertNull(store.sessions[s.id]!!.end)
        sched.advance(2)
        assertEquals(1, health.written.size)
        assertNotNull(store.sessions[s.id]!!.end)
        assertEquals(ended.pts, store.sessions[s.id]!!.pts)
        assertNull(c.live.value)
    }

    @Test fun undoWithinWindowResumes() {
        val s = c.start(Activity.RUN, p)
        feed(60, 140)
        c.end()
        sched.advance(3)
        c.undoEnd()
        sched.advance(10)
        assertTrue(health.written.isEmpty())
        assertNull(store.sessions[s.id]!!.end)
        assertNull(c.live.value!!.session.end)
        assertFalse(c.live.value!!.paused)
        feed(30, 140)
        assertEquals(100L, c.live.value!!.elapsedSec)
    }

    @Test fun aSavedSessionIsRememberedForItsSummaryNotice() {
        val s = c.start(Activity.TABLE_TENNIS, p)
        feed(60, 140)
        c.end()
        assertNull(c.lastSaved) // still inside the undo window
        sched.advance(6)
        assertEquals(s.id, c.lastSaved?.id)
    }

    @Test fun aDiscardedSessionLeavesNoSummaryNotice() {
        c.start(Activity.TABLE_TENNIS, p)
        feed(60, 140)
        c.end()
        c.discard()
        sched.advance(6)
        assertNull(c.lastSaved)
    }

    @Test fun restoreAfterProcessDeath() {
        val s = c.start(Activity.TABLE_TENNIS, p)
        feed(60, 140)
        val c2 = SessionController(store, health, clock, CoroutineScope(Dispatchers.Unconfined), sched)
        assertNull(c2.live.value)
        sched.advance(60)
        c2.restore()
        val l = c2.live.value!!
        assertEquals(s.id, l.session.id)
        assertEquals(120L, l.elapsedSec)
        assertFalse(l.strapConnected)
    }

    @Test fun startInsideUndoWindowFinalizesPreviousOnce() {
        val s1 = c.start(Activity.RUN, p)
        feed(120, 140)
        c.end()
        val s2 = c.start(Activity.WALK, p)
        assertNotNull(store.sessions[s1.id]!!.end)
        assertEquals(1, health.written.size)
        sched.advance(10)
        assertEquals(1, health.written.size)
        assertEquals(s2.id, c.live.value!!.session.id)
    }

    @Test fun discardDropsOpenSessionWithoutWriting() {
        val s = c.start(Activity.RUN, p)
        feed(60, 140)
        assertTrue(c.discard())
        assertNull(c.live.value)
        assertNull(store.sessions[s.id])
        sched.advance(10)
        assertTrue(health.written.isEmpty())
        assertFalse(c.discard())
    }

    @Test fun discardInsideUndoWindowNeverWrites() {
        val s = c.start(Activity.WALK, p)
        feed(30, 110)
        c.end()
        c.discard()
        sched.advance(10)
        assertTrue(health.written.isEmpty())
        assertNull(store.sessions[s.id])
        assertNull(c.live.value)
    }

    @Test fun deleteFinishedRemovesFromStoreAndHc() {
        val s = c.start(Activity.RUN, p)
        feed(60, 140)
        c.end()
        sched.advance(6)
        assertNotNull(store.sessions[s.id])
        c.delete(s.id)
        assertNull(store.sessions[s.id])
        assertEquals(listOf(s.id), health.deleted)
    }

    @Test fun deleteOpenSessionDiscardsIt() {
        val s = c.start(Activity.RUN, p)
        c.delete(s.id)
        assertNull(c.live.value)
        assertNull(store.sessions[s.id])
        sched.advance(10)
        assertTrue(health.written.isEmpty())
    }

    @Test fun strapFlag() {
        c.start(Activity.WALK, p)
        c.onStrap(true)
        assertTrue(c.live.value!!.strapConnected)
        c.onStrap(false)
        assertFalse(c.live.value!!.strapConnected)
    }

    @Test fun strapSeenOnlyOnceAStrapConnectsOrSendsHr() {
        c.start(Activity.WALK, p)
        assertFalse(c.live.value!!.strapSeen)
        c.onStrap(false) // searching: nothing was ever there
        assertFalse(c.live.value!!.strapSeen)
        c.onStrap(true)
        assertTrue(c.live.value!!.strapSeen)
        c.onStrap(false) // dropped: seen, no longer connected
        assertTrue(c.live.value!!.strapSeen)
        assertFalse(c.live.value!!.strapConnected)
    }

    @Test fun strapSeenWhenHrArrivesAndResetsForTheNextSession() {
        c.start(Activity.WALK, p)
        c.onBpm(100)
        assertTrue(c.live.value!!.strapSeen)
        c.discard()
        c.start(Activity.WALK, p)
        assertFalse(c.live.value!!.strapSeen)
    }

    @Test fun restoredSessionHasNoStrapSeen() {
        c.start(Activity.WALK, p)
        c.onStrap(true)
        val c2 = SessionController(store, health, clock, CoroutineScope(Dispatchers.Unconfined), sched)
        c2.restore()
        assertFalse(c2.live.value!!.strapSeen)
    }

    @Test fun noHrFallsBackToDefaultRate() {
        c.start(Activity.WALK, p)
        sched.advance(600)
        c.tick()
        assertEquals(10, c.live.value!!.spentPts)
    }

    @Test fun failedHcWriteDoesNotCrash() {
        val errors = mutableListOf<Throwable>()
        val scope = CoroutineScope(Dispatchers.Unconfined + kotlinx.coroutines.CoroutineExceptionHandler { _, e -> errors += e })
        val failing = object : HealthSource by health {
            override suspend fun writeSession(s: ActivitySession) { throw SecurityException("denied") }
        }
        val cc = SessionController(store, failing, clock, scope, sched)
        val s = cc.start(Activity.RUN, p)
        cc.end()
        sched.advance(6)
        assertTrue(errors.isEmpty())
        assertNull(cc.live.value)
        assertNotNull(store.sessions[s.id]!!.end)
    }

    @Test fun strapSamplesMarkSessionStrapHrTrue() {
        val s = c.start(Activity.WALK, p)
        feed(60, 110)
        val done = c.end()!!
        assertEquals(true, done.strapHr)
        sched.advance(6)
        assertEquals(true, store.sessions[s.id]!!.strapHr)
    }

    @Test fun noSamplesMarkSessionStrapHrFalse() {
        val s = c.start(Activity.WALK, p)
        sched.advance(600)
        assertEquals(false, c.end()!!.strapHr)
        sched.advance(6)
        assertEquals(false, store.sessions[s.id]!!.strapHr)
    }

    @Test fun restoredSessionWithoutSamplesEndsStrapHrFalse() {
        val s = c.start(Activity.WALK, p)
        feed(60, 110)
        val c2 = SessionController(store, health, clock, CoroutineScope(Dispatchers.Unconfined), sched)
        sched.advance(60)
        c2.restore()
        sched.advance(30)
        assertEquals(false, c2.end()!!.strapHr)
        sched.advance(6)
        assertEquals(false, store.sessions[s.id]!!.strapHr)
        assertTrue(health.hrWritten.isEmpty())
    }

    @Test fun finalizeEndWritesStrapHrToHealthConnect() {
        val s = c.start(Activity.WALK, p)
        val t0 = clock.now
        feed(30, 100)
        c.end()
        sched.advance(6)
        val (id, samples) = health.hrWritten.single()
        assertEquals(s.id, id)
        assertEquals(30, samples.size)
        assertTrue(samples.all { it.bpm == 100 && !it.at.isBefore(t0) && !it.at.isAfter(clock.now) })
    }

    @Test fun finalizeEndSkipsHrWriteWithoutStrap() {
        c.start(Activity.WALK, p)
        sched.advance(120)
        c.end()
        sched.advance(6)
        assertEquals(1, health.written.size)
        assertTrue(health.hrWritten.isEmpty())
    }

    @Test fun failedHrWriteIsSilentAndKeepsSession() {
        val errors = mutableListOf<Throwable>()
        val problems = mutableListOf<String>()
        val scope = CoroutineScope(Dispatchers.Unconfined + kotlinx.coroutines.CoroutineExceptionHandler { _, e -> errors += e })
        health.hrFailure = SecurityException("no WRITE_HEART_RATE")
        val cc = SessionController(store, health, clock, scope, sched)
        cc.onProblem = { problems += it }
        val s = cc.start(Activity.RUN, p)
        repeat(30) { sched.advance(1); cc.onBpm(140) }
        cc.end()
        sched.advance(6)
        assertTrue(errors.isEmpty())
        assertTrue(problems.isEmpty())
        assertEquals(1, health.written.size)
        assertEquals(true, store.sessions[s.id]!!.strapHr)
        assertEquals(30, cc.recordedHr(s.id).size)
    }
}
