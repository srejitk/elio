package io.github.srejitk.elio.ui.screens.today

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.state.SleepCheckUi
import io.github.srejitk.elio.ui.state.TodayMode
import io.github.srejitk.elio.ui.state.TodayState
import io.github.srejitk.elio.ui.state.Tone
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SleepCheckCardTest {
    @get:Rule val rule = createComposeRule()

    private val check = SleepCheckUi("No sleep recorded last night", "Elio is treating it as a night awake.")

    private fun state(sleepCheck: SleepCheckUi?, mode: TodayMode = TodayMode.NORMAL) =
        TodayState(mode, "Wednesday 21 Oct · no sleep recorded", "Take it easy", 840, 900, Tone.NORMAL,
            listOf(Segment(Activity.WALK, 60, false), Segment(null, 280, true)), emptyList(), "Keep the rest of today easy",
            listOf(Activity.WALK), null, 7, null, sleepCheck = sleepCheck)

    private fun showToday(s: TodayState, onStayedUp: () -> Unit = {}, onSlept: (Int) -> Unit = {}) =
        rule.setContent { ElioTheme(false) { TodayScreen(s, {}, {}, {}, {}, {}, {}, {}, onStayedUp = onStayedUp, onSlept = onSlept) } }

    @Test fun cardAsksWhatHappenedWithBothAnswers() {
        showToday(state(check))
        rule.onNodeWithTag("sleepCheck").assertIsDisplayed()
        rule.onNodeWithText("No sleep recorded last night").assertIsDisplayed()
        rule.onNodeWithText("Elio is treating it as a night awake.").assertIsDisplayed()
        rule.onNodeWithText("Stayed up").assertIsDisplayed()
        rule.onNodeWithText("I slept…").assertIsDisplayed()
    }

    @Test fun noCardWithoutTheQuestion() {
        showToday(state(null))
        rule.onNodeWithTag("sleepCheck").assertDoesNotExist()
        rule.onNodeWithText("Stayed up").assertDoesNotExist()
    }

    @Test fun noCardWhileLoading() {
        showToday(state(check, TodayMode.LOADING))
        rule.onNodeWithTag("sleepCheck").assertDoesNotExist()
    }

    @Test fun stayedUpAnswersWithZeroMinutes() {
        var stayed = 0; val slept = mutableListOf<Int>()
        showToday(state(check), onStayedUp = { stayed++ }, onSlept = { slept += it })
        rule.onNodeWithText("Stayed up").performClick()
        assertEquals(1, stayed)
        assertEquals(emptyList<Int>(), slept)
    }

    @Test fun iSleptOpensTheHoursPickerAndSavesOnce() {
        var stayed = 0; val slept = mutableListOf<Int>()
        showToday(state(check), onStayedUp = { stayed++ }, onSlept = { slept += it })
        rule.onNodeWithText("I slept…").performClick()
        rule.onNodeWithText("How long did you sleep?").assertIsDisplayed()
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithText("3.5 h").performScrollTo().performClick()
        rule.onNodeWithText("Save, 3.5 h").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(210), slept)
        assertEquals(0, stayed)
    }

    private fun hours(onSave: (Int) -> Unit) = rule.setContent { ElioTheme(false) { SleepHoursContent(onSave) } }

    @Test fun hoursRunFromHalfAnHourToTenInHalfHourSteps() {
        assertEquals(20, SLEEP_ENTRY_MIN.size)
        assertEquals(30, SLEEP_ENTRY_MIN.first()); assertEquals(600, SLEEP_ENTRY_MIN.last())
        assertTrue(SLEEP_ENTRY_MIN.zipWithNext().all { (a, b) -> b - a == 30 })
        assertEquals(listOf("0.5 h", "1 h", "1.5 h", "7.5 h", "10 h"), listOf(30, 60, 90, 450, 600).map(::hoursLabel))
        hours {}
        rule.onNodeWithText("0.5 h").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("10 h").performScrollTo().assertIsDisplayed()
    }

    @Test fun saveNeedsAChoiceAndTakesTheLastOne() {
        val got = mutableListOf<Int>()
        hours { got += it }
        rule.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(emptyList<Int>(), got)
        rule.onNodeWithText("1 h").performScrollTo().performClick()
        rule.onNodeWithText("10 h").performScrollTo().performClick()
        rule.onNodeWithText("Save, 10 h").performScrollTo().performClick()
        assertEquals(listOf(600), got)
    }

    @Test fun pickerSaysItStaysInElio() {
        hours {}
        rule.onNodeWithText("Counts in Elio only. Nothing is written to Health Connect.").assertIsDisplayed()
    }

    @Test fun stripWithALateCurveStillDraws() {
        val late = EnergyStripUi("Sharp until 11:30", listOf(0f to .3f, .5f to .8f, .8f to .4f, 1f to .2f), .9f, emptyList(),
            emptyList(), null, .6f, "Bed by 22:45 has passed.", lateFromX = .6f)
        rule.setContent { ElioTheme(false) { io.github.srejitk.elio.ui.components.EnergyStrip(late, compact = true) } }
        rule.onNodeWithText("Bed by 22:45 has passed.").assertIsDisplayed()
    }
}
