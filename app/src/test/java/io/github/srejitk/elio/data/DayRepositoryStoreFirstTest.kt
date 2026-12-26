package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class DayRepositoryStoreFirstTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 10, 22)
    private fun at(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(zone).toInstant()
    private val clock = Clock.fixed(at(today, 21), zone)

    private class Health : HealthSource {
        var calls = 0
        var exercise = listOf<ActivitySession>()
        var hr = listOf<HrSample>()
        var own = listOf<ActivitySession>()
        var ownDoses = listOf<CaffeineDose>()
        override suspend fun ownCaffeine(from: Instant, to: Instant) = ownDoses.filter { !it.at.isBefore(from) && it.at.isBefore(to) }
        override suspend fun ownExercise(from: Instant, to: Instant) = own.filter { !it.start.isBefore(from) && it.start.isBefore(to) }
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> { calls++; return emptyList() }
        override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> { calls++; return hr }
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals> { calls++; return emptyList() }
        override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> {
            calls++; return exercise.filter { !it.start.isBefore(from) && it.start.isBefore(to) }
        }
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> {
            calls++
            return generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.associateWith { 5000 }
        }
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class MemStore : Store {
        var profile: Profile? = Profile(40, true, 75.0)
        val days = mutableMapOf<LocalDate, PastDay>()
        var saves = 0
        var nights: NightCache? = null
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p }
        val doses = mutableListOf<CaffeineDose>()
        override fun doses(from: Instant): List<CaffeineDose> = doses.filter { !it.at.isBefore(from) }
        override fun addDose(d: CaffeineDose) { doses += d }
        override fun checkIns(from: Instant): List<EnergyCheckIn> = emptyList()
        override fun addCheckIn(c: EnergyCheckIn) {}
        val sessions = mutableListOf<ActivitySession>()
        override fun sessions(from: Instant): List<ActivitySession> = sessions.filter { !it.start.isBefore(from) }
        override fun upsertSession(s: ActivitySession) { sessions.removeAll { it.id == s.id }; sessions += s }
        override fun deleteSession(id: String) { sessions.removeAll { it.id == id } }
        override fun dailyPts(): Map<LocalDate, Int> = emptyMap()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
        override fun nightCache() = nights
        override fun saveNightCache(c: NightCache) { nights = c }
        override fun pastDays(from: LocalDate, to: LocalDate) = days.filterKeys { !it.isBefore(from) && !it.isAfter(to) }
        override fun savePastDays(days: Collection<PastDay>) { saves++; days.forEach { this.days[it.date] = it } }
    }

    private val health = Health()
    private val store = MemStore()
    private val repo = DayRepository(health, store, clock)
    private fun run(from: LocalDate, to: LocalDate) = runBlocking { repo.pastDaysStored(from, to, zone) }

    @Test fun test_own_sessions_missing_from_store_are_restored() {
        val med = ActivitySession("m1", Activity.MEDITATION, at(today, 0).plusSeconds(1800), at(today, 1), Source.ELIO)
        val kept = ActivitySession("k1", Activity.WALK, at(today, 8), at(today, 9), Source.ELIO, 40)
        health.own = listOf(med, kept.copy(pts = 0))
        store.sessions += kept
        runBlocking { repo.restoreOwnSessions(at(today, 0).minus(Duration.ofDays(7)), clock.instant()) }
        assertEquals(setOf("m1", "k1"), store.sessions.map { it.id }.toSet())
        assertEquals(40, store.sessions.first { it.id == "k1" }.pts) // a session the store has is left as it is
        // a second pass adds nothing
        runBlocking { repo.restoreOwnSessions(at(today, 0).minus(Duration.ofDays(7)), clock.instant()) }
        assertEquals(2, store.sessions.size)
    }

    @Test fun test_own_caffeine_missing_from_store_is_restored_once() {
        val a = CaffeineDose(at(today, 8), 95.0); val b = CaffeineDose(at(today, 9), 65.0)
        health.ownDoses = listOf(a, b)
        store.doses += a
        val from = at(today, 0).minus(Duration.ofHours(24))
        runBlocking { repo.restoreOwnDoses(from, clock.instant()) }
        assertEquals(listOf(a, b), store.doses.sortedBy { it.at })
        runBlocking { repo.restoreOwnDoses(from, clock.instant()) }
        assertEquals(2, store.doses.size)
    }

    @Test fun test_stored_days_not_reread() {
        val a = today.minusDays(5); val b = today.minusDays(4)
        store.days[a] = PastDay(a, emptyList(), null, 111); store.days[b] = PastDay(b, emptyList(), null, 222)
        val out = run(a, b)
        assertEquals(listOf(111, 222), out.map { it.steps })
        assertEquals(0, health.calls)
    }

    @Test fun test_missing_days_read_and_saved() {
        val d = today.minusDays(5)
        assertEquals(5000, run(d, d).single().steps)
        assertTrue(health.calls > 0)
        assertEquals(1, store.saves)
        assertNotNull(store.days[d])
        health.calls = 0
        assertEquals(5000, run(d, d).single().steps)
        assertEquals(0, health.calls)
    }

    @Test fun test_today_always_live() {
        val y = today.minusDays(1)
        store.days[y] = PastDay(y, emptyList(), null, 1); store.days[today] = PastDay(today, emptyList(), null, 2)
        val out = run(y, today)
        assertEquals(listOf(5000, 5000), out.map { it.steps })
        assertTrue(health.calls > 0)
        assertEquals(0, store.saves)
    }

    @Test fun newlyReadDaysScoredWithNightDerivedParams() {
        val d = today.minusDays(5)
        val start = at(d, 10)
        val end = at(d, 11)
        health.exercise = listOf(ActivitySession("z", Activity.RUN, start, end, Source.ZEPP))
        health.hr = (0 until 60).map { HrSample(start.plusSeconds(it * 60L), 130) }
        store.nights = NightCache(d.minusDays(20), d, (1..14).map {
            NightSignals(d.minusDays(it.toLong()), null, 45.0, null, null, null)
        })
        val got = run(d, d).single().zepp.single().pts
        val p = LoadEngine.hrParams(List(14) { 45.0 }, null, 40, true)
        assertEquals(LoadEngine.sessionPts(health.hr, p, Activity.RUN, 60), got)
        assertNotEquals(LoadEngine.sessionPts(health.hr, LoadEngine.hrParams(emptyList(), null, 40, true), Activity.RUN, 60), got)
    }
}
