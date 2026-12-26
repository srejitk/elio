package io.github.srejitk.elio.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
class FeedbackAndStatesTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var fb: Feedback

    private fun host() {
        rule.setContent {
            ElioTheme(false) {
                val state = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                fb = rememberFeedback(state, scope, LocalHapticFeedback.current)
                ElioScaffold(title = "Today", onSettings = {}, snackbarHostState = state) {}
            }
        }
    }

    @Test fun oneSnackbarAtATimeNewReplacesOld() {
        host()
        rule.runOnIdle { fb.show("First") }
        rule.onNodeWithText("First").assertIsDisplayed()
        rule.runOnIdle { fb.show("Second") }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Second").assertIsDisplayed()
        rule.onNodeWithText("First").assertDoesNotExist()
    }

    @Test fun aNewActionMessageReplacesAnOldActionMessage() {
        host()
        var first = 0
        var second = 0
        rule.runOnIdle { fb.show("Logged 95 mg at 10:40", "Undo") { first++ } }
        rule.onNodeWithText("Logged 95 mg at 10:40").assertIsDisplayed()
        rule.runOnIdle { fb.show("Removed 95 mg from 10:40", "Undo") { second++ } }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Removed 95 mg from 10:40").assertIsDisplayed()
        rule.onNodeWithText("Logged 95 mg at 10:40").assertDoesNotExist()
        rule.onNodeWithText("Undo").performClick()
        rule.waitForIdle()
        assertEquals("only the visible message's action runs", 0 to 1, first to second)
    }

    @Test fun plainMessageGoesAfterFiveSeconds() {
        host()
        rule.runOnIdle { fb.show("Saved") }
        rule.onNodeWithText("Saved").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(4_500)
        rule.onNodeWithText("Saved").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(1_500)
        rule.onNodeWithText("Saved").assertDoesNotExist()
    }

    @Test fun actionMessageStaysEightSecondsAndRunsAction() {
        host()
        var undone = 0
        rule.runOnIdle { fb.show("Logged 95 mg", "Undo") { undone++ } }
        rule.mainClock.advanceTimeBy(7_000)
        rule.onNodeWithText("Logged 95 mg").assertIsDisplayed()
        rule.onNodeWithText("Undo").performClick()
        rule.waitForIdle()
        assertEquals(1, undone)
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Logged 95 mg").assertDoesNotExist()
    }

    @Test fun actionMessageExpiresWithoutRunningAction() {
        host()
        var undone = 0
        rule.runOnIdle { fb.show("Couldn't save", "Retry") { undone++ } }
        rule.mainClock.advanceTimeBy(8_500)
        rule.onNodeWithText("Couldn't save").assertDoesNotExist()
        assertEquals(0, undone)
    }

    @Test fun defaultFeedbackIsSilentAndSafe() {
        var composed = false
        rule.setContent {
            ElioTheme(false) {
                val f = LocalFeedback.current
                f.show("x", "Undo") {}
                f.confirm(); f.reject(); f.toggle(true); f.toggle(false)
                composed = true
            }
        }
        assertTrue(composed)
    }

    @Test fun plainErrorHidesStackText() {
        assertEquals("Could not refresh", plainError("Could not refresh"))
        val generic = plainError("java.io.IOException: boom at com.x.Y.z(Y.kt:12)")
        assertEquals("Something went wrong. Try again.", generic)
        assertEquals("Something went wrong. Try again.", plainError(""))
        assertEquals("Something went wrong. Try again.", plainError(null))
    }

    @Test fun scaffoldGearIs48dpAndClicks() {
        var n = 0
        rule.setContent {
            ElioTheme(false) { ElioScaffold(title = "Week", subtitle = "Synced 06:58", onSettings = { n++ }, snackbarHostState = remember { SnackbarHostState() }) {} }
        }
        rule.onNodeWithText("Week").assertIsDisplayed()
        rule.onNodeWithText("Synced 06:58").assertIsDisplayed()
        rule.onNodeWithContentDescription("Settings").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, n)
    }

    @Test fun loadingViewIsTaggedAndLabelled() {
        rule.setContent { ElioTheme(false) { LoadingView() } }
        rule.onNodeWithTag("loadingView").assertExists()
        rule.onNodeWithContentDescription("Loading").assertExists()
    }

    @Test fun emptyStateShowsTitleAndBody() {
        rule.setContent { ElioTheme(false) { EmptyState("Nothing yet", "Log a session to see it here.") } }
        rule.onNodeWithText("Nothing yet").assertIsDisplayed()
        rule.onNodeWithText("Log a session to see it here.").assertIsDisplayed()
    }

    @Test fun errorStateRetryIs48dpAndCalls() {
        var retries = 0
        rule.setContent { ElioTheme(false) { ErrorState("Couldn't load your data.", { retries++ }) } }
        rule.onNodeWithText("Couldn't load your data.").assertIsDisplayed()
        rule.onNodeWithText("Retry").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retries)
    }
}
