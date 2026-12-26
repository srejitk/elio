package io.github.srejitk.elio.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

/** Shared scaffold: top bar with Settings gear, swipeable tabs, error snackbar, loading/error views. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScaffoldNavTest {
    @get:Rule val rule = createComposeRule()

    private val zone = ZoneId.of("UTC")
    private val clock = Clock.fixed(LocalDate.of(2026, 10, 22).atTime(10, 40).atZone(zone).toInstant(), zone)

    private class FakeHealth(var fail: String? = null) : HealthSource {
        var calls = 0
        override suspend fun available(): Boolean { calls++; fail?.let { throw IllegalStateException(it) }; return true }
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
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = emptyList<ActivitySession>()
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    private val health = FakeHealth()

    private fun vm(): MainViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        return MainViewModel(AppContainer(FakeStore(Profile(40, true, 75.0)), health, clock, scope), {}, scope)
    }

    private fun launch(v: MainViewModel, refresh: Boolean = true) {
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        if (refresh) v.refresh()
        rule.waitForIdle()
    }

    private fun selected(label: String) = rule.onNode(isSelected() and hasText(label)).assertIsDisplayed()

    @Test fun swipingThePagerMovesTheNavBar() {
        launch(vm())
        selected("Now")
        rule.onNodeWithTag("pager").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        selected("Trends")
        rule.onNodeWithTag("pager").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        selected("You")
        rule.onNodeWithTag("pager").performTouchInput { swipeRight() }
        rule.waitForIdle()
        selected("Trends")
        rule.onNodeWithTag("pager").performTouchInput { swipeRight() }
        rule.waitForIdle()
        selected("Now")
    }

    @Test fun navBarTapMovesThePager() {
        launch(vm())
        rule.onNodeWithTag("navTab_Trends").performClick()
        rule.waitForIdle()
        selected("Trends")
        rule.onNodeWithTag("navTab_You").performClick()
        rule.waitForIdle()
        selected("You")
        rule.onNodeWithTag("you_settings").assertExists()
        rule.onNodeWithTag("navTab_Now").performClick()
        rule.waitForIdle()
        selected("Now")
    }

    @Test fun nowSettingsButtonOpensYouAndAllSettingsComesBackToYou() {
        launch(vm())
        rule.onNodeWithContentDescription("Settings, in You").assertIsDisplayed().performClick()
        rule.waitForIdle()
        selected("You")
        rule.onNodeWithTag("you_settings").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("navBar").assertDoesNotExist()
        rule.onNodeWithText("Settings").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        selected("You")
    }

    @Test fun failedRefreshShowsPlainSnackbarWithRetryThatRefreshesAgain() {
        health.fail = "java.io.IOException: boom at com.x.Y.z(Y.kt:12)"
        val v = vm()
        launch(v)
        rule.onNodeWithText("Something went wrong. Try again.").assertIsDisplayed()
        assertNull("error is cleared once shown", v.error.value)
        val before = health.calls
        rule.onNode(hasText("Retry") and hasAnyAncestor(hasTestTag("snackbarHost"))).performClick()
        rule.waitForIdle()
        assertEquals(before + 1, health.calls)
    }

    @Test fun retrySucceedingClearsTheFailureViews() {
        health.fail = "boom"
        val v = vm()
        launch(v)
        rule.onNodeWithTag("errorState").assertIsDisplayed()
        health.fail = null
        rule.onAllNodesWithText("Retry")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("errorState").assertDoesNotExist()
    }

    @Test fun nullModelShowsLoadingOnTrendsAndYouThenContent() {
        val v = vm()
        launch(v, refresh = false)
        rule.onNodeWithTag("skeleton").assertIsDisplayed()
        rule.onNodeWithTag("navTab_Trends").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("loadingView").assertIsDisplayed()
        rule.onNodeWithTag("navTab_You").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("loadingView").assertIsDisplayed()
        v.refresh()
        rule.waitForIdle()
        rule.onNodeWithTag("loadingView").assertDoesNotExist()
    }

    @Test fun failedRefreshWithNoModelShowsErrorOnEachTab() {
        health.fail = "boom"
        launch(vm())
        for (tab in listOf("Now", "Trends", "You")) {
            rule.onNodeWithTag("navTab_$tab").performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("errorState").assertIsDisplayed()
        }
    }
}
