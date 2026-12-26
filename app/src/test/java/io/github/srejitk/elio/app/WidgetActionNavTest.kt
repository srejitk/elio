package io.github.srejitk.elio.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.widget.PendingWidgetAction
import io.github.srejitk.elio.widget.WidgetAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetActionNavTest {
    @get:Rule val rule = createComposeRule()

    @After fun reset() = PendingWidgetAction.clear()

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
        val all = mutableListOf<ActivitySession>()
        override fun sessions(from: Instant) = all.toList()
        override fun upsertSession(s: ActivitySession) { all.removeAll { it.id == s.id }; all += s }
        override fun deleteSession(id: String) { all.removeAll { it.id == id } }
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    private val store = FakeStore(Profile(40, true, 75.0))
    private fun vm(profile: Profile? = store.profile): MainViewModel {
        store.profile = profile
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        return MainViewModel(AppContainer(store, FakeHealth(), clock, scope), {}, scope)
    }

    private fun tap(a: WidgetAction, ageMs: Long = 0) {
        PendingWidgetAction.set(a, System.currentTimeMillis() - ageMs)
        rule.waitForIdle()
    }

    @Test fun coffeeTapOpensTheLogSheet() {
        val v = vm()
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        tap(WidgetAction.Coffee)
        rule.onNodeWithText("Espresso").assertIsDisplayed()
        assertNull(PendingWidgetAction.pending.value)
    }

    @Test fun startTapStartsThatSession() {
        val v = vm()
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        tap(WidgetAction.Start(Activity.WALK))
        assertEquals(listOf(Activity.WALK), store.all.map { it.activity })
    }

    @Test fun startTapWhileASessionRunsDoesNotReplaceIt() {
        val v = vm()
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        v.startSession(Activity.RUN)
        tap(WidgetAction.Start(Activity.WALK))
        assertEquals(listOf(Activity.RUN), store.all.map { it.activity })
    }

    @Test fun startTapInTheUndoWindowAfterEndStartsANewSession() {
        val v = vm()
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        v.startSession(Activity.RUN)
        v.endSession()
        tap(WidgetAction.Start(Activity.WALK))
        assertEquals(setOf(Activity.RUN, Activity.WALK), store.all.map { it.activity }.toSet())
    }

    @Test fun tapDuringFirstRunIsDropped() {
        val v = vm(null)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        tap(WidgetAction.Start(Activity.WALK))
        assertTrue(store.all.isEmpty())
        assertNull(PendingWidgetAction.pending.value)
    }

    @Test fun staleTapIsDropped() {
        val v = vm()
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        tap(WidgetAction.Start(Activity.WALK), ageMs = PendingWidgetAction.MAX_AGE_MS + 1)
        assertTrue(store.all.isEmpty())
    }

    @Test fun tapBeforeTheModelLoadsStillStartsTheSession() {
        val v = vm()
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        tap(WidgetAction.Start(Activity.WALK))
        assertEquals(listOf(Activity.WALK), store.all.map { it.activity })
    }
}
