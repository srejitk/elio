package io.github.srejitk.elio.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.screens.detail.RegularityScreen
import io.github.srejitk.elio.ui.screens.detail.SeriesDetailScreen
import io.github.srejitk.elio.ui.screens.detail.StagesScreen
import io.github.srejitk.elio.ui.screens.energy.EnergyScreen
import io.github.srejitk.elio.ui.screens.sleep.SleepScreen
import io.github.srejitk.elio.ui.screens.today.TodayScreen
import io.github.srejitk.elio.ui.screens.week.DayDetailScreen
import io.github.srejitk.elio.ui.screens.why.WhyScreen
import io.github.srejitk.elio.ui.screens.winddown.WindDownScreen
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.*

/**
 * The bad days seen from the screen: what a person sees when Health Connect is gone, the disk is full, the file is
 * damaged or there is simply no data yet, driven through the real nav host and view model with fakes that fail.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "+w390dp-h844dp-xhdpi")
class WorstCaseUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule val tmp = TemporaryFolder()

    private val zone = ZoneId.of("UTC")
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:40:00Z"), zone)

    private class Health : HealthSource {
        var available = true
        var failWith: Exception? = null
        var calls = 0
        override suspend fun available(): Boolean { calls++; return available }
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> { failWith?.let { throw it }; return emptyList() }
        override suspend fun heartRate(from: Instant, to: Instant) = emptyList<HrSample>()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant) = emptyList<ActivitySession>()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> = emptyMap()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class FlakyStore(var profile: Profile? = Profile(40, true, 75.0)) : Store {
        var failProfile = false
        var failDose = false
        var failSessions = false
        var failReads = false
        var profileSaves = 0
        val doses = mutableListOf<CaffeineDose>()
        override fun profile() = profile
        override fun saveProfile(p: Profile) { if (failProfile) throw java.io.IOException("disk full"); profileSaves++; profile = p }
        override fun doses(from: Instant): List<CaffeineDose> { if (failReads) throw java.io.IOException("unreadable"); return doses.toList() }
        override fun addDose(d: CaffeineDose) { if (failDose) throw java.io.IOException("disk full"); doses += d }
        override fun removeDose(d: CaffeineDose) { doses.remove(d) }
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = emptyList<ActivitySession>()
        override fun upsertSession(s: ActivitySession) { if (failSessions) throw java.io.IOException("disk full") }
        override fun deleteSession(id: String) {}
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    private val health = Health()
    private val store = FlakyStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private fun vm(s: Store = store) = MainViewModel(AppContainer(s, health, clock, scope), {}, scope)

    private fun launch(v: MainViewModel, refresh: Boolean = true) {
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        if (refresh) v.refresh()
        rule.waitForIdle()
    }

    private val inSnackbar get() = hasAnyAncestor(hasTestTag("snackbarHost"))
    private fun snackbar(text: String) = rule.onNode(hasText(text) and inSnackbar)
    private fun selected(label: String) = rule.onNode(isSelected() and hasText(label)).assertIsDisplayed()
    private fun present(text: String) =
        assertTrue("missing: $text", rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty())
    private fun pressBack() {
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }
    private fun openNudges() {
        rule.onNodeWithTag("navTab_You").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("you_settings").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("row_nudges").performScrollTo().performClick()
        rule.waitForIdle()
    }

    // ---- Health Connect unavailable or refused ----

    @Test fun permissionRevokedAfterFirstLoadShowsPlainSnackbarWithRetryAndTheAppStaysUsable() {
        val v = vm()
        launch(v)
        rule.onNodeWithTag("skeleton").assertDoesNotExist()
        health.failWith = SecurityException("android.permission.health.READ_SLEEP at com.x.Y.z(Y.kt:3)")
        v.refresh()
        rule.waitForIdle()
        snackbar("Elio can't read Health Connect. Allow it in Settings > Health Connect.").assertIsDisplayed()
        // no full-screen failure: the stale model is still on Today, and the other tabs open
        rule.onNodeWithTag("errorState").assertDoesNotExist()
        rule.onNodeWithTag("navTab_Trends").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("errorState").assertDoesNotExist()
        // Retry runs another refresh; once access is back the snackbar says nothing more
        health.failWith = null
        val before = health.calls
        rule.onNode(hasText("Retry") and inSnackbar).performClick()
        rule.waitForIdle()
        assertTrue("retry refreshed", health.calls > before)
        assertNull(v.error.value)
    }

    @Test fun coldStartOfflineShowsTodayWeekAndBodyNotASkeletonAndSaysHealthConnectIsDown() {
        health.available = false
        launch(vm())
        rule.onNodeWithTag("skeleton").assertDoesNotExist()
        snackbar("Health Connect isn't available, so Elio is using what's on this phone.").assertIsDisplayed()
        present("Last night still syncing")
        for (tab in listOf("Trends", "You")) {
            rule.onNodeWithTag("navTab_$tab").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("loadingView").assertDoesNotExist()
            rule.onNodeWithTag("errorState").assertDoesNotExist()
        }
    }

    @Test fun whenNothingCouldBeLoadedTheGearStillOpensSettings() {
        store.failReads = true
        launch(vm())
        rule.onNodeWithTag("errorState").assertIsDisplayed()
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("navBar").assertDoesNotExist()
        rule.onNodeWithTag("row_nudges").assertExists()
        pressBack()
        selected("Now")
    }

    // ---- damaged store ----

    @Test fun corruptStoreFileStartsOnFirstRunTellsThePersonAndKeepsACopy() {
        val f = File(tmp.root, "elio.json").also { it.writeText("{\"profile\": [") }
        val v = vm(JsonStore(f))
        launch(v)
        rule.onNodeWithText("Get started").assertIsDisplayed()
        snackbar("Saved data was unreadable, so Elio started fresh. The old copy is kept.").assertIsDisplayed()
        assertTrue(File(tmp.root, "elio.json.corrupt").exists())
    }

    // ---- settings drafts through the real host ----

    @Test fun saveFailureShowsCouldntSaveKeepsTheDraftAndRetrySaves() {
        launch(vm())
        openNudges()
        rule.onNodeWithTag("nudge_PEAK").performClick()
        store.failProfile = true
        rule.onNodeWithTag("draftSave").performClick(); rule.waitForIdle()
        snackbar("Couldn't save. Try again.").assertIsDisplayed()
        rule.onNodeWithTag("nudge_PEAK").assertIsOff()
        rule.onNodeWithTag("draftBar").assertIsDisplayed()
        assertEquals(0, store.profileSaves)
        store.failProfile = false
        rule.onNodeWithTag("draftSave").performClick(); rule.waitForIdle()
        snackbar("Saved").assertIsDisplayed()
        assertEquals(1, store.profileSaves)
        assertEquals(setOf("PEAK"), store.profile!!.nudgesOff)
    }

    @Test fun systemBackWithADirtyDraftAsksKeepEditingStaysAndDiscardRevertsAndLeaves() {
        launch(vm())
        openNudges()
        rule.onNodeWithTag("nudge_PEAK").performClick()
        pressBack()
        rule.onNodeWithText("Discard changes?").assertIsDisplayed()
        rule.onNode(hasText("Keep editing") and hasAnyAncestor(isDialog())).performClick(); rule.waitForIdle()
        rule.onNodeWithText("Discard changes?").assertDoesNotExist()
        rule.onNodeWithTag("nudge_PEAK").assertIsOff()
        pressBack()
        rule.onNode(hasText("Discard") and hasAnyAncestor(isDialog())).performClick(); rule.waitForIdle()
        // back on the settings list, nothing saved; reopening shows the saved value
        assertEquals(0, store.profileSaves)
        rule.onNodeWithTag("row_nudges").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("nudge_PEAK").assertIsOn()
    }

    // ---- coffee through the real host ----

    private fun logNinetyFiveNow() {
        rule.onNodeWithText("Log").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNode(hasText("Log coffee", substring = true) and hasAnyAncestor(isDialog())).performClick(); rule.waitForIdle()
    }

    @Test fun coffeeStoreFailureSaysSoAndLeavesNothingLogged() {
        launch(vm())
        store.failDose = true
        logNinetyFiveNow()
        snackbar("Couldn't save that coffee. Try again.").assertIsDisplayed()
        assertTrue(store.doses.isEmpty())
    }

    @Test fun undoOfALoggedCoffeeRemovesItEverywhere() {
        val v = vm()
        launch(v)
        logNinetyFiveNow()
        snackbar("Logged 95 mg at 10:40").assertIsDisplayed()
        assertEquals(1, store.doses.size)
        assertEquals(1, v.model.value!!.snapshot.doses.size)
        rule.onNode(hasText("Undo") and inSnackbar).performClick(); rule.waitForIdle()
        assertTrue(store.doses.isEmpty())
        assertTrue(v.model.value!!.snapshot.doses.isEmpty())
    }

    /**
     * The Now points card opens Energy from its "Energy today" bars.
     */
    private fun openEnergyFromToday() {
        rule.onNodeWithText("Energy today").performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test fun deletingAnEntryFromEnergyOffersUndoAndUndoPutsItBack() {
        val v = vm()
        launch(v)
        logNinetyFiveNow()
        openEnergyFromToday()
        // let the "Logged" snackbar go: it sits over the list and would take the tap meant for the row's delete button
        rule.mainClock.advanceTimeBy(10_000)
        rule.onNodeWithContentDescription("Remove 95 mg at 10:40").performScrollTo().performClick(); rule.waitForIdle()
        rule.mainClock.advanceTimeBy(500)
        snackbar("Removed 95 mg from 10:40").assertIsDisplayed()
        assertTrue(store.doses.isEmpty())
        assertTrue(v.model.value!!.snapshot.doses.isEmpty())
        rule.onNode(hasText("Undo") and inSnackbar).performClick(); rule.waitForIdle()
        assertEquals(1, store.doses.size)
        assertEquals(1, v.model.value!!.snapshot.doses.size)
        rule.onNodeWithContentDescription("Remove 95 mg at 10:40").assertExists()
    }

    // ---- a session that cannot start ----

    @Test fun sessionThatCannotStartStaysOnTodayWithAPlainMessage() {
        // before 10:00 with no night yet is not "not synced", so Today offers the quick starts
        val early = Clock.fixed(Instant.parse("2026-10-22T09:40:00Z"), zone)
        launch(MainViewModel(AppContainer(store, health, early, scope), {}, scope))
        store.failSessions = true
        rule.onNodeWithText("Run").performScrollTo().performClick()
        rule.onNodeWithText("Start").performClick(); rule.waitForIdle()
        snackbar("Couldn't start the session. Try again.").assertIsDisplayed()
        rule.onNodeWithTag("navBar").assertIsDisplayed()
    }

    // ---- pager and back ----

    @Test fun backFromAnotherTabGoesToTodayAndTheNavBarFollows() {
        launch(vm())
        rule.onNodeWithTag("navTab_You").performClick(); rule.waitForIdle()
        selected("You")
        pressBack()
        selected("Now")
        rule.onNodeWithTag("navTab_Trends").performClick(); rule.waitForIdle()
        pressBack()
        selected("Now")
    }

    // ---- empty data: no sleep, no sessions, no check-ins ----

    private fun emptyVm(): MainViewModel = vm().also { it.refresh() }

    @Test fun emptyToday() {
        val today = emptyVm().today.value // read once, outside composition: the screen gets a fixed state
        rule.setContent { ElioTheme(false) { TodayScreen(today, {}, {}, {}, {}, {}, {}, {}) } }
        present("Last night still syncing")
        present("Open Zepp")
    }

    @Test fun emptyWeekAndDay() {
        val v = emptyVm()
        val d = v.day(LocalDate.of(2026, 10, 21))!!
        assertEquals("No sleep recorded", d.sleepLine)
        assertTrue(d.rows.isEmpty())
    }

    @Test fun emptyDayDetailSaysNoSleepRecorded() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { DayDetailScreen(v.day(LocalDate.of(2026, 10, 21))!!, {}) } }
        present("No sleep recorded")
    }

    @Test fun emptySleepDoesNotClaimYouAreRested() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { SleepScreen(v.sleep()!!, {}, {}, {}, {}) } }
        present("No sleep recorded yet.")
        // the redesigned Sleep screen no longer draws the debt line ("No sleep data yet"); the directive above carries the honesty
        assertTrue(rule.onAllNodesWithText("Well rested", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("No sleep debt", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun emptyEnergyShowsEmptyListAndCheckInCount() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { EnergyScreen(v.energy()!!, {}, {}, {}, {}, {}) } }
        present("Nothing logged yet. Tap Log coffee when you have one.")
        present("0 of 12 check-ins")
    }

    @Test fun emptyStagesPageRenders() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { StagesScreen(v.stages()!!) {} } }
        present("No stages yet.")
    }

    @Test fun emptyRegularityPageRenders() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { RegularityScreen(v.regularity()!!) {} } }
        present("Still learning.")
        assertNull(v.regularity()!!.usualBed)
    }

    @Test fun emptyHrvPageRenders() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { SeriesDetailScreen(v.hrv()!!) {} } }
        present("No reading yet.")
    }

    @Test fun emptyWhyPageRenders() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { WhyScreen(v.why()!!, {}) {} } }
        present("No sleep data yet")
    }

    @Test fun emptyWindDownPageRenders() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { WindDownScreen(v.windDown()!!, {}, {}) } }
        present("Bed by")
    }

    @Test fun emptyVo2PageRenders() {
        val v = emptyVm()
        rule.setContent { ElioTheme(false) { SeriesDetailScreen(v.vo2()!!) {} } }
        present("No estimate yet.")
    }
}
