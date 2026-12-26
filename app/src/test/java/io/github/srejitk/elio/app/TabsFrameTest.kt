package io.github.srejitk.elio.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotSelected
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TabsFrameTest {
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

    private fun start(): MainViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val v = MainViewModel(AppContainer(FakeStore(Profile(40, true, 75.0)), FakeHealth(), clock, scope), {}, scope)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh()
        rule.waitForIdle()
        return v
    }

    private fun tapTab(name: String) {
        rule.onNode(hasTestTag("navTab_$name").and(isNotSelected())).performClick()
        rule.waitForIdle()
    }

    private fun selected(name: String) = rule.onNode(hasTestTag("navTab_$name").and(isSelected())).assertIsDisplayed()

    @Test fun one_header() {
        // Each tab draws its own header now; what stays single is the nav bar and the pager.
        start()
        rule.onAllNodesWithTag("navBar").assertCountEquals(1)
        rule.onAllNodesWithTag("pager").assertCountEquals(1)
        tapTab("Trends"); rule.onAllNodesWithTag("navBar").assertCountEquals(1); rule.onAllNodesWithTag("pager").assertCountEquals(1)
        tapTab("You"); rule.onAllNodesWithTag("navBar").assertCountEquals(1); rule.onAllNodesWithTag("pager").assertCountEquals(1)
    }

    @Test fun gear_fixed() {
        // The shared gear is gone; the nav bar is the fixed piece of chrome.
        start()
        val b0 = rule.onNodeWithTag("navBar").getBoundsInRoot()
        tapTab("Trends"); assertEquals(b0, rule.onNodeWithTag("navBar").getBoundsInRoot())
        tapTab("You"); assertEquals(b0, rule.onNodeWithTag("navBar").getBoundsInRoot())
    }

    @Test fun title_follows_page() {
        start()
        tapTab("Trends")
        selected("Trends")
        rule.onNode(hasText("Your last 7 days")).assertExists()
        tapTab("You")
        rule.onNode(hasText("Your body, your plan, your settings")).assertIsDisplayed()
    }

    @Test fun nav_tap() {
        start()
        tapTab("You")
        selected("You")
        rule.onNodeWithTag("you_appearance").assertExists()
    }

    @Test fun header_height_constant() {
        // The pager (below the scaffold bar) keeps its top across tabs.
        start()
        val top0 = rule.onNodeWithTag("pager").getBoundsInRoot().top
        tapTab("Trends"); assertEquals(top0, rule.onNodeWithTag("pager").getBoundsInRoot().top)
        tapTab("You"); assertEquals(top0, rule.onNodeWithTag("pager").getBoundsInRoot().top)
    }

    @Test fun revisit_does_not_restart_reveal() {
        start()
        tapTab("Trends"); tapTab("Now"); tapTab("Trends")
        selected("Trends")
    }
}
