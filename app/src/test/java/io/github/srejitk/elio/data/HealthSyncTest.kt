package io.github.srejitk.elio.data

import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HealthSyncTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 10, 22)
    private val clock = Clock.fixed(today.atTime(21, 0).atZone(zone).toInstant(), zone)
    private lateinit var db: ElioDatabase
    private lateinit var store: Store

    private class FakeHealth : HealthSource {
        var perm = true
        var token: String? = "fresh"
        var changes: ChangeSet = ChangeSet(emptySet(), null, true)
        var failExercise = false
        val exerciseCalls = mutableListOf<Pair<Instant, Instant>>()
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = perm
        override suspend fun sleep(from: Instant, to: Instant) = emptyList<SleepRecord>()
        override suspend fun heartRate(from: Instant, to: Instant) = hr
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        var sessions = emptyList<ActivitySession>()
        var hr = emptyList<HrSample>()
        override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> {
            exerciseCalls += from to to
            if (failExercise) throw IllegalStateException("boom")
            return sessions
        }
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId) =
            generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.associateWith { 100 }
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
        override suspend fun changeToken() = token
        override suspend fun changedDates(token: String, zone: ZoneId) = changes
    }

    /** In-memory fake by default; the real RoomStore when ELIO_REAL=1. */
    private class MemStore : Store {
        var p: Profile? = Profile(40, true, 75.0)
        var tok: String? = null
        var cache: NightCache? = null
        override fun nightCache() = cache
        override fun saveNightCache(c: NightCache) { cache = c }
        val days = mutableMapOf<LocalDate, PastDay>()
        val pts = mutableMapOf<LocalDate, Int>()
        override fun profile() = p
        override fun saveProfile(p: Profile) { this.p = p }
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = emptyList<ActivitySession>()
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts(): Map<LocalDate, Int> = pts
        override fun saveDailyPts(date: LocalDate, pts: Int) { this.pts[date] = pts }
        override fun pastDays(from: LocalDate, to: LocalDate) = days.filterKeys { !it.isBefore(from) && !it.isAfter(to) }
        override fun savePastDays(days: Collection<PastDay>) { days.forEach { this.days[it.date] = it } }
        override fun syncToken() = tok
        override fun saveSyncToken(token: String?) { tok = token }
    }

    @Before fun setUp() {
        db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext())
        store = if (System.getenv("ELIO_REAL") == "1") RoomStore(db).also { it.saveProfile(Profile(40, true, 75.0)) } else MemStore()
    }

    @After fun tearDown() { db.close() }

    private fun sync(h: FakeHealth) = runBlocking { HealthSync(h, store, DayRepository(h, store, clock)).sync(today, zone) }

    @Test fun test_no_token_does_full_window() {
        val h = FakeHealth()
        assertEquals(SyncOutcome.Full, sync(h))
        val from = today.minusDays(DayRepository.BASELINE_DAYS.toLong())
        assertEquals(DayRepository.BASELINE_DAYS + 1, store.pastDays(from, today).size)
        assertEquals("fresh", store.syncToken())
    }

    @Test fun test_incremental_reads_only_changed() {
        val h = FakeHealth().apply { changes = ChangeSet(setOf(LocalDate.of(2026, 10, 20)), "t2", false) }
        store.saveSyncToken("t1")
        assertEquals(SyncOutcome.Incremental(1), sync(h))
        assertEquals(listOf(LocalDate.of(2026, 10, 20)), store.pastDays(today.minusDays(40), today).keys.toList())
        assertEquals(1, h.exerciseCalls.size)
        assertEquals("t2", store.syncToken())
    }

    @Test fun test_expired_token_falls_back_full() {
        val h = FakeHealth().apply { changes = ChangeSet(emptySet(), null, true) }
        store.saveSyncToken("old")
        assertEquals(SyncOutcome.Full, sync(h))
        assertEquals("fresh", store.syncToken())
    }

    @Test fun test_no_permission_skipped() {
        val h = FakeHealth().apply { perm = false }
        assertEquals(SyncOutcome.Skipped, sync(h))
        assertTrue(h.exerciseCalls.isEmpty())
        assertNull(store.syncToken())
    }

    @Test fun test_read_failure_keeps_old_token() {
        val h = FakeHealth().apply { failExercise = true; changes = ChangeSet(setOf(LocalDate.of(2026, 10, 20)), "t2", false) }
        store.saveSyncToken("t1")
        assertThrows(IllegalStateException::class.java) { sync(h) }
        assertEquals("t1", store.syncToken())
    }

    @Test fun test_sync_scores_with_night_derived_params() {
        val start = Instant.parse("2026-10-20T08:00:00Z")
        val samples = (0 until 30).map { HrSample(start.plusSeconds(60L * it), 140) }
        val h = FakeHealth().apply {
            sessions = listOf(ActivitySession("hc-1", Activity.RUN, start, start.plusSeconds(1800), Source.OTHER, 0))
            hr = samples
            changes = ChangeSet(setOf(LocalDate.of(2026, 10, 20)), "t2", false)
        }
        store.saveSyncToken("t1")
        store.saveNightCache(NightCache(today.minusDays(3), today.minusDays(1),
            listOf(NightSignals(today.minusDays(1), null, 52.0, null, null, null))))
        sync(h)
        val derived = LoadEngine.hrParams(listOf(52.0), null, 40, true)
        val def = LoadEngine.hrParams(emptyList(), null, 40, true)
        val expected = LoadEngine.sessionPts(samples, derived, Activity.RUN, 30)
        assertNotEquals(expected, LoadEngine.sessionPts(samples, def, Activity.RUN, 30))
        val got = store.pastDays(LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 20)).values.single().zepp.single().pts
        assertEquals(expected, got)
    }
}
