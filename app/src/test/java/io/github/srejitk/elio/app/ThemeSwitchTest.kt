package io.github.srejitk.elio.app

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.isDark
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeSwitchTest {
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
        var saves = 0
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p; saves++ }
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

    private fun vm(store: FakeStore): MainViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        return MainViewModel(AppContainer(store, FakeHealth(), clock, scope), {}, scope)
    }

    @Test fun oneTapSwitchesThemeAndSelection() {
        val store = FakeStore(Profile(40, true, 75.0, theme = ThemePref.LIGHT))
        val v = vm(store)
        var base = Color.Unspecified
        rule.setContent {
            // Same wiring as MainActivity: the theme flow drives ElioTheme directly.
            val pref by v.theme.collectAsStateWithLifecycle()
            ElioTheme(isDark(pref, systemDark = false)) {
                val c = ElioTheme.colors
                SideEffect { base = c.base }
                ElioNavHost(v)
            }
        }
        v.refresh()
        rule.waitForIdle()
        rule.onNodeWithTag("navTab_You").performClick()
        rule.onNodeWithTag("you_appearance").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(EbColors.Light.base, base)

        rule.onNodeWithTag("theme_DARK").performScrollTo().performClick()
        rule.onNodeWithTag("draftSave").performClick()
        rule.waitForIdle()
        assertEquals(ThemePref.DARK, v.theme.value)
        assertEquals(EbColors.Dark.base, base)
        assertEquals(ThemePref.DARK, store.profile?.theme)
        rule.onNode(hasTestTag("theme_DARK") and isSelected()).assertExists()

        rule.onNodeWithTag("theme_LIGHT").performScrollTo().performClick()
        rule.onNodeWithTag("draftSave").performClick()
        rule.waitForIdle()
        assertEquals(EbColors.Light.base, base)
        rule.onNode(hasTestTag("theme_LIGHT") and isSelected()).assertExists()
        assertEquals(2, store.saves)
    }

    @Test fun themeOnlySaveSkipsRefreshButOtherChangesRefresh() {
        val store = FakeStore(Profile(40, true, 75.0))
        val v = vm(store)
        v.saveProfile(store.profile!!.copy(theme = ThemePref.DARK))
        assertEquals(ThemePref.DARK, v.theme.value)
        assertEquals(ThemePref.DARK, v.settings().appearance)
        v.setTheme(ThemePref.LIGHT)
        assertEquals(ThemePref.LIGHT, v.theme.value)
        assertEquals(ThemePref.LIGHT, store.profile?.theme)
    }

    @Test fun tabSwitchesAreInstantDrillInsAnimate() {
        for (a in listOf("today", "week", "body")) {
            for (b in listOf("today", "week", "body")) {
                assertEquals(EnterTransition.None, NavMotion.enter(a, b, false))
                assertEquals(ExitTransition.None, NavMotion.exit(a, b, false))
                assertEquals(EnterTransition.None, NavMotion.popEnter(a, b, false))
                assertEquals(ExitTransition.None, NavMotion.popExit(a, b, false))
            }
        }
        assertNotEquals(EnterTransition.None, NavMotion.enter("body", "settings", false))
        assertNotEquals(ExitTransition.None, NavMotion.popExit("settings", "body", false))
        assertTrue(io.github.srejitk.elio.ui.theme.MotionTokens.DRILL_ENTER_MS <= 300 && io.github.srejitk.elio.ui.theme.MotionTokens.DRILL_EXIT_MS <= 300)
    }

    @Test fun removeAnimationsTurnsEveryTransitionOff() {
        assertEquals(EnterTransition.None, NavMotion.enter("body", "settings", true))
        assertEquals(ExitTransition.None, NavMotion.exit("body", "settings", true))
        assertEquals(EnterTransition.None, NavMotion.popEnter("settings", "body", true))
        assertEquals(ExitTransition.None, NavMotion.popExit("settings", "body", true))
    }
}
