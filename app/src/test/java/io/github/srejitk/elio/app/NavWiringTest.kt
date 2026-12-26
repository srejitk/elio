package io.github.srejitk.elio.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

/** Navigation: Your week, Details, A past day, First run. Real producers, fake health. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NavWiringTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 10, 22)
    private val clock = Clock.fixed(today.atTime(10, 40).atZone(zone).toInstant(), zone)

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

    private fun vm(profile: Profile?, store: FakeStore = FakeStore(profile)): MainViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        return MainViewModel(AppContainer(store, FakeHealth(), clock, scope), {}, scope)
    }

    @Test fun yourWeekCloseToToday() {
        val v = vm(Profile(40, true, 75.0))
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "week")) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithContentDescription("Close, back to Now").assertIsDisplayed() }.isSuccess }
        rule.onNodeWithContentDescription("Close, back to Now").performClick()
        rule.waitUntil(5000) { runCatching { rule.onNodeWithTag("navBar").assertIsDisplayed() }.isSuccess }
    }

    @Test fun detailsInitialMetric() {
        val v = vm(Profile(40, true, 75.0))
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "week")) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Every night, in detail").assertIsDisplayed() }.isSuccess }
        rule.onNodeWithText("Every night, in detail").performClick()
        // opens Details on Sleep; its chips are in-screen state
        rule.waitUntil(5000) { rule.onAllNodesWithText("HRV").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Heart rate variability").assertDoesNotExist()
        rule.onNodeWithText("HRV").performClick()
        rule.onNodeWithText("Heart rate variability").assertIsDisplayed()
    }

    @Test fun dayTodayTile() {
        val v = vm(Profile(40, true, 75.0))
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "day/${today.minusDays(2)}")) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithTag("tile-$today").assertIsDisplayed() }.isSuccess }
        rule.onNodeWithTag("tile-$today").performClick()
        rule.waitUntil(5000) { runCatching { rule.onNodeWithTag("navBar").assertIsDisplayed() }.isSuccess }
    }

    @Test fun firstRunDoneReplaces() {
        val store = FakeStore(null)
        val v = vm(null, store)
        var asks = 0
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(granted = HealthConnectSource.REQUIRED, askNotifications = { asks++ })) } }
        rule.onNodeWithText("Get started").performClick()
        rule.onNodeWithText("Continue").performClick()
        val fields = rule.onAllNodes(hasSetTextAction())
        fields.onFirst().performTextReplacement("34")
        fields[1].performTextReplacement("72")
        rule.onNode(hasText("Male") and hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.onNodeWithText("Continue").performClick()
        // Sleep step: nothing saved yet
        assertEquals(null, store.profile)
        rule.onNodeWithText("Looks right").performClick()
        rule.onNodeWithText("Open Now").performClick()
        rule.waitForIdle()
        assertNotNull(store.profile?.goalBed)
        assertEquals(1, asks)
        // Now replaced first run: no way back to it
        rule.onNodeWithText("Get started").assertDoesNotExist()
        rule.onNodeWithText("Open Now").assertDoesNotExist()
    }
}

class DayRouteGuardTest {
    @org.junit.Test fun onlyRealDatesAreDayRoutes() {
        org.junit.Assert.assertTrue(isDayRoute("day/2026-12-14"))
        org.junit.Assert.assertFalse(isDayRoute("day/garbage"))
        org.junit.Assert.assertFalse(isDayRoute("day/"))
        org.junit.Assert.assertFalse(isDayRoute("week"))
    }
}
