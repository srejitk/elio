package io.github.srejitk.elio.ui.screens.yourweek

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class YourWeekScreenTest {
    @get:Rule val rule = createComposeRule()
    private val s = YourWeekSamples.short

    @Test fun closesAndOpensDetails() {
        var closed = 0; var details = 0
        rule.setContent { ElioTheme(false) { YourWeekScreen(s, { closed++ }, { details++ }, {}, {}) } }
        rule.onNodeWithContentDescription("Close, back to Now").performClick()
        rule.onNodeWithText("Every night, in detail").performScrollTo().performClick()
        rule.onNodeWithText("Start the week").performClick()
        assertEquals(1, details)
        assertEquals(2, closed)
    }

    @Test fun wentWellAbsentWhenNull() {
        rule.setContent { ElioTheme(false) { YourWeekScreen(YourWeekSamples.twoNights, {}, {}, {}, {}) } }
        rule.onNodeWithText("Went well").assertDoesNotExist()
    }

    @Test fun wentWellShownWhenPresent() {
        rule.setContent { ElioTheme(false) { YourWeekScreen(s, {}, {}, {}, {}) } }
        rule.onNodeWithText("Went well").assertExists()
    }

    @Test fun focusAcceptCallsBack() {
        var n = 0
        rule.setContent { ElioTheme(false) { YourWeekScreen(s, {}, {}, { n++ }, {}) } }
        rule.onNodeWithText("Make it this week’s focus").performScrollTo().performClick()
        assertEquals(1, n)
    }

    @Test fun focusSetShowsUndo() {
        var n = 0
        rule.setContent { ElioTheme(false) { YourWeekScreen(s, {}, {}, {}, { n++ }, focusSet = true) } }
        rule.onNodeWithText("Set. Your wind-down reminder comes at 22:45.").assertExists()
        rule.onNodeWithText("Make it this week’s focus").assertDoesNotExist()
        rule.onNodeWithText("Undo").performScrollTo().performClick()
        assertEquals(1, n)
    }

    @Test fun numbersExpand() {
        rule.setContent { ElioTheme(false) { YourWeekScreen(s, {}, {}, {}, {}) } }
        rule.onNodeWithText("Workouts").assertDoesNotExist()
        rule.onNodeWithText("The numbers behind it").performScrollTo().performClick()
        rule.onNodeWithText("Workouts").assertExists()
        rule.onNodeWithText("Usually up, last 7 nights").assertExists()
    }
}
