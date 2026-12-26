package io.github.srejitk.elio.ui.screens.firstrun

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.srejitk.elio.data.HcAvailability
import io.github.srejitk.elio.ui.state.FirstRunState
import io.github.srejitk.elio.ui.state.FirstRunStep
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FirstRunScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun tap(label: String) = rule.onNode(hasText(label) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)

    @Test fun fiveSteps() {
        var profile: Triple<Int, Boolean, Double>? = null; var done = 0
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.profile, {}, {}, { a, m, w -> profile = Triple(a, m, w) }, onDone = { done++ }) } }
        rule.onNodeWithText("3 of 5").assertExists()
        tap("Continue")
        rule.onNodeWithText("4 of 5").assertExists()
        rule.onNodeWithText("When does your alarm go?").assertExists()
        tap("Looks right")
        rule.onNodeWithText("5 of 5").assertExists()
        rule.onNodeWithText("You’re set. Here’s what Elio knows on day one.").assertExists()
        assertEquals(null, profile)
        tap("Open Now")
        assertEquals(Triple(38, true, 72.0), profile)
        assertEquals(1, done)
    }

    @Test fun welcomeIsOneOfFiveWithNoBack() {
        var n = 0
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.welcome, { n++ }, {}, { _, _, _ -> }) } }
        rule.onNodeWithText("1 of 5").assertExists()
        rule.onNodeWithContentDescription("Back").assertDoesNotExist()
        rule.onNodeWithText("Your day, planned by your body.").assertExists()
        rule.onNodeWithText("Get started").performClick()
        assertEquals(1, n)
    }

    @Test fun hcRefusedShowsRetry() {
        var allow = 0; var next = 0
        val st = FirstRunSamples.hc.copy(hcDenied = true)
        rule.setContent { ElioTheme(false) { FirstRunScreen(st, { next++ }, { allow++ }, { _, _, _ -> }) } }
        rule.onNodeWithText("2 of 5").assertExists()
        rule.onNodeWithText("Elio wasn’t allowed in", substring = true).assertExists()
        rule.onNodeWithText("Try again").performClick()
        rule.onNodeWithText("Continue without it").performClick()
        assertEquals(1, allow); assertEquals(1, next)
    }

    @Test fun notSupportedContinues() {
        var next = 0
        val st = FirstRunSamples.hc.copy(hc = HcAvailability.UNSUPPORTED)
        rule.setContent { ElioTheme(false) { FirstRunScreen(st, { next++ }, {}, { _, _, _ -> }) } }
        rule.onNodeWithText("Install Health Connect").assertDoesNotExist()
        rule.onNodeWithText("Health Connect doesn’t run on this phone", substring = true).assertExists()
        rule.onNodeWithText("Continue").performClick()
        assertEquals(1, next)
    }

    @Test fun notInstalledOffersInstallAndAWayOn() {
        var get = 0; var next = 0
        val st = FirstRunSamples.hc.copy(hc = HcAvailability.NOT_INSTALLED)
        rule.setContent { ElioTheme(false) { FirstRunScreen(st, { next++ }, { get++ }, { _, _, _ -> }) } }
        rule.onNodeWithText("Allow Health Connect").assertDoesNotExist()
        rule.onNodeWithText("Install Health Connect").performClick()
        rule.onNodeWithText("Continue without it").performClick()
        assertEquals(1, get); assertEquals(1, next)
    }

    @Test fun allowThenReadingThenFound() {
        var allow = 0
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.hc, {}, { allow++ }, { _, _, _ -> }) } }
        rule.onNodeWithText("Continue").assertDoesNotExist()
        rule.onNodeWithText("Allow Health Connect").performClick()
        assertEquals(1, allow)
    }

    @Test fun foundCardListsWhatWasRead() {
        var next = 0
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.hcDone, { next++ }, {}, { _, _, _ -> }, extras = FirstRunSamples.found) } }
        rule.onNodeWithText("✓ Connected. Elio found:").assertExists()
        rule.onNodeWithText("63 nights of sleep, back to 12 Oct").assertExists()
        rule.onNodeWithText("Allow Health Connect").assertDoesNotExist()
        rule.onNodeWithText("Continue").performClick()
        assertEquals(1, next)
    }

    @Test fun readingDisablesTheCta() {
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.hc, {}, {}, { _, _, _ -> }, extras = FirstRunSamples.found.copy(reading = true)) } }
        rule.onNodeWithText("Reading your history…").assertExists()
        rule.onNodeWithText("Allow Health Connect").assertIsNotEnabled()
    }

    @Test fun profileGatesCta() {
        val empty = FirstRunState(FirstRunStep.PROFILE, true, null, null, null)
        rule.setContent { ElioTheme(false) { FirstRunScreen(empty, {}, {}, { _, _, _ -> }) } }
        rule.onNodeWithText("Fill in all three").assertIsNotEnabled()
        val fields = rule.onAllNodes(hasSetTextAction())
        fields.onFirst().performTextInput("12")
        fields.onLast().performTextInput("90,5")
        tap("Female")
        rule.onNodeWithText("Fill in all three").assertIsNotEnabled() // age 12 is out of range
        fields.onFirst().performTextReplacement("13")
        rule.onNodeWithText("Continue").assertIsEnabled()
        fields.onLast().performTextReplacement("29")
        rule.onNodeWithText("Fill in all three").assertIsNotEnabled()
        fields.onLast().performTextReplacement("300")
        rule.onNodeWithText("Continue").assertIsEnabled()
    }

    @Test fun waterGoalFollowsWeight() {
        val st = FirstRunState(FirstRunStep.PROFILE, true, 34, true, 90.5)
        rule.setContent { ElioTheme(false) { FirstRunScreen(st, {}, {}, { _, _, _ -> }) } }
        rule.onNodeWithText("2,900 ml").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("max ~184 bpm").assertExists() // 208 - 0.7 x 34 = 184.2
    }

    @Test fun sleepStepCallsOnSleep() {
        var got: Pair<LocalTime, Int>? = null
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.profile, {}, {}, { _, _, _ -> }, onSleep = { a, n -> got = a to n }) } }
        tap("Continue")
        rule.onNodeWithContentDescription("Alarm 15 minutes later").performClick()
        rule.onNodeWithContentDescription("Need 15 minutes less").performClick()
        tap("Looks right")
        assertEquals(LocalTime.of(7, 45) to 465, got) // from 07:30 and 8h
    }

    @Test fun connectedWithNothingReadClaimsNoReadings() {
        // the profile step comes before any reading, so there is no measured heart rate or run to quote yet
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.profile, {}, {}, { _, _, _ -> }) } }
        rule.onNodeWithText("Resting 60 until your watch measures it.", substring = true).assertExists()
        tap("Continue")
        rule.onNodeWithText("starts from 8h 00", substring = true).assertExists()
        tap("Looks right")
        rule.onNodeWithText("400").assertExists()
        rule.onNodeWithText("Resting heart rate assumed 60 until your watch measures it").assertExists()
        rule.onNodeWithText("2 readings", substring = true).assertDoesNotExist()
    }

    @Test fun learnedNightsSetTheAlarm() {
        var got: Pair<LocalTime, Int>? = null
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.profile, {}, {}, { _, _, _ -> }, extras = FirstRunSamples.found, onSleep = { a, n -> got = a to n }) } }
        tap("Continue"); tap("Looks right")
        assertEquals(LocalTime.of(6, 50) to 442, got)
    }

    @Test fun backWalksBackThroughSleepThenHost() {
        var back = 0
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.profile, {}, {}, { _, _, _ -> }, onBack = { back++ }) } }
        tap("Continue")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("3 of 5").assertExists()
        assertEquals(0, back)
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, back)
    }

    @Test fun typedValuesSurviveARestore() {
        val tester = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        val empty = FirstRunState(FirstRunStep.PROFILE, true, null, null, null)
        tester.setContent { ElioTheme(false) { FirstRunScreen(empty, {}, {}, { _, _, _ -> }) } }
        val fields = rule.onAllNodes(hasSetTextAction())
        fields.onFirst().performTextInput("34")
        fields.onLast().performTextInput("81.5")
        tap("Female")
        tester.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("34").assertExists()
        rule.onNodeWithText("81.5").assertExists()
        rule.onNodeWithText("Continue").assertIsEnabled()
    }

    @Test fun welcomeSaysItIsNotMedicalAdvice() {
        rule.setContent { ElioTheme(false) { FirstRunScreen(FirstRunSamples.welcome, {}, {}, { _, _, _ -> }) } }
        rule.onNodeWithText("not a medical device", substring = true).performScrollTo().assertIsDisplayed()
    }
}
