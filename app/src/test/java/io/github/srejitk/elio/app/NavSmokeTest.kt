package io.github.srejitk.elio.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "+w390dp-h844dp-xhdpi")
class NavSmokeTest {
    @get:Rule val rule = createComposeRule()

    private val zone = ZoneId.of("UTC")
    private val clock = Clock.fixed(LocalDate.of(2026, 10, 22).atTime(10, 40).atZone(zone).toInstant(), zone)

    private class FakeHealth : HealthSource {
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
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class FakeStore(var profile: Profile?) : Store {
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p }
        val doses = mutableListOf<CaffeineDose>()
        override fun doses(from: Instant) = doses.toList()
        override fun addDose(d: CaffeineDose) { doses += d }
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        val all = mutableListOf<ActivitySession>()
        override fun sessions(from: Instant) = all.toList()
        override fun upsertSession(s: ActivitySession) { all.removeAll { it.id == s.id }; all += s }
        override fun deleteSession(id: String) { all.removeAll { it.id == id } }
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    private fun vm(profile: Profile?, store: FakeStore = FakeStore(profile)): MainViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        return MainViewModel(AppContainer(store, FakeHealth(), clock, scope), {}, scope)
    }

    @Test fun startsInFirstRunWithoutProfile() {
        val v = vm(null)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        rule.onNodeWithText("Get started").assertIsDisplayed()
    }

    @Test fun firstRunStepSurvivesARestoreAndBackGoesAStepBack() {
        val v = vm(null)
        val tester = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        tester.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(granted = HealthConnectSource.REQUIRED)) } }
        rule.onNodeWithText("Get started").performClick()
        rule.onNodeWithText("Continue").performClick()
        rule.onNodeWithText("Three things about you.").assertIsDisplayed()
        tester.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Three things about you.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Continue").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Get started").assertIsDisplayed()
    }

    @Test fun firstRunWaitsForTheHealthConnectAnswer() {
        val v = vm(null)
        var env by androidx.compose.runtime.mutableStateOf(HostEnv())
        var asked = 0
        env = HostEnv(requestHc = { asked++ })
        rule.setContent { ElioTheme(false) { ElioNavHost(v, env) } }
        rule.onNodeWithText("Get started").performClick()
        rule.onNodeWithText("Allow Health Connect").performClick()
        assertEquals(1, asked)
        // no answer yet: still on the Health Connect step
        rule.onNodeWithText("Allow Health Connect").assertIsDisplayed()
        // denied: says so and stays
        env = env.copyWith(hcAnswers = 1)
        rule.waitForIdle()
        rule.onNodeWithText("Elio wasn\u2019t allowed in", substring = true).assertExists()
        rule.onNodeWithText("Try again").performClick()
        // allowed: moves on to the profile by itself
        env = env.copyWith(hcAnswers = 2, granted = HealthConnectSource.REQUIRED)
        rule.waitForIdle()
        rule.onNodeWithText("Three things about you.").assertIsDisplayed()
    }

    @Test fun finishingFirstRunAsksForNotifications() {
        val v = vm(null)
        var asks = 0
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(granted = HealthConnectSource.REQUIRED, askNotifications = { asks++ })) } }
        rule.onNodeWithText("Get started").performClick()
        rule.onNodeWithText("Continue").performClick()
        val fields = rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction())
        fields.onFirst().performTextReplacement("34")
        fields[1].performTextReplacement("72")
        rule.onNode(hasText("Male") and hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.onNodeWithText("Continue").performClick()
        rule.onNodeWithText("Looks right").performClick()
        rule.onNodeWithText("Open Now").performClick()
        rule.waitForIdle()
        assertEquals(1, asks)
    }

    @Test fun turningANudgeOnIsWhatAsks() {
        val p = Profile(34, true, 72.0)
        assertTrue(turnsNudgesOn(p.copy(nudgesOff = setOf("HYDRATE")), p))
        assertTrue(turnsNudgesOn(p.copy(windDownReminder = false), p))
        org.junit.Assert.assertFalse(turnsNudgesOn(p, p.copy(nudgesOff = setOf("HYDRATE"))))
        org.junit.Assert.assertFalse(turnsNudgesOn(null, p))
    }

    private fun HostEnv.copyWith(hcAnswers: Int, granted: Set<String> = this.granted) =
        HostEnv(granted, mindfulness, requestHc, openZepp, openHealthConnect, beforeStart, scheduleNap, hc, hcAnswers, askNotifications)

    @Test fun settingsBackupRowsReportWhatHappened() {
        val v = vm(Profile(40, true, 75.0))
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(exportData = { done -> done("Backup saved. Keep it somewhere off this phone.") })) } }
        v.refresh()
        rule.waitForIdle()
        rule.onNodeWithTag("navTab_You").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("you_settings").performScrollTo().performClick()
        rule.onNodeWithTag("row_export").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Backup saved. Keep it somewhere off this phone.").assertExists()
        // no import offered: its row stays hidden
        rule.onNodeWithTag("row_import").assertDoesNotExist()
    }

    @Test fun bottomNavSwitchesTabs() {
        val v = vm(Profile(40, true, 75.0))
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh()
        rule.waitForIdle()
        rule.onNode(isSelected() and hasText("Now")).assertIsDisplayed()
        rule.onNode(hasText("Trends") and !isSelected()).performClick()
        rule.waitForIdle()
        rule.onNode(isSelected() and hasText("Trends")).assertIsDisplayed()
        rule.onNodeWithTag("navTab_You").performClick()
        rule.waitForIdle()
        rule.onNode(hasTestTag("navTab_You") and isSelected()).assertIsDisplayed()
    }

    /** The sheet's Time row opens a clock dialog; dial 09:40 (an hour before the test clock's 10:40). */
    private fun setSheetTimeToOneHourAgo() {
        // the clock is Material's own and speaks the phone's language, so its labels come from there
        val words = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val nine = words.getString(androidx.compose.material3.R.string.m3c_time_picker_hour_24h_suffix, 9)
        val forty = words.getString(androidx.compose.material3.R.string.m3c_time_picker_minute_suffix, 40)
        rule.onNode(hasText("Time") and hasAnyAncestor(isDialog())).performClick()
        rule.waitForIdle()
        // the 24 h dial draws the inner ring's 21 over the outer 9; tap the outer 9 at its left edge
        rule.onNodeWithContentDescription(nine).performTouchInput { click(androidx.compose.ui.geometry.Offset(4f, center.y)) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription(forty).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Set").performClick()
        rule.waitForIdle()
    }

    @Test fun logCoffeeFromTodayAnHourAgo() {
        val store = FakeStore(Profile(40, true, 75.0))
        val v = vm(null, store)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh()
        rule.waitForIdle()
        rule.onNodeWithText("Log").performScrollTo().performClick()
        rule.waitForIdle()
        setSheetTimeToOneHourAgo()
        rule.onAllNodes(hasText("Log ", substring = true) and hasClickAction() and hasAnyAncestor(isDialog()))[0].performClick()
        rule.waitForIdle()
        assertEquals(listOf(clock.instant().minusSeconds(3600)), store.doses.map { it.at })
    }

    /** The hold-to-end pill ends at once for a TalkBack click, the same action its 900 ms hold runs. */
    private fun endSession() {
        rule.onNodeWithContentDescription("Hold to end session").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    }

    @Test fun endShowsUndoThenAfter() {
        val v = vm(Profile(40, true, 75.0))
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh()
        rule.waitForIdle()
        v.startSession(Activity.WALK)
        rule.waitForIdle()
        rule.onNodeWithText("Back to session").performScrollTo().performClick()
        rule.waitForIdle()
        // The bar drains across the whole undo window; drive the clock by hand so idling cannot skip the toast.
        rule.mainClock.autoAdvance = false
        endSession()
        rule.mainClock.advanceTimeBy(1_000)
        // the After screen's toast: "Undo \u00b7 N" counting down from 5
        rule.onNodeWithText("Undo", substring = true).assertIsDisplayed()
        rule.mainClock.advanceTimeBy(5_200)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("Undo", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Hold to end session").assertDoesNotExist()
    }

    @Test fun discardLiveSessionReturnsToTodayWithoutSaving() {
        val store = FakeStore(Profile(40, true, 75.0))
        val v = vm(null, store)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh()
        rule.waitForIdle()
        v.startSession(Activity.WALK)
        rule.waitForIdle()
        rule.onNodeWithText("Back to session").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("More: discard session").performClick()
        rule.onNodeWithText("Discard session").performClick()
        rule.waitForIdle()
        assertNull(v.live.value)
        assertTrue(store.all.isEmpty())
        rule.onNodeWithText("Back to session").assertDoesNotExist()
        rule.onNode(isSelected() and hasText("Now")).assertIsDisplayed()
    }

    @Test fun deleteFromSummaryRemovesSession() {
        val store = FakeStore(Profile(40, true, 75.0))
        val v = vm(null, store)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh()
        rule.waitForIdle()
        v.startSession(Activity.WALK)
        rule.waitForIdle()
        rule.onNodeWithText("Back to session").performScrollTo().performClick()
        rule.waitForIdle()
        endSession()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(5_200)
        rule.waitForIdle()
        rule.onNodeWithText("Delete session").performScrollTo().performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        assertTrue(store.all.isEmpty())
        rule.onNode(isSelected() and hasText("Now")).assertIsDisplayed()
    }

    /** A VM whose Today comes from the cache, so it shows content while the day model is still null. */
    private fun cachedVm(store: FakeStore): MainViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val warm = MainViewModel(AppContainer(store, FakeHealth(), clock, scope), {}, scope).also { it.refresh() }
        val cache = object : TodayCache {
            override fun load() = CachedToday(LocalDate.of(2026, 10, 22), warm.today.value)
        }
        return MainViewModel(AppContainer(store, FakeHealth(), clock, scope, todayCache = cache), {}, scope)
    }

    @Test fun cachedTodayActionsWorkAndDetailsShowLoadingUntilTheModelArrives() {
        val store = FakeStore(Profile(40, true, 75.0))
        val v = cachedVm(store)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        rule.onNodeWithTag("skeleton").assertDoesNotExist()
        // Log coffee works before the model: the dose is kept
        rule.onNodeWithText("Log").performScrollTo().performClick()
        rule.waitForIdle()
        setSheetTimeToOneHourAgo()
        rule.onAllNodes(hasText("Log ", substring = true) and hasClickAction() and hasAnyAncestor(isDialog()))[0].performClick()
        rule.waitForIdle()
        assertEquals(1, store.doses.size)
        // the refresh then replaces the cached Today in place
        v.refresh()
        rule.waitForIdle()
        rule.onNodeWithTag("loadingView").assertDoesNotExist()
    }

    @Test fun detailRoutesShowLoadingBeforeTheModel() {
        val v = cachedVm(FakeStore(Profile(40, true, 75.0)))
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        rule.onNode(hasText("Trends") and !isSelected()).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("loadingView").assertIsDisplayed()
        v.refresh()
        rule.waitForIdle()
        rule.onNodeWithTag("loadingView").assertDoesNotExist()
        rule.onNode(isSelected() and hasText("Trends")).assertIsDisplayed()
    }
}
