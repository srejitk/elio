package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.state.TodayMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class MainViewModelTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 10, 22)
    private val clock = Clock.fixed(date.atTime(10, 40).atZone(zone).toInstant(), zone)

    private class FakeHealth : HealthSource {
        var failSleep = false

        /** Sleep reads wait for this while it is set and not complete. */
        var sleepGate: CompletableDeferred<Unit>? = null
        var sleepCalls = 0
        var nightsCalls = 0

        /** Reads that start before this instant (past-day reads) wait for [gate]. */
        var gate: CompletableDeferred<Unit>? = null
        var gateBefore: Instant = Instant.MIN
        val exerciseReads = mutableListOf<Pair<Instant, Instant>>()
        var sleep = listOf<SleepRecord>()
        var exercise = listOf<ActivitySession>()
        val coffees = mutableListOf<CaffeineDose>()
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> {
            sleepCalls++
            sleepGate?.await()
            if (failSleep) throw IllegalStateException("boom")
            return sleep.filter { it.end.isAfter(from) && it.start.isBefore(to) }
        }
        var hr = listOf<HrSample>()
        val hrReads = mutableListOf<Pair<Instant, Instant>>()
        override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> {
            hrReads += from to to
            if (from.isBefore(gateBefore)) gate?.await()
            return hr.filter { !it.at.isBefore(from) && !it.at.isAfter(to) }
        }
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals> {
            nightsCalls++
            return emptyList()
        }
        override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> {
            exerciseReads += from to to
            return exercise.filter { !it.start.isBefore(from) && it.start.isBefore(to) }
        }
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> = emptyMap()
        override suspend fun weightKg(): Double? = null
        var zepp: Instant? = null
        override suspend fun lastZeppRecordAt(): Instant? = zepp
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) { coffees += d }
        val waterWrites = mutableListOf<WaterEntry>()
        val waterDeletes = mutableListOf<WaterEntry>()
        var failWater = false
        override suspend fun writeWater(e: WaterEntry) { if (failWater) throw IllegalStateException("denied"); waterWrites += e }
        override suspend fun deleteWater(e: WaterEntry) { waterDeletes += e }
    }

    private class FakeStore : Store {
        var profile: Profile? = null
        var elio = listOf<ActivitySession>()
        val doses = mutableListOf<CaffeineDose>()
        val pts = mutableMapOf<LocalDate, Int>()
        var syncedFrom: LocalDate? = null
        var wakeNotified: LocalDate? = null
        override fun lastWakeNotified() = wakeNotified
        override fun saveLastWakeNotified(d: LocalDate) { wakeNotified = d }
        override fun pastSyncedFrom() = syncedFrom
        override fun savePastSyncedFrom(d: LocalDate) { syncedFrom = d }
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p }
        override fun doses(from: Instant) = doses.toList()
        override fun addDose(d: CaffeineDose) { doses += d }
        val water = mutableListOf<WaterEntry>()
        override fun water(from: Instant) = water.filter { !it.at.isBefore(from) }
        override fun addWater(e: WaterEntry) { water += e }
        override fun removeWater(e: WaterEntry) { water.remove(e) }
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        val checkIns = mutableListOf<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) { checkIns += c }
        override fun sessions(from: Instant) = elio
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts() = pts.toMap()
        override fun saveDailyPts(date: LocalDate, pts: Int) { this.pts[date] = pts }
        val overrides = mutableMapOf<String, Activity>()
        val learned = mutableMapOf<String, Activity>()
        override fun activityOverrides() = overrides.toMap()
        override fun saveActivityOverride(sessionId: String, a: Activity) { overrides[sessionId] = a }
        override fun learnedActivities() = learned.toMap()
        override fun saveLearnedActivity(key: String, a: Activity?) { if (a == null) learned -= key else learned[key] = a }
        val missed = mutableMapOf<LocalDate, MissedNight>()
        val missedSaves = mutableListOf<MissedNight>()
        var missedSaveFails = false
        override fun missedNights(from: LocalDate) = missed.values.filter { !it.date.isBefore(from) }.sortedBy { it.date }
        override fun saveMissedNight(n: MissedNight) {
            if (missedSaveFails) throw IllegalStateException("disk full")
            missedSaves += n; missed[n.date] = n
        }
    }

    private val health = FakeHealth()
    private val store = FakeStore().also { it.profile = Profile(40, true, 75.0) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private fun vm(): MainViewModel {
        val c = AppContainer(store, health, clock, scope)
        return MainViewModel(c, {}, scope)
    }

    @Test fun refreshSavesDailyPts() {
        val v = vm()
        assertEquals(TodayMode.LOADING, v.today.value.mode)
        v.refresh()
        val m = v.model.value!!
        assertNotEquals(TodayMode.LOADING, v.today.value.mode)
        assertEquals(m.spentPts, store.pts[date])
    }

    @Test fun logCoffeeWritesStoreAndHc() {
        val v = vm()
        v.logCoffee(95)
        assertEquals(listOf(95.0), store.doses.map { it.mg })
        assertEquals(listOf(95.0), health.coffees.map { it.mg })
        assertNotNull(v.model.value)
    }

    @Test fun logCoffeeAtPastTimeClampedToTodayAndNow() {
        val v = vm()
        val now = clock.instant()
        v.logCoffee(95, now.minusSeconds(3600))
        v.logCoffee(65, now.plusSeconds(600))
        v.logCoffee(45, now.minusSeconds(86_400))
        val dayStart = date.atStartOfDay(zone).toInstant()
        assertEquals(listOf(now.minusSeconds(3600), now, dayStart), store.doses.map { it.at })
        assertEquals(store.doses.map { it.at }, health.coffees.map { it.at })
    }

    @Test fun firstRunWhenNoProfile() {
        store.profile = null
        val v = vm()
        assertTrue(v.needsFirstRun.value)
        v.refresh()
        assertNull(v.model.value)
        v.saveProfile(Profile(30, false, 60.0))
        assertFalse(v.needsFirstRun.value)
        assertNotNull(v.model.value)
    }

    @Test fun refreshErrorKeepsLastState() {
        val v = vm()
        v.refresh()
        val before = v.model.value
        val todayBefore = v.today.value
        health.failSleep = true
        v.refresh()
        assertSame(before, v.model.value)
        assertEquals(todayBefore, v.today.value)
        assertEquals("boom", v.error.value)
    }

    @Test fun startSessionStartsServiceWithOrWithoutModel() {
        val started = mutableListOf<Activity>()
        val v = MainViewModel(AppContainer(store, health, clock, scope), { started += it }, scope)
        v.startSession(Activity.RUN) // before the model: HR params come from the profile
        assertEquals(listOf(Activity.RUN), started)
        assertNotNull(v.live.value)
        v.discardSession()
        v.startSession(Activity.WALK)
        assertEquals(listOf(Activity.RUN, Activity.WALK), started)
        assertNotNull(v.live.value)
    }

    @Test fun startSessionNeedsAProfile() {
        store.profile = null
        val started = mutableListOf<Activity>()
        val v = MainViewModel(AppContainer(store, health, clock, scope), { started += it }, scope)
        v.startSession(Activity.RUN)
        assertTrue(started.isEmpty())
        assertNull(v.live.value)
    }

    // ---- cached Today ----

    private class FakeTodayCache(var saved: CachedToday? = null) : TodayCache {
        override fun load() = saved
        override fun save(date: LocalDate, state: io.github.srejitk.elio.ui.state.TodayState) { saved = CachedToday(date, state) }
    }

    private fun cachedVm(cache: TodayCache, started: MutableList<Activity> = mutableListOf()) =
        MainViewModel(AppContainer(store, health, clock, scope, todayCache = cache), { started += it }, scope)

    /** A Today that no refresh would produce, to tell it from a fresh one. */
    private fun marker(day: LocalDate = date) = FakeTodayCache().also { c ->
        val v = vm(); v.refresh()
        c.saved = CachedToday(day, v.today.value.copy(dateLine = "cached"))
    }

    @Test fun refreshSavesTodayForItsDay() {
        val cache = FakeTodayCache()
        val v = cachedVm(cache)
        v.refresh()
        assertEquals(date, cache.saved!!.date)
        assertEquals(v.today.value, cache.saved!!.state)
    }

    @Test fun cachedTodayShownBeforeRefreshCompletes() {
        val v = cachedVm(marker())
        assertEquals("cached", v.today.value.dateLine)
        assertNotEquals(TodayMode.LOADING, v.today.value.mode)
        assertNull(v.model.value)
    }

    @Test fun cachedTodayForAnotherDayIsNotShown() {
        assertEquals(TodayMode.LOADING, cachedVm(marker(date.minusDays(1))).today.value.mode)
        assertEquals(TodayMode.LOADING, cachedVm(marker(date.plusDays(1))).today.value.mode)
    }

    @Test fun cachedTodayNotShownWithoutProfile() {
        val cache = marker()
        store.profile = null
        assertEquals(TodayMode.LOADING, cachedVm(cache).today.value.mode)
    }

    @Test fun cachedTodayNotShownWhileASessionIsLive() {
        val cache = marker()
        val c = AppContainer(store, health, clock, scope, todayCache = cache)
        c.session.start(Activity.RUN, HrParams(60.0, 190.0, true))
        assertEquals(TodayMode.LOADING, MainViewModel(c, {}, scope).today.value.mode)
    }

    @Test fun cachedTodayWithASessionInProgressIsNotShown() {
        val c = marker()
        c.saved = CachedToday(date, c.saved!!.state.copy(activeSessionId = "s1"))
        assertEquals(TodayMode.LOADING, cachedVm(c).today.value.mode)
    }

    @Test fun refreshReplacesCachedToday() {
        val cache = marker()
        val v = cachedVm(cache)
        v.refresh()
        assertNotNull(v.model.value)
        assertNotEquals("cached", v.today.value.dateLine)
        assertEquals(v.today.value, cache.saved!!.state)
    }

    @Test fun failedFirstRefreshFallsBackToStoreOnlyToday() {
        health.failSleep = true
        val v = cachedVm(marker())
        v.refresh() // no model yet: falls back to the store-only Today, which replaces the cached one
        assertNotNull(v.model.value)
        assertEquals("boom", v.error.value)
    }

    @Test fun actionsTakenWhileCachedTodayShowsAreKept() {
        val started = mutableListOf<Activity>()
        val v = cachedVm(marker(), started)
        assertNull(v.model.value)
        v.logCoffee(95)
        assertEquals(listOf(95.0), store.doses.map { it.mg })
        assertEquals(listOf(95.0), health.coffees.map { it.mg })
        v.checkIn(4)
        assertEquals(listOf(4), store.checkIns.map { it.rating })
        v.startSession(Activity.RUN)
        assertEquals(listOf(Activity.RUN), started)
        assertNotNull(v.live.value)
    }

    @Test fun logCoffeeSheetOpensBeforeTheModelLoads() {
        val v = cachedVm(marker())
        assertNull(v.model.value)
        val sheet = v.logCoffeeState()
        assertEquals(7, sheet.presets.size)
        assertEquals(10 * 60 + 40, sheet.nowMin)
    }

    @Test fun detailStatesAreNullUntilTheModelLoads() {
        val v = cachedVm(marker())
        assertNull(v.why()); assertNull(v.sleep()); assertNull(v.energy()); assertNull(v.windDown()); assertNull(v.week())
        v.refresh()
        assertNotNull(v.why()); assertNotNull(v.sleep()); assertNotNull(v.energy()); assertNotNull(v.windDown()); assertNotNull(v.week())
    }

    @Test fun healthUnavailableStillProducesToday() {
        val h = object : HealthSource by health { override suspend fun available() = false }
        val v = MainViewModel(AppContainer(store, h, clock, scope), {}, scope)
        v.refresh()
        assertNotNull(v.model.value)
        assertNotEquals(TodayMode.LOADING, v.today.value.mode)
    }

    @Test fun permissionDeniedFirstLoadFallsBackAndReportsError() {
        health.failSleep = true
        val v = vm()
        v.refresh()
        assertNotNull(v.model.value)
        assertEquals("boom", v.error.value)
    }

    private fun at(n: Long, h: Int, m: Int = 0) = date.minusDays(n).atTime(h, m).atZone(zone).toInstant()
    private fun night(n: Long) = SleepRecord(at(n + 1, 23), at(n, 6, 30), 450)
    private fun run(n: Long) = ActivitySession("zepp-$n", Activity.RUN, at(n, 8), at(n, 8, 30), Source.ZEPP)

    @Test fun refreshBackfillsPastDaysFromHealthConnect() {
        health.sleep = (1L..10L).map(::night)
        health.exercise = listOf(run(3))
        val v = vm()
        v.refresh()
        assertEquals(180, store.pts[date.minusDays(3)]) // 30 min run, no HR: default 6 pts/min
        assertEquals(0, store.pts[date.minusDays(5)]) // slept, no sessions: a real rest day
        assertNull(store.pts[date.minusDays(20)]) // no data at all: not stored
        val m = v.model.value!!
        assertEquals(10, m.snapshot.dailyPts.size)
        assertFalse(m.budgetEstimated)
        assertEquals((28L downTo 1L).map { date.minusDays(it) }, v.past.value.keys.sortedBy { it.toEpochDay() })
    }

    @Test fun todayIsPublishedBeforePastDaysFinish() {
        health.sleep = (1L..10L).map(::night)
        health.exercise = listOf(run(3))
        val gate = CompletableDeferred<Unit>()
        health.gate = gate
        health.gateBefore = at(0, 0)
        val v = vm()
        v.refresh()
        // the past-day HR read is blocked: Today and the model are already out, the backfill is not
        assertNotEquals(TodayMode.LOADING, v.today.value.mode)
        assertNotNull(v.model.value)
        assertTrue(v.past.value.isEmpty())
        assertNull(store.pts[date.minusDays(3)])
        assertEquals(store.pts[date], v.model.value!!.spentPts)
        gate.complete(Unit)
        assertEquals(180, store.pts[date.minusDays(3)])
        assertEquals(28, v.past.value.size)
        assertFalse(v.model.value!!.budgetEstimated) // rebuilt with the new baseline
    }

    @Test fun pastDayFailureKeepsTodayAndReportsError() {
        val gate = CompletableDeferred<Unit>()
        gate.completeExceptionally(IllegalStateException("late"))
        health.gate = gate
        health.gateBefore = at(0, 0)
        val v = vm()
        v.refresh()
        assertNotEquals(TodayMode.LOADING, v.today.value.mode)
        assertEquals("late", v.error.value)
    }

    @Test fun coldStartWithAll28DaysStoredReadsOnlyYesterday() {
        (1L..28L).forEach { store.pts[date.minusDays(it)] = 100 }
        val v = vm()
        v.refresh()
        assertEquals(setOf(date.minusDays(1)), v.past.value.keys)
        val past = health.hrReads.filter { it.first.isBefore(at(0, 0)) }
        assertEquals(listOf(at(1, 0) to at(0, 0)), past)
        assertEquals(28, v.model.value!!.snapshot.dailyPts.size)
    }

    @Test fun coldStartReadsFromEarliestMissingStoredDay() {
        (1L..28L).filter { it != 9L }.forEach { store.pts[date.minusDays(it)] = 100 }
        val v = vm()
        v.refresh()
        assertEquals((9L downTo 1L).map { date.minusDays(it) }, v.past.value.keys.sortedBy { it.toEpochDay() })
    }

    @Test fun recentDaysLoadOnDemandForBodyAndHrv() {
        (1L..28L).forEach { store.pts[date.minusDays(it)] = 100 }
        health.exercise = listOf(run(5))
        val v = vm()
        v.refresh()
        assertNull(v.past.value[date.minusDays(5)])
        v.loadRecent(14)
        assertEquals(14, v.past.value.size)
        assertEquals(1, v.past.value[date.minusDays(5)]!!.zepp.size)
        val reads = health.hrReads.size
        v.loadRecent(14)
        assertEquals(reads, health.hrReads.size) // already loaded
    }

    @Test fun emptyDaysAreNotReadAgainOnTheNextColdStart() {
        health.sleep = (21L..28L).map(::night) + (1L..9L).map(::night) // days 10..20 have no data
        val first = vm()
        first.refresh()
        assertNull(store.pts[date.minusDays(15)])
        assertEquals(date.minusDays(28), store.syncedFrom)
        health.hrReads.clear()
        val second = vm()
        second.refresh()
        assertEquals(setOf(date.minusDays(1)), second.past.value.keys)
        assertEquals(listOf(at(1, 0) to at(0, 0)), health.hrReads.filter { it.first.isBefore(at(0, 0)) })
    }

    @Test fun learnedRuleRescoresStoredBaselineDaysThatAreNotLoaded() {
        (1L..28L).forEach { store.pts[date.minusDays(it)] = 100 }
        health.sleep = (1L..28L).map(::night)
        health.exercise = listOf(zeppOther("zepp-old", at(10, 18), at(10, 19)), zeppOther("zepp-now", at(0, 9), at(0, 10)))
        val v = vm()
        v.refresh()
        assertEquals(setOf(date.minusDays(1)), v.past.value.keys) // only yesterday loaded
        assertEquals(100, store.pts[date.minusDays(10)])
        v.changeActivity("zepp-now", Activity.TABLE_TENNIS)
        assertEquals(450, store.pts[date.minusDays(10)]) // 60 min table tennis, no HR: 7.5 pts/min
        assertEquals(28, v.past.value.size)
        assertEquals(Activity.TABLE_TENNIS, v.day(date.minusDays(10))!!.rows.single().activity)
    }

    @Test fun sleepReadOncePerRefresh() {
        health.sleep = (1L..10L).map(::night)
        val v = vm()
        v.refresh()
        assertEquals(1, health.sleepCalls)
        assertEquals(1, health.nightsCalls)
        v.refresh()
        assertEquals(2, health.sleepCalls)
        assertEquals(2, health.nightsCalls)
    }

    @Test fun refreshLocalMakesNoHealthConnectCall() {
        val v = vm()
        v.refresh()
        val (sleeps, hrs, exercises) = Triple(health.sleepCalls, health.hrReads.size, health.exerciseReads.size)
        v.logCoffee(95)
        assertEquals(listOf(95.0), v.model.value!!.snapshot.doses.map { it.mg })
        v.checkIn(4)
        assertEquals(Triple(sleeps, hrs, exercises), Triple(health.sleepCalls, health.hrReads.size, health.exerciseReads.size))
    }

    @Test fun refreshLocalWithoutModelFallsBackToFullRefresh() {
        val v = vm()
        v.refreshLocal()
        assertNotNull(v.model.value)
        assertEquals(1, health.sleepCalls)
    }

    @Test fun overlappingRefreshesRunOnceMoreNotOnePerCall() {
        health.sleepGate = CompletableDeferred()
        val v = vm()
        v.refresh()
        v.refresh()
        v.refresh()
        assertEquals(1, health.sleepCalls) // the first is still waiting on Health Connect
        health.sleepGate!!.complete(Unit)
        assertEquals(2, health.sleepCalls) // one more for all the calls made meanwhile
        assertNotNull(v.model.value)
    }

    @Test fun refreshLocalDuringFullRefreshAsksForAnotherFullRefresh() {
        health.sleepGate = CompletableDeferred()
        val v = vm()
        v.refresh()
        v.refreshLocal()
        health.sleepGate!!.complete(Unit)
        assertEquals(2, health.sleepCalls)
    }

    @Test fun resumeWithinAMinuteSkipsTheRead() {
        var t = 1_000_000L
        val v = vm().also { it.monotonicMs = { t } }
        v.refreshOnResume() // no model yet: reads
        assertEquals(1, health.sleepCalls)
        t += 30_000
        v.refreshOnResume()
        assertEquals(1, health.sleepCalls)
        t += 31_000
        v.refreshOnResume()
        assertEquals(2, health.sleepCalls)
    }

    @Test fun resumeInAnotherTimeZoneAlwaysReads() {
        var where: ZoneId = zone
        val moving = object : Clock() {
            override fun getZone() = where
            override fun withZone(z: ZoneId): Clock = clock.withZone(z)
            override fun instant(): Instant = clock.instant()
        }
        val v = MainViewModel(AppContainer(store, health, moving, scope), {}, scope).also { it.monotonicMs = { 1_000_000L } }
        v.refreshOnResume()
        v.refreshOnResume()
        assertEquals(1, health.sleepCalls)
        where = ZoneId.of("Asia/Tokyo")
        v.refreshOnResume()
        assertEquals(2, health.sleepCalls)
        assertEquals(where, v.model.value!!.snapshot.zone)
        v.refreshOnResume() // settled in the new zone
        assertEquals(2, health.sleepCalls)
    }

    @Test fun resumeAfterLeavingForAnotherAppAlwaysReads() {
        var t = 1_000_000L
        val v = vm().also { it.monotonicMs = { t } }
        v.refreshOnResume()
        t += 5_000
        v.leftForOtherApp()
        v.refreshOnResume()
        assertEquals(2, health.sleepCalls)
        t += 5_000
        v.refreshOnResume() // the flag is used up
        assertEquals(2, health.sleepCalls)
    }

    @Test fun deletingElioSessionBringsBackTheOtherAppSessionItHid() {
        val start = at(0, 9)
        val zepp = ActivitySession("zepp-tt", Activity.TABLE_TENNIS, start, at(0, 10), Source.ZEPP)
        health.exercise = listOf(zepp)
        store.elio = listOf(ActivitySession("elio-tt", Activity.TABLE_TENNIS, start, at(0, 10), Source.ELIO))
        val v = vm()
        v.refresh()
        assertEquals(listOf("elio-tt"), v.model.value!!.snapshot.sessions.map { it.id })
        store.elio = emptyList()
        v.refreshLocal()
        assertEquals(listOf("zepp-tt"), v.model.value!!.snapshot.sessions.map { it.id })
    }

    private class MutableClock(var now: Instant, private val z: ZoneId) : Clock() {
        override fun getZone() = z
        override fun withZone(zone: ZoneId) = MutableClock(now, zone)
        override fun instant() = now
    }

    @Test fun refreshLocalAfterLogicalDayTurnsDoesFullRefresh() {
        // wake target 07:00: the logical day turns at 04:00, on the same calendar date
        health.sleep = fourteen()
        store.profile = Profile(40, true, 75.0, targetWake = LocalTime.of(7, 0))
        val c = MutableClock(Instant.parse("2026-10-23T03:58:00Z"), zone)
        val v = MainViewModel(AppContainer(store, health, c, scope), {}, scope)
        v.refresh()
        assertEquals(lastNight, v.model.value!!.snapshot.date)
        val reads = health.sleepCalls
        c.now = Instant.parse("2026-10-23T04:05:00Z")
        v.logCoffee(95)
        assertEquals(reads + 1, health.sleepCalls)
        assertEquals(LocalDate.of(2026, 10, 23), v.model.value!!.snapshot.date)
        v.logCoffee(65, c.now.plusSeconds(-1)) // same logical day now: store only
        assertEquals(reads + 1, health.sleepCalls)
    }

    @Test fun offlineFirstLoadDoesNotHoldOffTheNextResume() {
        var t = 1_000_000L
        var online = false
        val source = object : HealthSource by health {
            override suspend fun available() = online
        }
        val v = MainViewModel(AppContainer(store, source, clock, scope), {}, scope).also { it.monotonicMs = { t } }
        v.refresh()
        assertNotNull(v.model.value) // store-only model
        online = true // the user granted access in system settings
        t += 5_000
        v.refreshOnResume()
        assertEquals(1, health.sleepCalls)
    }

    @Test fun refreshLocalOnOfflineModelWritesNoCaches() {
        val source = object : HealthSource by health {
            override suspend fun available() = false
        }
        val v = MainViewModel(AppContainer(store, source, clock, scope), {}, scope)
        v.refresh()
        store.pts.clear()
        v.checkIn(3)
        assertTrue(store.pts.isEmpty())
    }

    @Test fun openingTheAppAfterWakingSettlesTheLastNightNotice() {
        val woken = (0L..13L).map { nightEnding(LocalDate.of(2026, 10, 23).minusDays(it)) }
        val v = vmAt("2026-10-23T08:00:00Z", woken)
        v.refresh()
        assertEquals(LocalDate.of(2026, 10, 23), store.wakeNotified)
    }

    @Test fun noWakeYetLeavesTheNoticeOpen() {
        val v = vmAt("2026-10-23T05:00:00Z", fourteen())
        v.refresh()
        assertNull(store.wakeNotified)
    }

    @Test fun beforeWakeReadsOneSnapshotForYesterday() {
        val now = Instant.parse("2026-10-23T00:18:00Z")
        val v = vmAt("2026-10-23T00:18:00Z", fourteen())
        v.refresh()
        assertEquals(lastNight, v.model.value!!.snapshot.date)
        assertEquals(1, health.sleepCalls)
        assertEquals(1, health.nightsCalls)
        // one snapshot's worth of day reads (to now); the backfill reads end at midnight
        assertEquals(1, health.exerciseReads.count { it.second == now })
        assertEquals(1, health.hrReads.count { it.second == now })
        assertEquals(lastNight.atStartOfDay(zone).toInstant(), health.exerciseReads.single { it.second == now }.first)
    }

    @Test fun weekShowsPastZeppSessionsAndPagesBack() {
        health.sleep = (1L..10L).map(::night)
        health.exercise = listOf(run(3), run(45))
        val v = vm()
        v.refresh()
        val w = v.week()!!
        assertEquals("This week", w.title)
        assertFalse(w.hasNext)
        assertEquals(1, w.days[0].rows.size) // Monday 19 Oct
        val d = v.day(date.minusDays(3))!!
        assertEquals("Monday 19 October", d.title)
        assertEquals("Slept 7h 30 · bed 23:00 · up 06:30", d.sleepLine)
        assertTrue(d.ptsLine, d.ptsLine.startsWith("180 pts spent of ")) // past days carry the budget from their baseline
        assertEquals("Last week", v.week(date.minusWeeks(1))!!.title)

        val old = date.minusDays(45) // Monday 7 Sep, outside the 28 days read on refresh
        assertTrue(v.week(old)!!.days[0].rows.isEmpty())
        v.loadWeek(old)
        val ow = v.week(old)!!
        assertEquals("Week of 7 Sep", ow.title)
        assertTrue(ow.hasNext)
        assertEquals(1, ow.days[0].rows.size)
        assertEquals("180 pts spent of 400 budget", v.day(old)!!.ptsLine) // no history before it: the default budget
    }

    private fun hrEvery30s(from: Instant, minutes: Int, bpm: Int) =
        (0 until minutes * 2).map { HrSample(from.plusSeconds(it * 30L), bpm) }

    @Test fun afterZeppSessionTodayHasZonesFromHealthConnectHr() {
        val start = at(0, 9)
        health.exercise = listOf(ActivitySession("zepp-tt", Activity.TABLE_TENNIS, start, at(0, 10), Source.ZEPP))
        health.hr = hrEvery30s(start, 60, 140)
        val v = vm()
        v.refresh()
        val m = v.model.value!!
        val a = v.after("zepp-tt")!!
        val z = LoadEngine.zone(140, m.hr)
        assertEquals(60, a.zoneMinutes.sum())
        assertEquals(60, a.zoneMinutes[z - 1])
        assertEquals(140, a.peakBpm)
        assertEquals("1h 00 · avg 140 bpm", a.summaryLine)
        // pts come from the same HR and params as the zones
        val pts = m.sessions.first { it.id == "zepp-tt" }.pts
        assertEquals(LoadEngine.sessionPts(health.hr, m.hr, Activity.TABLE_TENNIS, 60), pts)
        assertEquals(pts, a.spentPts)
    }

    @Test fun afterStraplessElioSessionTodayHasZonesAndPtsFromWatchHr() {
        val start = at(0, 8)
        store.elio = listOf(ActivitySession("h-walk", Activity.WALK, start, at(0, 9), Source.ELIO, 60, strapHr = false))
        health.hr = hrEvery30s(start, 60, 130)
        val v = vm()
        v.refresh()
        val m = v.model.value!!
        val a = v.after("h-walk")!!
        assertEquals(60, a.zoneMinutes.sum())
        assertEquals(60, a.zoneMinutes[LoadEngine.zone(130, m.hr) - 1])
        val expected = LoadEngine.sessionPts(health.hr, m.hr, Activity.WALK, 60)
        assertNotEquals(60, expected)
        assertEquals(expected, a.spentPts)
        assertEquals(expected, m.sessions.first { it.id == "h-walk" }.pts)
    }

    @Test fun afterPastStraplessElioSessionIsRescoredFromLoadedHr() {
        store.elio = listOf(ActivitySession("h-old", Activity.WALK, at(1, 8), at(1, 8, 30), Source.ELIO, 30, strapHr = false))
        val v = vm()
        v.refresh()
        health.hr = hrEvery30s(at(1, 8), 30, 130)
        v.loadSessionHr("h-old")
        val m = v.model.value!!
        val a = v.after("h-old")!!
        assertEquals(30, a.zoneMinutes.sum())
        val expected = LoadEngine.sessionPts(health.hr, m.hr, Activity.WALK, 30)
        assertNotEquals(30, expected)
        assertEquals(expected, a.spentPts)
    }

    @Test fun afterStrapElioSessionKeepsItsPts() {
        store.elio = listOf(ActivitySession("h-strap", Activity.WALK, at(0, 8), at(0, 9), Source.ELIO, 77, strapHr = true))
        health.hr = hrEvery30s(at(0, 8), 60, 130)
        val v = vm()
        v.refresh()
        assertEquals(77, v.after("h-strap")!!.spentPts)
    }

    @Test fun afterPastSessionLoadsHrOnce() {
        health.exercise = listOf(run(1))
        val v = vm()
        v.refresh()
        health.hr = hrEvery30s(at(1, 8), 30, 150)
        assertEquals(0, v.after("zepp-1")!!.zoneMinutes.sum()) // not read yet
        val reads = health.hrReads.size
        v.loadSessionHr("zepp-1")
        assertEquals(reads + 1, health.hrReads.size)
        assertEquals(at(1, 8) to at(1, 8, 30), health.hrReads.last())
        val a = v.after("zepp-1")!!
        assertEquals(30, a.zoneMinutes.sum())
        assertEquals(150, a.peakBpm)
        v.loadSessionHr("zepp-1")
        assertEquals(reads + 1, health.hrReads.size) // cached
    }

    private val otherType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
    private val runType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
    private fun zeppOther(id: String, start: Instant, end: Instant) =
        ActivitySession(id, Activity.OTHER, start, end, Source.ZEPP, hcType = otherType)

    @Test fun changeActivityUpdatesSummaryAndToday() {
        val start = at(0, 9)
        health.exercise = listOf(zeppOther("zepp-tt", start, at(0, 10)))
        health.hr = hrEvery30s(start, 60, 140)
        val v = vm()
        v.refresh()
        val before = v.after("zepp-tt")!!
        assertEquals("Other done", before.title)
        assertTrue(before.canChangeActivity)
        assertEquals("From Zepp · Health Connect type 0 (OTHER_WORKOUT) · no title", before.sourceLine)
        assertEquals(Activity.OTHER, v.today.value.rows.single().activity)

        v.changeActivity("zepp-tt", Activity.TABLE_TENNIS)
        val m = v.model.value!!
        val a = v.after("zepp-tt")!!
        assertEquals("Table tennis done", a.title)
        assertEquals(Activity.TABLE_TENNIS, a.activity)
        val pts = LoadEngine.sessionPts(health.hr, m.hr, Activity.TABLE_TENNIS, 60)
        assertEquals(pts, a.spentPts)
        val row = v.today.value.rows.single()
        assertEquals(Activity.TABLE_TENNIS, row.activity)
        assertEquals("Table tennis", row.title)
        assertEquals(pts, row.pts)
        assertEquals(pts, store.pts[date])
        assertEquals(mapOf("zepp-tt" to Activity.TABLE_TENNIS), store.overrides)
        assertEquals(mapOf(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, otherType) to Activity.TABLE_TENNIS), store.learned)
    }

    @Test fun learnedTypeAppliesToPastAndFutureSessions() {
        health.sleep = (1L..10L).map(::night)
        health.exercise = listOf(zeppOther("zepp-old", at(4, 18), at(4, 19)), zeppOther("zepp-now", at(0, 9), at(0, 10)))
        val v = vm()
        v.refresh()
        assertEquals(240, store.pts[date.minusDays(4)]) // 60 min Other, no HR: 4 pts/min
        assertEquals(Activity.OTHER, v.day(date.minusDays(4))!!.rows.single().activity)

        v.changeActivity("zepp-now", Activity.TABLE_TENNIS)
        // the other session of the same raw type follows, re-scored for table tennis (7.5 pts/min without HR)
        val old = v.day(date.minusDays(4))!!.rows.single()
        assertEquals(Activity.TABLE_TENNIS, old.activity)
        assertEquals(450, old.pts)
        assertEquals(450, store.pts[date.minusDays(4)]) // stored daily pts rewritten, not only yesterday's
        assertEquals("Table tennis done", v.after("zepp-old")!!.title)

        // a later Zepp session of that type arrives already relabelled
        health.exercise = health.exercise + zeppOther("zepp-later", at(0, 10, 15), at(0, 10, 30))
        v.refresh()
        assertEquals(Activity.TABLE_TENNIS, v.model.value!!.sessions.first { it.id == "zepp-later" }.activity)
    }

    @Test fun relabelOfMappedTypeIsPerSessionOnly() {
        health.exercise = listOf(
            ActivitySession("zepp-r1", Activity.RUN, at(0, 7), at(0, 7, 30), Source.ZEPP, hcType = runType),
            ActivitySession("zepp-r2", Activity.RUN, at(0, 8), at(0, 8, 30), Source.ZEPP, hcType = runType),
        )
        val v = vm()
        v.refresh()
        assertNull(v.after("zepp-r1")!!.sourceLine) // a mapped type needs no diagnosis
        v.changeActivity("zepp-r1", Activity.WALK)
        assertTrue(store.learned.isEmpty())
        val acts = v.model.value!!.sessions.associate { it.id to it.activity }
        assertEquals(mapOf("zepp-r1" to Activity.WALK, "zepp-r2" to Activity.RUN), acts)
    }

    private val samsung = "com.sec.android.app.shealth"
    private fun samsungOther(id: String, start: Instant, end: Instant) =
        ActivitySession(id, Activity.OTHER, start, end, Source.OTHER, hcType = otherType, origin = samsung)

    @Test fun relabelOtherAppSessionLearnsForThatAppOnly() {
        health.exercise = listOf(
            samsungOther("hc-1", at(0, 7), at(0, 7, 30)),
            samsungOther("hc-2", at(0, 9), at(0, 9, 30)),
            zeppOther("zepp-3", at(0, 10), at(0, 10, 20)),
        )
        val v = vm()
        v.refresh()
        val before = v.after("hc-1")!!
        assertTrue(before.canChangeActivity)
        assertEquals("From Samsung Health · Health Connect type 0 (OTHER_WORKOUT) · no title", before.sourceLine)
        assertEquals("07:00 · 30 min · done · from Samsung Health", v.today.value.rows.first().subtitle)

        v.changeActivity("hc-1", Activity.STRENGTH)
        assertEquals(mapOf(HcMappers.learnKey(samsung, otherType) to Activity.STRENGTH), store.learned)
        val acts = v.model.value!!.sessions.associate { it.id to it.activity }
        // the other Samsung Health session of that type follows; Zepp's of the same type does not
        assertEquals(mapOf("hc-1" to Activity.STRENGTH, "hc-2" to Activity.STRENGTH, "zepp-3" to Activity.OTHER), acts)
        // 30 min strength, no HR: at least 5 pts/min
        assertEquals(150, v.model.value!!.sessions.first { it.id == "hc-1" }.pts)
    }

    @Test fun everydayActivityOnTodayCountsAndCannotBeChangedOrDeleted() {
        // a 30-min unrecorded walk at 120 bpm, plus HR inside a Zepp run that must not count twice
        val walk = (0 until 30).map { HrSample(at(0, 8).plusSeconds(it * 60L), 125) }
        val run = (0 until 60).map { HrSample(at(0, 9).plusSeconds(it * 30L), 160) }
        health.hr = walk + run
        health.exercise = listOf(ActivitySession("zepp-run", Activity.RUN, at(0, 9), at(0, 9, 30), Source.ZEPP))
        val v = vm()
        v.refresh()
        val m = v.model.value!!
        val e = m.sessions.single { it.isEveryday }
        assertEquals(at(0, 8), e.start)
        assertEquals(30 * 60, e.activeSec)
        assertTrue(e.pts > 0)
        assertEquals(m.sessions.sumOf { it.pts }, m.spentPts)
        assertEquals(m.spentPts, store.pts[date])
        val row = v.today.value.rows.single { it.activity == Activity.EVERYDAY }
        assertEquals("Everyday activity", row.title)
        assertEquals("30 min in zone 2+", row.subtitle)
        assertEquals(e.pts, row.pts)
        assertFalse(Activity.EVERYDAY in v.today.value.quickStart)
        // its summary shows only its own bouts; it cannot be relabelled or deleted
        val a = v.after(e.id)!!
        assertEquals("Everyday activity", a.title)
        assertEquals(30, a.zoneMinutes.sum())
        assertEquals(125, a.peakBpm)
        assertFalse(a.canChangeActivity)
        assertFalse(v.canDeleteSession(e.id))
        v.changeActivity(e.id, Activity.RUN)
        assertTrue(store.overrides.isEmpty())
        assertEquals(Activity.EVERYDAY, v.model.value!!.sessions.single { it.id == e.id }.activity)
        // and it shows in the week
        assertEquals(1, v.week()!!.days.single { it.isToday }.rows.count { it.activity == Activity.EVERYDAY })
    }

    @Test fun pastEverydayActivityBackfilledFromOneHrRead() {
        health.sleep = (1L..10L).map(::night)
        health.hr = (0 until 40).map { HrSample(at(3, 12).plusSeconds(it * 60L), 130) }
        val v = vm()
        v.refresh()
        val e = v.past.value[date.minusDays(3)]!!.everyday!!
        assertEquals(40 * 60, e.activeSec)
        assertEquals(e.pts, store.pts[date.minusDays(3)])
        assertEquals("Everyday activity", v.day(date.minusDays(3))!!.rows.single().title)
        // today's snapshot read plus one read for the 28-day backfill: never per day or per hour
        assertEquals(2, health.hrReads.size)
    }

    private fun vmAt(iso: String, nights: List<SleepRecord>, targetWake: LocalTime? = null): MainViewModel {
        health.sleep = nights
        store.profile = Profile(40, true, 75.0, targetWake = targetWake)
        val c = Clock.fixed(Instant.parse(iso), zone)
        return MainViewModel(AppContainer(store, health, c, scope), {}, scope)
    }
    private fun nightEnding(d: LocalDate) =
        SleepRecord(d.minusDays(1).atTime(23, 0).atZone(zone).toInstant(), d.atTime(6, 40).atZone(zone).toInstant(), 450)
    private val lastNight = LocalDate.of(2026, 10, 22)
    private fun fourteen() = (0L..13L).map { nightEnding(lastNight.minusDays(it)) }

    @Test fun afterMidnightStaysOnYesterday() {
        val v = vmAt("2026-10-23T00:18:00Z", fourteen())
        v.refresh()
        assertEquals(lastNight, v.model.value!!.snapshot.date)
        assertTrue(v.today.value.toString(), v.today.value.toString().contains("Past bedtime. Sleep now"))
    }

    @Test fun afterWakeRecordedRollsOver() {
        val v = vmAt("2026-10-23T07:30:00Z", fourteen() + nightEnding(LocalDate.of(2026, 10, 23)))
        v.refresh()
        assertEquals(LocalDate.of(2026, 10, 23), v.model.value!!.snapshot.date)
    }

    @Test fun targetMovesRollover() {
        val v = vmAt("2026-10-23T05:30:00Z", fourteen(), LocalTime.of(9, 0))
        v.refresh()
        assertEquals(lastNight, v.model.value!!.snapshot.date)
    }

    @Test fun coffeeClampLogicalDay() {
        val v = vmAt("2026-10-23T00:18:00Z", fourteen())
        v.refresh()
        val at = Instant.parse("2026-10-22T23:30:00Z")
        v.logCoffee(95, at)
        assertEquals(listOf(at), store.doses.map { it.at })
    }

    @Test fun pointsSavedUnderLogicalDay() {
        val v = vmAt("2026-10-23T00:18:00Z", fourteen())
        v.refresh()
        assertNotNull(store.pts[lastNight])
        assertNull(store.pts[LocalDate.of(2026, 10, 23)])
    }

    @Test fun logWaterWritesStoreHcAndShowsOnToday() {
        val v = vm()
        v.refresh()
        var result: io.github.srejitk.elio.ui.state.WaterLog? = null
        v.logWater(250) { result = it }
        assertEquals(listOf(250), store.water.map { it.ml })
        assertEquals(store.water, health.waterWrites)
        val saved = result as io.github.srejitk.elio.ui.state.WaterLog.Saved
        assertTrue(saved.synced); assertEquals("Added 250 ml", saved.message)
        assertEquals(250, v.today.value.water!!.totalMl)
    }

    @Test fun logWaterClampsFutureTimeAndRejectsBadAmounts() {
        val v = vm()
        val now = clock.instant()
        v.logWater(500, now.plusSeconds(3600))
        assertEquals(listOf(now), store.water.map { it.at })
        var r: io.github.srejitk.elio.ui.state.WaterLog? = null
        v.logWater(0) { r = it }
        assertTrue(r is io.github.srejitk.elio.ui.state.WaterLog.Failed)
        v.logWater(5000) { r = it }
        assertTrue(r is io.github.srejitk.elio.ui.state.WaterLog.Failed)
        assertEquals(1, store.water.size)
    }

    @Test fun logWaterKeepsEntryWhenHealthConnectRefuses() {
        health.failWater = true
        val v = vm()
        var r: io.github.srejitk.elio.ui.state.WaterLog? = null
        v.logWater(250) { r = it }
        assertEquals(1, store.water.size)
        assertFalse((r as io.github.srejitk.elio.ui.state.WaterLog.Saved).synced)
    }

    @Test fun editWaterReplacesEntryInStoreModelAndHealthConnect() {
        val v = vm()
        v.refresh()
        var entry: WaterEntry? = null
        v.logWater(500) { entry = (it as io.github.srejitk.elio.ui.state.WaterLog.Saved).entry }
        assertTrue(v.editWater(entry!!, 300, entry!!.at.minusSeconds(1800)))
        assertEquals(listOf(300), store.water.map { it.ml })
        assertEquals(entry!!.at.minusSeconds(1800), store.water.single().at)
        assertEquals(listOf(entry), health.waterDeletes)
        assertEquals(300, v.today.value.water!!.totalMl)
        assertEquals(1, v.today.value.water!!.entries.size)
        assertTrue(v.unsyncedWater.value.isEmpty())
    }

    @Test fun editWaterRejectsBadAmountAndClampsFutureTime() {
        val v = vm()
        v.refresh()
        var entry: WaterEntry? = null
        v.logWater(500) { entry = (it as io.github.srejitk.elio.ui.state.WaterLog.Saved).entry }
        assertFalse(v.editWater(entry!!, 0, entry!!.at))
        assertEquals(listOf(500), store.water.map { it.ml })
        assertTrue(v.editWater(entry!!, 400, clock.instant().plusSeconds(7200)))
        assertEquals(clock.instant(), store.water.single().at)
    }

    @Test fun waterHealthConnectRefusalIsTrackedAndRetriedOnRefresh() {
        health.failWater = true
        val v = vm()
        v.refresh()
        v.logWater(250)
        assertEquals(1, v.unsyncedWater.value.size)
        health.failWater = false
        v.syncNow()
        assertTrue(v.unsyncedWater.value.isEmpty())
        assertFalse(v.syncing.value)
    }

    @Test fun enableWindDownReminderTurnsItOnAndClearsMute() {
        store.profile = Profile(40, true, 75.0, windDownReminder = false, nudgesOff = setOf("WIND_DOWN", "PEAK"))
        val v = vm()
        v.refresh()
        assertTrue(v.enableWindDownReminder())
        assertTrue(store.profile!!.windDownReminder)
        assertEquals(setOf("PEAK"), store.profile!!.nudgesOff)
    }

    @Test fun logWaterTwiceAddsBoth() {
        val v = vm()
        v.logWater(250); v.logWater(250)
        assertEquals(2, store.water.size)
    }

    @Test fun removeWaterUndoesStoreModelAndHealthConnect() {
        val v = vm()
        v.refresh()
        var entry: WaterEntry? = null
        v.logWater(500) { entry = (it as io.github.srejitk.elio.ui.state.WaterLog.Saved).entry }
        assertTrue(v.removeWater(entry!!))
        assertTrue(store.water.isEmpty())
        assertEquals(listOf(entry), health.waterDeletes)
        assertEquals(0, v.today.value.water!!.totalMl)
    }

    // ---- a night with no recorded sleep ----

    /** The watch was worn all night and morning (a sample every 10 minutes) and synced at 10:00; Zepp has no sleep. */
    private fun wornAndSyncedWithNoSleep() {
        val midnight = date.atStartOfDay(zone).toInstant()
        health.hr = (0..64).map { HrSample(midnight.plusSeconds(it * 600L), 62) }
        health.zepp = date.atTime(10, 0).atZone(zone).toInstant()
    }

    @Test fun aSleeplessNightIsFoundOnceAndAsked() {
        wornAndSyncedWithNoSleep()
        val v = vm()
        v.refresh()
        assertEquals(listOf(MissedNight(date, 0, false)), store.missedSaves)
        assertTrue(v.model.value!!.sleepless)
        assertEquals("No sleep recorded last night", v.today.value.sleepCheck!!.title)
        v.refresh()
        assertEquals(1, store.missedSaves.size)
        assertNotNull(v.today.value.sleepCheck)
    }

    @Test fun nothingIsAskedWhenTheWatchWasNotWorn() {
        health.zepp = date.atTime(10, 0).atZone(zone).toInstant()
        val v = vm()
        v.refresh()
        assertEquals(emptyList<MissedNight>(), store.missedSaves)
        assertFalse(v.model.value!!.sleepless)
        assertNull(v.today.value.sleepCheck)
    }

    @Test fun stayedUpConfirmsTheNightAndStopsTheQuestion() {
        wornAndSyncedWithNoSleep()
        val v = vm()
        v.refresh()
        assertTrue(v.answerSleepCheck(0))
        assertEquals(MissedNight(date, 0, true), store.missed[date])
        assertNull(v.today.value.sleepCheck)
        assertEquals(0, v.model.value!!.missedNight!!.tstMin)
        // the next full read keeps the answer and does not ask again
        v.refresh()
        assertEquals(MissedNight(date, 0, true), store.missed[date])
        assertEquals(2, store.missedSaves.size)
        assertNull(v.today.value.sleepCheck)
    }

    @Test fun enteredHoursCountForThatNight() {
        wornAndSyncedWithNoSleep()
        val v = vm()
        v.refresh()
        val awakeDebt = v.model.value!!.debtH
        assertTrue(v.answerSleepCheck(330))
        assertEquals(MissedNight(date, 330, true), store.missed[date])
        val m = v.model.value!!
        assertEquals(330, m.missedNight!!.tstMin)
        assertTrue(m.debtH < awakeDebt)
        assertNull(v.today.value.sleepCheck)
        // never more than 10 h
        assertTrue(v.answerSleepCheck(9999))
        assertEquals(600, store.missed[date]!!.asleepMin)
    }

    @Test fun answeringWithNoSuchNightOrABrokenStoreChangesNothing() {
        val v = vm()
        v.refresh()
        assertFalse(v.answerSleepCheck(0))
        assertEquals(emptyList<MissedNight>(), store.missedSaves)
        wornAndSyncedWithNoSleep()
        val w = vm()
        w.refresh()
        store.missedSaveFails = true
        assertFalse(w.answerSleepCheck(0))
        assertNotNull(w.error.value)
        assertEquals(MissedNight(date, 0, false), store.missed[date])
    }
}
