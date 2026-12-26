package io.github.srejitk.elio.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.state.ReviewState
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NavReviewTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val zone = ZoneId.of("UTC")
    private val clock = Clock.fixed(LocalDate.of(2026, 10, 22).atTime(22, 0).atZone(zone).toInstant(), zone)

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

    private var loads = 0

    private fun vm(profile: Profile?, store: FakeStore = FakeStore(profile)): MainViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val v = MainViewModel(AppContainer(store, FakeHealth(), clock, scope), {}, scope)
        v.momentsFn = { _, _, _, _, _ -> loads++; emptyList() }
        v.reviewFn = { _, _, _, _, _ -> ReviewState(null, emptyList(), 0, "No moments yet today.") }
        return v
    }

    @Test fun review_route_renders() {
        val v = vm(Profile(40, true, 75.0))
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "review")) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Nothing to label yet").assertIsDisplayed() }.isSuccess }
    }

    @Test fun pending_route_navigates_after_model() {
        val v = vm(Profile(40, true, 75.0))
        var consumed = 0
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "review", consumeRoute = { consumed++ })) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Nothing to label yet").assertIsDisplayed() }.isSuccess }
        assertEquals(1, consumed)
    }

    @Test fun unknown_route_is_ignored() {
        val v = vm(Profile(40, true, 75.0))
        var consumed = 0
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "nope", consumeRoute = { consumed++ })) } }
        rule.waitForIdle()
        rule.onNodeWithText("Nothing to label yet").assertDoesNotExist()
        assertTrue(consumed >= 1)
    }

    @Test fun session_route_opens_the_running_session() {
        val store = FakeStore(Profile(40, true, 75.0))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val container = AppContainer(store, FakeHealth(), clock, scope)
        val v = MainViewModel(container, {}, scope)
        var consumed = 0
        v.refresh()
        container.session.start(Activity.TABLE_TENNIS, HrParams(60.0, 190.0, true))
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "session", consumeRoute = { consumed++ })) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithTag("liveHero").assertIsDisplayed() }.isSuccess }
        assertEquals(1, consumed)
    }

    @Test fun session_route_without_a_session_stays_home() {
        val v = vm(Profile(40, true, 75.0))
        var consumed = 0
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "session", consumeRoute = { consumed++ })) } }
        rule.waitUntil(5000) { consumed >= 1 }
        rule.onNodeWithTag("liveHero").assertDoesNotExist()
    }

    @Test fun pending_route_ignored_in_first_run() {
        val v = vm(null)
        var consumed = 0
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "review", consumeRoute = { consumed++ })) } }
        rule.waitForIdle()
        rule.onNodeWithText("Get started").assertIsDisplayed()
        rule.onNodeWithText("Nothing to label yet").assertDoesNotExist()
    }

    @Test fun on_resume_reloads_review() {
        val v = vm(Profile(40, true, 75.0))
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "review")) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Nothing to label yet").assertIsDisplayed() }.isSuccess }
        val before = loads
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitUntil(5000) { loads > before }
    }

    @Test fun review_loads_once_after_model_arrives() {
        val v = vm(Profile(40, true, 75.0))
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "review")) } }
        rule.waitForIdle()
        assertEquals(0, loads)
        v.refresh()
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Nothing to label yet").assertIsDisplayed() }.isSuccess }
        rule.waitForIdle()
        assertEquals(1, loads)
    }

    @Test fun settings_evening_review_switch() {
        val store = FakeStore(Profile(40, true, 75.0, windDownReminder = true))
        val v = vm(store.profile, store)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh()
        rule.waitForIdle()
        rule.onNodeWithTag("navTab_You").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("you_settings").performScrollTo().performClick()
        rule.onNodeWithTag("row_eveningReview").performScrollTo().assertIsDisplayed()
        rule.onNode(androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("row_eveningReview")) and androidx.compose.ui.test.hasClickAction()).performClick()
        rule.waitForIdle()
        assertFalse(store.profile!!.eveningReview)
    }

    @Test fun settings_evening_review_hidden_when_reminder_off() {
        val store = FakeStore(Profile(40, true, 75.0, windDownReminder = false))
        val v = vm(store.profile, store)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh()
        rule.waitForIdle()
        rule.onNodeWithTag("navTab_You").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("you_settings").performScrollTo().performClick()
        rule.onNodeWithTag("row_eveningReview").assertDoesNotExist()
    }

    @Test fun weeklyNotificationOpensYourWeek() {
        val v = vm(Profile(40, true, 75.0))
        var consumed = 0
        v.refresh()
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = "week", consumeRoute = { consumed++ })) } }
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Every night, in detail").assertIsDisplayed() }.isSuccess }
        assertEquals(1, consumed)
    }

    @Test fun weeklyNotificationFromAnotherScreenOpensYourWeek() {
        val v = vm(Profile(40, true, 75.0))
        v.refresh()
        var route by androidx.compose.runtime.mutableStateOf<String?>(null)
        rule.setContent { ElioTheme(false) { ElioNavHost(v, HostEnv(pendingRoute = route, consumeRoute = { route = null })) } }
        route = "review"
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Nothing to label yet").assertIsDisplayed() }.isSuccess }
        route = "week"
        rule.waitUntil(5000) { runCatching { rule.onNodeWithText("Every night, in detail").assertIsDisplayed() }.isSuccess }
        rule.onNodeWithText("Nothing to label yet").assertDoesNotExist()
    }
}
