package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class MainViewModelStoreTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 10, 22)
    private val clock = Clock.fixed(date.atTime(10, 40).atZone(zone).toInstant(), zone)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private class Health : HealthSource {
        val hrReads = mutableListOf<Pair<Instant, Instant>>()
        val exerciseReads = mutableListOf<Pair<Instant, Instant>>()
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant) = emptyList<SleepRecord>()
        override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> { hrReads += from to to; return emptyList() }
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> { exerciseReads += from to to; return emptyList() }
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId) = emptyMap<LocalDate, Int>()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class MemStore(var failToken: Boolean = false) : Store {
        var profile: Profile? = Profile(40, true, 75.0)
        val pts = mutableMapOf<LocalDate, Int>()
        val past = mutableMapOf<LocalDate, PastDay>()
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p }
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = emptyList<ActivitySession>()
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts() = pts.toMap()
        override fun saveDailyPts(date: LocalDate, pts: Int) { this.pts[date] = pts }
        override fun pastDays(from: LocalDate, to: LocalDate) = past.filterKeys { !it.isBefore(from) && !it.isAfter(to) }
        override fun savePastDays(days: Collection<PastDay>) { days.forEach { past[it.date] = it } }
        override fun syncToken(): String? = if (failToken) throw IllegalStateException("sync boom") else null
    }

    private fun populated(store: MemStore) {
        for (i in 1..28) {
            val d = date.minusDays(i.toLong())
            store.pts[d] = 10
            store.past[d] = PastDay(d, emptyList(), null, 1000 + i)
        }
    }

    private fun vm(store: Store, health: Health, sync: Boolean = false): MainViewModel {
        val c = AppContainer(store, health, clock, scope)
        return MainViewModel(c, {}, scope, if (sync) HealthSync(health, store, c.repository) else null)
    }

    @Test fun test_cold_start_reads_store() {
        val store = MemStore().also { populated(it) }
        val health = Health()
        val v = vm(store, health)
        v.refresh()
        assertNotNull(v.model.value)
        val yesterday = date.minusDays(1).atStartOfDay(zone).toInstant()
        assertTrue(health.hrReads.none { it.first.isBefore(yesterday) })
        assertTrue(health.exerciseReads.none { it.first.isBefore(yesterday) })
        assertEquals(1003, v.past.value[date.minusDays(3)]?.steps)
    }

    @Test fun test_loadWeek_uses_store() {
        val store = MemStore().also { populated(it) }
        val health = Health()
        val v = vm(store, health)
        v.refresh()
        val before = health.hrReads.size + health.exerciseReads.size
        val week = date.minusDays(45)
        for (i in 0L..6L) {
            val d = week.with(DayOfWeek.MONDAY).plusDays(i)
            store.past[d] = PastDay(d, emptyList(), null, 7)
        }
        v.loadWeek(week)
        assertEquals(before, health.hrReads.size + health.exerciseReads.size)
        assertEquals(7, v.past.value[week.with(DayOfWeek.MONDAY)]?.steps)
    }

    @Test fun test_refresh_failure_keeps_state() {
        val store = MemStore()
        val health = Health()
        val v = vm(store, health, sync = true)
        v.refresh()
        val m = v.model.value
        assertNotNull(m)
        store.failToken = true
        v.refresh()
        assertSame(m, v.model.value)
        assertEquals("sync boom", v.error.value)
    }
}
