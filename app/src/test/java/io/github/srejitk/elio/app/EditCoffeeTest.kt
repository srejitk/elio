package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.state.CoffeeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.*
import org.junit.Test
import java.time.*

/** Editing a logged coffee dose through the view model. */
class EditCoffeeTest {
    private val zone = ZoneId.of("UTC")

    private class MutableClock(var now: Instant, private val z: ZoneId) : Clock() {
        override fun getZone() = z
        override fun withZone(zone: ZoneId) = MutableClock(now, zone)
        override fun instant() = now
    }

    private class FakeHealth : HealthSource {
        var available = true
        val coffees = mutableListOf<CaffeineDose>()
        val deleted = mutableListOf<CaffeineDose>()
        override suspend fun available() = available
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
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) { coffees += d }
        override suspend fun deleteCaffeine(d: CaffeineDose) { deleted += d }
    }

    private class FakeStore : Store {
        var profile: Profile? = Profile(40, true, 75.0)
        val doses = mutableListOf<CaffeineDose>()
        val pts = mutableMapOf<LocalDate, Int>()
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p }
        override fun doses(from: Instant) = doses.filter { !it.at.isBefore(from) }
        override fun addDose(d: CaffeineDose) { doses += d }
        override fun removeDose(d: CaffeineDose) {
            doses.indexOfFirst { it == d }.let { if (it >= 0) doses.removeAt(it) }
        }
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = emptyList<ActivitySession>()
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts() = pts.toMap()
        override fun saveDailyPts(date: LocalDate, pts: Int) { this.pts[date] = pts }
    }

    private val health = FakeHealth()
    private val store = FakeStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private fun vmAt(iso: String): Pair<MainViewModel, MutableClock> {
        val clock = MutableClock(Instant.parse(iso), zone)
        return MainViewModel(AppContainer(store, health, clock, scope), {}, scope) to clock
    }

    @Test fun replacesDose() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        var old: CaffeineDose? = null
        v.logCoffee(95) { old = (it as CoffeeLog.Saved).dose }
        val earlier = old!!.at.minusSeconds(1800)
        assertTrue(v.editCoffee(old!!.at.toEpochMilli(), 65, earlier))
        assertEquals(listOf(CaffeineDose(earlier, 65.0)), store.doses)
        assertEquals(listOf(CaffeineDose(earlier, 65.0)), v.model.value!!.snapshot.doses)
        assertEquals(listOf(old), health.deleted)
        assertEquals(listOf(old, CaffeineDose(earlier, 65.0)), health.coffees)
    }

    @Test fun amountOnlyEditKeepsExactTime() {
        val (v, _) = vmAt("2026-10-23T14:10:30Z")
        v.refresh()
        var old: CaffeineDose? = null
        v.logCoffee(95) { old = (it as CoffeeLog.Saved).dose }
        val original = old!!.at
        assertTrue(original.epochSecond % 60 == 30L)
        assertTrue(v.editCoffee(original.toEpochMilli(), 65, original))
        assertEquals(listOf(CaffeineDose(original, 65.0)), store.doses)
        assertEquals(listOf(old), health.deleted)
        assertEquals(listOf(old, CaffeineDose(original, 65.0)), health.coffees)
    }

    @Test fun unchangedSaveWritesNothing() {
        val (v, _) = vmAt("2026-10-23T14:10:30Z")
        v.refresh()
        var old: CaffeineDose? = null
        v.logCoffee(95) { old = (it as CoffeeLog.Saved).dose }
        val original = old!!.at
        assertTrue(v.editCoffee(original.toEpochMilli(), 95, original))
        assertEquals(listOf(CaffeineDose(original, 95.0)), store.doses)
        assertTrue(health.deleted.isEmpty())
        assertEquals(listOf(old), health.coffees)
    }

    @Test fun missingDoseReturnsFalse() {
        val (v, clock) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        assertFalse(v.editCoffee(Instant.parse("2026-10-23T13:00:00Z").toEpochMilli(), 95, clock.instant()))
        assertTrue(store.doses.isEmpty())
        assertTrue(health.coffees.isEmpty())
    }
}
