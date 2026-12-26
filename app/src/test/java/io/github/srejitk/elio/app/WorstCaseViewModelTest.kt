package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.session.SessionController
import io.github.srejitk.elio.ui.components.plainError
import io.github.srejitk.elio.ui.state.CoffeeLog
import io.github.srejitk.elio.ui.state.TodayMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.*

/**
 * The bad days: Health Connect gone or refused, the disk refusing writes, a damaged store, a session that cannot
 * start. Each case must leave the app usable and say what happened in plain words (never a stack trace).
 * Collaborators are fakes that fail on demand; the real JsonStore is used where the file itself is the failure.
 */
class WorstCaseViewModelTest {
    @get:Rule val tmp = TemporaryFolder()

    private val zone = ZoneId.of("UTC")
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:40:00Z"), zone)

    private class FakeHealth : HealthSource {
        var available = true
        var failWith: Exception? = null
        var failWrite = false
        override suspend fun available() = available
        override suspend fun hasAllPermissions() = true
        private fun gate() { failWith?.let { throw it } }
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> { gate(); return emptyList() }
        override suspend fun heartRate(from: Instant, to: Instant) = emptyList<HrSample>()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant) = emptyList<ActivitySession>()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> = emptyMap()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) { if (failWrite) throw IllegalStateException("denied") }
        override suspend fun writeCaffeine(d: CaffeineDose) { if (failWrite) throw SecurityException("denied") }
    }

    private class FakeStore : Store {
        var profile: Profile? = Profile(40, true, 75.0)
        var failProfile = false
        var failSessions = false
        var failPts = false
        var failOverride = false
        var failReads = false
        val doses = mutableListOf<CaffeineDose>()
        val sessions = mutableMapOf<String, ActivitySession>()
        val overrides = mutableMapOf<String, Activity>()
        override fun profile(): Profile? = profile
        override fun saveProfile(p: Profile) { if (failProfile) throw java.io.IOException("disk full"); profile = p }
        override fun doses(from: Instant): List<CaffeineDose> { if (failReads) throw java.io.IOException("read failed"); return doses.toList() }
        override fun addDose(d: CaffeineDose) { doses += d }
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = sessions.values.toList()
        override fun upsertSession(s: ActivitySession) { if (failSessions) throw java.io.IOException("disk full"); sessions[s.id] = s }
        override fun deleteSession(id: String) { if (failSessions) throw java.io.IOException("disk full"); sessions.remove(id) }
        override fun dailyPts(): Map<LocalDate, Int> = emptyMap()
        override fun saveDailyPts(date: LocalDate, pts: Int) { if (failPts) throw java.io.IOException("disk full") }
        override fun activityOverrides() = overrides.toMap()
        override fun saveActivityOverride(sessionId: String, a: Activity) { if (failOverride) throw java.io.IOException("disk full"); overrides[sessionId] = a }
    }

    private val health = FakeHealth()
    private val store = FakeStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var services = 0
    private var serviceFails = false
    private var container: AppContainer? = null
    private fun vm(s: Store = store, c: AppContainer = AppContainer(s, health, clock, scope)): MainViewModel {
        container = c
        return MainViewModel(c, { services++; if (serviceFails) throw IllegalStateException("not allowed") }, scope)
    }

    // ---- Health Connect unavailable or refused ----

    @Test fun permissionRevokedAfterFirstLoadKeepsTheModelAndSaysSoInPlainWords() {
        val v = vm()
        v.refresh()
        val before = v.model.value
        assertNotNull(before)
        health.failWith = SecurityException("android.permission.health.READ_SLEEP required for com.x.Y.z(Y.kt:3)")
        v.refresh()
        assertSame("stale data beats a blank screen", before, v.model.value)
        assertFalse("not a full-screen failure: the model exists", v.loadFailed.value)
        assertEquals(MainViewModel_HC_DENIED, v.error.value)
        assertEquals("plain words pass the snackbar filter untouched", v.error.value, plainError(v.error.value))
        // the rest of the app keeps working: a coffee still logs and shows
        var r: CoffeeLog? = null
        v.logCoffee(95) { r = it }
        assertTrue(r is CoffeeLog.Saved)
        assertEquals(1, v.energy()!!.loggedToday.size)
    }

    @Test fun permissionDeniedOnFirstLoadFallsBackToStoreOnlyWithPlainError() {
        health.failWith = SecurityException("denied")
        val v = vm()
        v.refresh()
        assertNotNull(v.model.value)
        assertFalse(v.loadFailed.value)
        assertEquals(MainViewModel_HC_DENIED, v.error.value)
        assertNotEquals(TodayMode.LOADING, v.today.value.mode)
    }

    @Test fun coldStartOfflineShowsStoreOnlyTodayAndSaysHealthConnectIsDown() {
        health.available = false
        val v = vm()
        v.refresh()
        assertNotNull(v.model.value)
        assertFalse(v.loadFailed.value)
        assertEquals(MainViewModel_HC_DOWN, v.error.value)
        assertNotEquals(TodayMode.LOADING, v.today.value.mode)
        // week and body build from nothing without throwing
        assertNotNull(v.week()); assertNotNull(v.body()); assertNotNull(v.sleep()); assertNotNull(v.energy())
    }

    @Test fun healthConnectOutageIsAnnouncedOncePerOutageNotOnEveryResume() {
        health.available = false
        val v = vm()
        v.refresh()
        assertEquals(MainViewModel_HC_DOWN, v.error.value)
        v.clearError()
        v.refresh(); v.refresh()
        assertNull("no repeat while it stays down", v.error.value)
        health.available = true
        v.refresh()
        assertNull(v.error.value)
        health.available = false
        v.refresh()
        assertEquals("a new outage is news again", MainViewModel_HC_DOWN, v.error.value)
    }

    @Test fun healthConnectGoingDownAfterFirstLoadKeepsTheModel() {
        val v = vm()
        v.refresh()
        val before = v.model.value
        health.available = false
        v.refresh()
        assertSame(before, v.model.value)
        assertEquals(MainViewModel_HC_DOWN, v.error.value)
    }

    @Test fun storeReadFailureWithNoModelIsAFullScreenFailureThatRetryClears() {
        store.failReads = true
        val v = vm()
        v.refresh()
        assertNull(v.model.value)
        assertTrue(v.loadFailed.value)
        assertNotNull(v.error.value)
        store.failReads = false
        v.refresh()
        assertNotNull(v.model.value)
        assertFalse(v.loadFailed.value)
    }

    @Test fun aFullDiskForTheDailyPointsCacheDoesNotHideToday() {
        store.failPts = true
        val v = vm()
        v.refresh()
        assertNotNull(v.model.value)
        assertFalse(v.loadFailed.value)
        assertNull(v.error.value)
    }

    // ---- store write failures ----

    @Test fun saveProfileFailureReturnsFalseAndPublishesNothing() {
        val v = vm()
        v.refresh()
        val old = v.profile.value
        store.failProfile = true
        assertFalse(v.saveProfile(Profile(41, true, 80.0)))
        assertEquals(old, v.profile.value)
        assertEquals(old, store.profile)
        store.failProfile = false
        assertTrue("the same save works once the disk does", v.saveProfile(Profile(41, true, 80.0)))
        assertEquals(41, v.profile.value!!.age)
    }

    @Test fun themeSaveFailureDoesNotCrashRevertsAndSaysSo() {
        val v = vm()
        store.failProfile = true
        v.setTheme(ThemePref.DARK)
        assertEquals(ThemePref.SYSTEM, v.theme.value)
        assertEquals("Couldn't save your theme. Try again.", v.error.value)
    }

    @Test fun logCoffeeStoreFailureLeavesNoPhantomEntry() {
        val failing = object : Store by store { override fun addDose(d: CaffeineDose) { throw java.io.IOException("disk full") } }
        val v = vm(failing)
        v.refresh()
        var r: CoffeeLog? = null
        v.logCoffee(95) { r = it }
        assertEquals(CoffeeLog.Failed("Couldn't save that coffee. Try again."), r)
        assertTrue(v.model.value!!.snapshot.doses.isEmpty())
        assertTrue(v.energy()!!.loggedToday.isEmpty())
    }

    @Test fun healthConnectWriteFailureForCaffeineSaysSavedHereButNotSynced() {
        val v = vm()
        v.refresh()
        health.failWrite = true
        var r: CoffeeLog? = null
        v.logCoffee(95) { r = it }
        val saved = r as CoffeeLog.Saved
        assertFalse(saved.synced)
        assertEquals(1, store.doses.size)
        // without a callback the same outcome reaches the snackbar (another amount, so it is not a double tap)
        v.logCoffee(65)
        assertEquals(io.github.srejitk.elio.ui.state.COFFEE_NOT_SYNCED, v.error.value)
    }

    // ---- sessions ----

    @Test fun sessionStartStoreFailureLeavesNoSessionAndSaysSo() {
        val v = vm()
        v.refresh()
        store.failSessions = true
        assertFalse(v.startSession(Activity.RUN))
        assertNull("nothing half-started", v.live.value)
        assertEquals("Couldn't start the session. Try again.", v.error.value)
        assertEquals("no service for a session that did not start", 0, services)
        store.failSessions = false
        assertTrue(v.startSession(Activity.RUN))
        assertNotNull(v.live.value)
    }

    // With a profile a session starts before the model loads (HR params come from the profile); with neither it cannot.
    @Test fun sessionStartBeforeDataLoadedAndWithoutProfileSaysStillLoading() {
        store.profile = null
        val v = vm()
        assertFalse(v.startSession(Activity.RUN))
        assertEquals("Still loading your data. Try again in a moment.", v.error.value)
    }

    @Test fun androidRefusingTheBackgroundServiceKeepsTheSessionAndTellsTheUser() {
        val v = vm()
        v.refresh()
        serviceFails = true
        assertTrue(v.startSession(Activity.WALK))
        assertNotNull(v.live.value)
        assertEquals(SessionController.BACKGROUND_BLOCKED, v.error.value)
    }

    @Test fun controllerProblemsReachTheErrorSnackbar() {
        val v = vm()
        v.refresh()
        v.startSession(Activity.RUN)
        // what the service does when Bluetooth is off
        container!!.session.report("Bluetooth is off. Turn it on to see your heart rate.")
        assertEquals("Bluetooth is off. Turn it on to see your heart rate.", v.error.value)
    }

    @Test fun discardAndDeleteSurviveAStoreThatRefuses() {
        val v = vm()
        v.refresh()
        v.startSession(Activity.RUN)
        store.failSessions = true
        v.discardSession()
        assertNull("the live session still stops", v.live.value)
        assertEquals("Couldn't remove that session. Try again.", v.error.value)
        v.clearError()
        v.deleteSession("whatever")
        assertEquals("Couldn't remove that session. Try again.", v.error.value)
    }

    @Test fun changeActivityStoreFailureSaysSoAndChangesNothing() {
        val other = ActivitySession("z1", Activity.OTHER, Instant.parse("2026-10-22T08:00:00Z"), Instant.parse("2026-10-22T08:30:00Z"), Source.ZEPP, 0)
        val h = object : HealthSource by health { override suspend fun exercise(from: Instant, to: Instant) = listOf(other) }
        val v = vm(c = AppContainer(store, h, clock, scope))
        v.refresh()
        store.failOverride = true
        v.changeActivity("z1", Activity.RUN)
        assertEquals("Couldn't save that change. Try again.", v.error.value)
        assertTrue(store.overrides.isEmpty())
    }

    @Test fun reportShowsAnActivityOnlyFailure() {
        val v = vm()
        v.report("Couldn't open Zepp. Install it from Google Play.")
        assertEquals("Couldn't open Zepp. Install it from Google Play.", v.error.value)
    }

    // ---- dose across midnight ----

    @Test fun doseLoggedAt2330YesterdayAt0100LandsOnYesterdayAndOlderThanADayClampsToTheDayStart() {
        val late = Clock.fixed(Instant.parse("2026-10-23T01:00:00Z"), zone)
        val v = vm(c = AppContainer(store, health, late, scope))
        v.refresh()
        assertEquals("the day has not rolled yet", LocalDate.of(2026, 10, 22), v.model.value!!.snapshot.date)
        v.logCoffee(95, Instant.parse("2026-10-22T23:30:00Z"))
        assertEquals(listOf(Instant.parse("2026-10-22T23:30:00Z")), store.doses.map { it.at })
        // a future time is clamped to now, a time over 24 h ago to the start of the logical day
        v.logCoffee(65, Instant.parse("2026-10-23T05:00:00Z"))
        v.logCoffee(45, Instant.parse("2026-10-21T00:30:00Z"))
        assertEquals(
            listOf("2026-10-22T23:30:00Z", "2026-10-23T01:00:00Z", "2026-10-22T00:00:00Z").map(Instant::parse),
            store.doses.map { it.at },
        )
    }

    // ---- damaged store ----

    @Test fun corruptStoreFileStartsFreshKeepsACopyAndSaysSo() {
        val f = File(tmp.root, "elio.json").also { it.writeText("{\"profile\": 12, nonsense") }
        val real = JsonStore(f)
        val v = vm(real)
        assertTrue("looks like a first run, not a crash", v.needsFirstRun.value)
        v.refresh()
        assertNull(v.model.value)
        assertEquals("{\"profile\": 12, nonsense", File(tmp.root, "elio.json.corrupt").readText())
        // the person hears it at once, on the first-run screen, not only after setting up again
        assertEquals("Saved data was unreadable, so Elio started fresh. The old copy is kept.", v.error.value)
        assertEquals(v.error.value, plainError(v.error.value))
        v.clearError()
        assertTrue(v.saveProfile(Profile(30, true, 70.0)))
        assertNotNull(v.model.value)
        assertNull("said once", v.error.value)
    }

    @Test fun aHealthyStoreSaysNothingAtStart() {
        val v = vm()
        v.refresh()
        assertNull(v.error.value)
    }

    private companion object {
        const val MainViewModel_HC_DENIED = "Elio can't read Health Connect. Allow it in Settings > Health Connect."
        const val MainViewModel_HC_DOWN = "Health Connect isn't available, so Elio is using what's on this phone."
    }
}
