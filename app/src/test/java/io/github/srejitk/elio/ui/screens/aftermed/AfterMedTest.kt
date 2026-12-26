package io.github.srejitk.elio.ui.screens.aftermed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.zoneFractions
import io.github.srejitk.elio.ui.screens.after.AfterSamples
import io.github.srejitk.elio.ui.screens.after.AfterScreen
import io.github.srejitk.elio.ui.screens.meditation.MeditationSamples
import io.github.srejitk.elio.ui.screens.meditation.MeditationScreen
import io.github.srejitk.elio.ui.screens.meditation.timerText
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AfterMedTest {
    @get:Rule val rule = createComposeRule()

    @Test fun meditationTimerFormat() {
        assertEquals("10:00", timerText(600))
        assertEquals("06:12", timerText(372))
        assertEquals("00:00", timerText(0))
        assertEquals("00:00", timerText(-3))
    }

    @Test fun zoneFractionsAreSharesAndZeroWhenEmpty() {
        assertEquals(listOf(0.75f, 0.25f, 0f, 0f, 0f), zoneFractions(listOf(2700, 900, 0, 0, 0)))
        assertEquals(List(5) { 0f }, zoneFractions(List(5) { 0 }))
    }

    @Test fun afterShowsBoardLayoutAndDone() {
        var done = 0
        rule.setContent { ElioTheme(false) { AfterScreen(AfterSamples.onPlan) { done++ } } }
        rule.onNodeWithText("On plan. Easy tomorrow.").assertIsDisplayed()
        rule.onNodeWithText("Duration").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("45:00").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Average").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Peak").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Time in each zone", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("What it means").assertExists()
        rule.onNodeWithText("Today · 20:00–20:45 · strap").assertIsDisplayed()
        rule.onNodeWithText("Done").performClick()
        assertEquals(1, done)
    }

    @Test fun afterNoHrShowsDashesAndTheExplanation() {
        rule.setContent { ElioTheme(false) { AfterScreen(AfterSamples.noHr) {} } }
        rule.onNodeWithText("45:00").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("\u2014").onFirst().assertExists()
        rule.onNodeWithText("No heart rate was recorded", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun afterUndoToastShowsCountdown() {
        var undone = 0
        rule.setContent { ElioTheme(false) { AfterScreen(AfterSamples.onPlan, undoText = "Saved to Health Connect.", undoSecondsLeft = 5, onUndo = { undone++ }) {} } }
        rule.onNodeWithText("Saved to Health Connect.").assertIsDisplayed()
        rule.onNodeWithText("Undo \u00B7 5").performClick()
        assertEquals(1, undone)
    }

    @Test fun afterRemovedOffersRestore() {
        var restored = 0
        rule.setContent { ElioTheme(false) { AfterScreen(AfterSamples.onPlan, removed = true, onRestore = { restored++ }) {} } }
        rule.onNodeWithText("Session removed. It was never saved.").assertIsDisplayed()
        rule.onNodeWithText("Restore").performClick()
        assertEquals(1, restored)
    }

    @Test fun afterWithoutDeleteHidesLink() {
        rule.setContent { ElioTheme(false) { AfterScreen(AfterSamples.onPlan) {} } }
        rule.onNodeWithText("Delete session").assertDoesNotExist()
    }

    @Test fun afterDeleteAsksThenDeletes() {
        var deleted = 0; var done = 0
        rule.setContent { ElioTheme(false) { AfterScreen(AfterSamples.onPlan, { deleted++ }) { done++ } } }
        rule.onNodeWithText("Delete session").performScrollTo().performClick()
        assertEquals(0, deleted)
        rule.onNodeWithText("Delete this session?").assertIsDisplayed()
        rule.onNodeWithText("Delete").performClick()
        assertEquals(1, deleted); assertEquals(0, done)
    }

    @Test fun afterWithoutChangeHidesPickerLink() {
        rule.setContent { ElioTheme(false) { AfterScreen(AfterSamples.onPlan) {} } }
        rule.onNodeWithText("Change activity").assertDoesNotExist()
    }

    @Test fun afterPickerChangesActivity() {
        val picked = mutableListOf<Activity>()
        rule.setContent {
            var st by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(AfterSamples.onPlan.copy(activity = Activity.OTHER, title = "Other done", sourceLine = "From Zepp · Health Connect type 0 (OTHER_WORKOUT) · no title")) }
            ElioTheme(false) {
                AfterScreen(st, onChangeActivity = { a -> picked += a; st = st.copy(activity = a, title = "Table tennis done") }) {}
            }
        }
        rule.onNodeWithText("From Zepp · Health Connect type 0 (OTHER_WORKOUT) · no title").assertIsDisplayed()
        rule.onNodeWithText("Change activity").performClick()
        rule.onNodeWithText("What was it?").assertIsDisplayed()
        listOf("Walk", "Run", "Table tennis", "Strength", "Meditation", "Other").forEach { rule.onAllNodesWithText(it).onFirst().assertExists() }
        rule.onNodeWithText("Table tennis").performClick()
        assertEquals(listOf(Activity.TABLE_TENNIS), picked)
        rule.onNodeWithText("What was it?").assertDoesNotExist()
        rule.onNodeWithText("Table tennis done").assertIsDisplayed()
        // picking the current activity changes nothing
        rule.onNodeWithText("Change activity").performClick()
        rule.onAllNodesWithText("Table tennis")[1].performClick()
        assertEquals(listOf(Activity.TABLE_TENNIS), picked)
    }

    @Test fun meditationReadyStarts() {
        var starts = 0
        rule.setContent { ElioTheme(false) { MeditationScreen(MeditationSamples.ready, { starts++ }, {}, {}) } }
        rule.onNodeWithText("Ten quiet minutes.").assertIsDisplayed()
        rule.onNodeWithText("68 bpm · resting before you start").assertExists()
        rule.onNodeWithText("Start 10 min").performClick()
        assertEquals(1, starts)
    }

    @Test fun meditationRunningEndsEarly() {
        var ends = 0
        rule.setContent { ElioTheme(false) { MeditationScreen(MeditationSamples.running, {}, { ends++ }, {}) } }
        rule.onNodeWithText("06:12 of 10:00").assertExists()
        rule.onNodeWithText("End early").performClick()
        assertEquals(1, ends)
    }

    @Test fun meditationFinishedDone() {
        var done = 0
        rule.setContent { ElioTheme(false) { MeditationScreen(MeditationSamples.finished, {}, {}, { done++ }) } }
        rule.onNodeWithText("Heart rate eased by 6 bpm.").assertIsDisplayed()
        rule.onNodeWithText("Back to Now").performClick()
        assertEquals(1, done)
    }

    @Test fun meditationEndedEarlyShowsWhatWasSat() {
        val st = io.github.srejitk.elio.ui.state.WeekBuilder.meditation(600, 480, null, null, ended = true)
        rule.setContent { ElioTheme(false) { MeditationScreen(st, {}, {}, {}) } }
        rule.onNodeWithText("02:00 of 10:00").assertExists()
        rule.onNodeWithText("Done. Nicely settled.").assertIsDisplayed()
        rule.onNodeWithText("Back to Now").assertIsDisplayed()
    }

    @Test fun meditationKeepsTheScreenOnOnlyWhileRunning() {
        var state by androidx.compose.runtime.mutableStateOf(MeditationSamples.running)
        var shown by androidx.compose.runtime.mutableStateOf(true)
        var view: android.view.View? = null
        rule.setContent {
            view = androidx.compose.ui.platform.LocalView.current
            ElioTheme(false) { if (shown) MeditationScreen(state, {}, {}, {}) }
        }
        rule.runOnIdle { assertEquals(true, view?.keepScreenOn) }
        state = MeditationSamples.finished
        rule.runOnIdle { assertEquals(false, view?.keepScreenOn) }
        state = MeditationSamples.running
        rule.runOnIdle { assertEquals(true, view?.keepScreenOn) }
        shown = false
        rule.runOnIdle { assertEquals(false, view?.keepScreenOn) }
    }
}
