package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.screens.energy.Pick
import io.github.srejitk.elio.ui.screens.energy.resolvePick
import io.github.srejitk.elio.ui.screens.energy.windowStart
import io.github.srejitk.elio.ui.state.COFFEE_NOT_SYNCED
import io.github.srejitk.elio.ui.state.CoffeeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Test
import java.time.*

/** Logging, undoing and checking in through the view model, with fakes that can fail on demand. */
class CoffeeCheckInViewModelTest {
    private val zone = ZoneId.of("UTC")

    private class MutableClock(var now: Instant, private val z: ZoneId) : Clock() {
        override fun getZone() = z
        override fun withZone(zone: ZoneId) = MutableClock(now, zone)
        override fun instant() = now
    }

    private class FakeHealth : HealthSource {
        var available = true
        var failWrite = false
        val coffees = mutableListOf<CaffeineDose>()
        val deleted = mutableListOf<CaffeineDose>()
        var failDelete = false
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
        override suspend fun writeCaffeine(d: CaffeineDose) { if (failWrite) throw IllegalStateException("denied"); coffees += d }
        override suspend fun deleteCaffeine(d: CaffeineDose) { if (failDelete) throw IllegalStateException("denied"); deleted += d }
    }

    private class FakeStore : Store {
        var profile: Profile? = Profile(40, true, 75.0)
        val doses = mutableListOf<CaffeineDose>()
        val checkIns = mutableListOf<EnergyCheckIn>()
        var failAdd = false
        var failRemove = false
        var failCheckIn = false
        val pts = mutableMapOf<LocalDate, Int>()
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p }
        override fun doses(from: Instant) = doses.filter { !it.at.isBefore(from) }
        override fun addDose(d: CaffeineDose) { if (failAdd) throw java.io.IOException("disk full"); doses += d }
        override fun removeDose(d: CaffeineDose) {
            if (failRemove) throw java.io.IOException("disk full")
            doses.indexOfFirst { it == d }.let { if (it >= 0) doses.removeAt(it) }
        }
        override fun checkIns(from: Instant) = checkIns.filter { !it.at.isBefore(from) }
        override fun addCheckIn(c: EnergyCheckIn) { checkIns += c }
        override fun replaceCheckIn(c: EnergyCheckIn, replaceFrom: Instant) {
            if (failCheckIn) throw java.io.IOException("disk full")
            checkIns.removeAll { !it.at.isBefore(replaceFrom) }; checkIns += c
        }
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

    private fun MainViewModel.doses() = model.value!!.snapshot.doses

    // ---- the time window: the day has not rolled at 01:00 ----

    @Test fun yesterdayEveningIsLoggableAt0100() {
        val (v, _) = vmAt("2026-10-23T01:00:00Z")
        v.refresh()
        assertEquals(LocalDate.of(2026, 10, 22), v.model.value!!.snapshot.date)
        val state = v.logCoffeeState()!!
        val now = v.now()
        val pick = resolvePick(23, 30, now, state.zone, windowStart(state.dayStartMs, now))
        val at = (pick as Pick.Ok).at
        assertEquals(Instant.parse("2026-10-22T23:30:00Z"), at)
        var result: CoffeeLog? = null
        v.logCoffee(95, at) { result = it }
        assertEquals(listOf(at), store.doses.map { it.at })
        assertEquals("Logged 95 mg at 23:30", (result as CoffeeLog.Saved).message)
        assertEquals(listOf("23:30"), v.energy()!!.loggedToday.map { it.timeLabel })
    }

    @Test fun futureTimeIsRejectedByThePickerAndClampedByTheViewModel() {
        val (v, _) = vmAt("2026-10-23T14:00:00Z")
        v.refresh()
        val state = v.logCoffeeState()!!
        val now = v.now()
        assertEquals(Pick.Future, resolvePick(14, 30, now, state.zone, windowStart(state.dayStartMs, now)))
        v.logCoffee(95, now.plusSeconds(1800))
        assertEquals(listOf(now), store.doses.map { it.at })
    }

    @Test fun amountOutOfRangeIsRefused() {
        val (v, _) = vmAt("2026-10-23T10:00:00Z")
        var result: CoffeeLog? = null
        v.logCoffee(0) { result = it }
        v.logCoffee(501) { result = it }
        assertTrue(result is CoffeeLog.Failed)
        assertTrue(store.doses.isEmpty())
    }

    // ---- confirmation, optimistic state ----

    @Test fun loggedDoseShowsAtOnceAndReportsSaved() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        var result: CoffeeLog? = null
        v.logCoffee(95) { result = it }
        val saved = result as CoffeeLog.Saved
        assertTrue(saved.synced)
        assertEquals("Logged 95 mg at 14:10", saved.message)
        assertEquals(listOf(saved.dose), health.coffees)
        assertEquals(listOf(95), v.energy()!!.loggedToday.map { it.mg })
    }

    @Test fun healthConnectDownStillShowsTheDoseAndSaysSo() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        health.available = false
        var result: CoffeeLog? = null
        v.logCoffee(95) { result = it }
        assertFalse((result as CoffeeLog.Saved).synced)
        assertTrue(health.coffees.isEmpty())
        // refresh could not read Health Connect, yet the stale model shows the dose
        assertEquals(listOf(95.0), v.doses().map { it.mg })
        assertEquals(1, v.energy()!!.loggedToday.size)
    }

    @Test fun healthConnectWriteFailureKeepsTheDose() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        health.failWrite = true
        var result: CoffeeLog? = null
        v.logCoffee(95) { result = it }
        assertFalse((result as CoffeeLog.Saved).synced)
        assertEquals(1, store.doses.size)
        assertEquals(1, v.doses().size)
        assertNull(v.error.value)
    }

    @Test fun withoutACallbackAnUnsyncedLogGoesToTheErrorSnackbar() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        health.failWrite = true
        val seen = mutableListOf<String?>()
        scope.launch { v.error.collect { seen += it } }
        v.logCoffee(95)
        // shown once; the refresh that follows may clear it afterwards
        assertTrue(seen.toString(), COFFEE_NOT_SYNCED in seen)
    }

    // ---- store failure ----

    @Test fun storeFailureSavesNothingAndReportsFailed() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        store.failAdd = true
        var result: CoffeeLog? = null
        v.logCoffee(95) { result = it }
        assertEquals(CoffeeLog.Failed("Couldn't save that coffee. Try again."), result)
        assertTrue(health.coffees.isEmpty())
        assertTrue(v.doses().isEmpty())
        // and the next try is not mistaken for a double tap
        store.failAdd = false
        v.logCoffee(95) { result = it }
        assertTrue(result is CoffeeLog.Saved)
    }

    @Test fun storeFailureWithoutCallbackSetsError() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        store.failAdd = true
        v.logCoffee(95)
        assertEquals("Couldn't save that coffee. Try again.", v.error.value)
    }

    // ---- undo and delete ----

    @Test fun undoRemovesFromStoreModelAndHealthConnect() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        var dose: CaffeineDose? = null
        v.logCoffee(95) { dose = (it as CoffeeLog.Saved).dose }
        assertTrue(v.removeCoffee(dose!!))
        assertTrue(store.doses.isEmpty())
        assertEquals(listOf(dose), health.deleted)
        assertTrue(v.doses().isEmpty())
        assertTrue(v.energy()!!.loggedToday.isEmpty())
    }

    @Test fun undoStillRemovesLocallyWhenHealthConnectWillNotDelete() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        var dose: CaffeineDose? = null
        v.logCoffee(95) { dose = (it as CoffeeLog.Saved).dose }
        health.failDelete = true
        assertTrue(v.removeCoffee(dose!!))
        assertTrue(store.doses.isEmpty())
        assertTrue(v.doses().isEmpty())
        assertNull(v.error.value)
    }

    @Test fun removeStoreFailureKeepsTheEntryAndSetsError() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        var dose: CaffeineDose? = null
        v.logCoffee(95) { dose = (it as CoffeeLog.Saved).dose }
        store.failRemove = true
        assertFalse(v.removeCoffee(dose!!))
        assertEquals("Couldn't remove that entry. Try again.", v.error.value)
        assertEquals(1, v.doses().size)
    }

    @Test fun restoreBringsADeletedEntryBack() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        var dose: CaffeineDose? = null
        v.logCoffee(95) { dose = (it as CoffeeLog.Saved).dose }
        v.removeCoffee(dose!!)
        assertTrue(v.restoreCoffee(dose!!))
        assertEquals(listOf(dose), store.doses)
        assertEquals(1, v.doses().size)
        assertEquals(listOf(dose, dose), health.coffees)
    }

    // ---- double tap ----

    @Test fun doubleTapLogsOnce() {
        val (v, clock) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        val results = mutableListOf<CoffeeLog>()
        v.logCoffee(95) { results += it }
        v.logCoffee(95) { results += it }
        assertEquals(1, store.doses.size)
        assertEquals(1, health.coffees.size)
        assertEquals(CoffeeLog.Ignored, results[1])
        // a different drink, or the same one a moment later, is a new log
        v.logCoffee(65) { results += it }
        clock.now = clock.now.plusSeconds(5)
        v.logCoffee(95) { results += it }
        assertEquals(3, store.doses.size)
    }

    // ---- check-in ----

    @Test fun checkInCountCoversAllHistory() {
        // five readings over the past two weeks, none within the old 48 h window
        (1..5).forEach { store.checkIns += EnergyCheckIn(Instant.parse("2026-10-23T09:00:00Z").minusSeconds(it * 3 * 86_400L), 3) }
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        assertEquals("", v.energy()!!.checkInLine)
        assertTrue(v.checkIn(4))
        assertEquals("Saved.", v.energy()!!.checkInLine)
        assertEquals(4, v.energy()!!.checkInRating)
    }

    @Test fun changingTheRatingReplacesRatherThanCounts() {
        val (v, clock) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        v.checkIn(4)
        clock.now = clock.now.plusSeconds(120)
        v.checkIn(2)
        assertEquals(2, v.energy()!!.checkInRating)
        assertEquals("Saved.", v.energy()!!.checkInLine)
        assertEquals(listOf(2), store.checkIns.map { it.rating })
    }

    @Test fun checkInStoreFailureSetsErrorAndKeepsOldRating() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        v.checkIn(4)
        store.failCheckIn = true
        assertFalse(v.checkIn(2))
        assertEquals("Couldn't save your check-in. Try again.", v.error.value)
        assertEquals(4, v.energy()!!.checkInRating)
    }

    @Test fun checkInRatingOutOfRangeIsIgnored() {
        val (v, _) = vmAt("2026-10-23T14:10:00Z")
        v.refresh()
        assertFalse(v.checkIn(0)); assertFalse(v.checkIn(6))
        assertTrue(store.checkIns.isEmpty())
    }
}
