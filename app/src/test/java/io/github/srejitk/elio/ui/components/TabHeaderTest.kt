package io.github.srejitk.elio.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TabHeaderTest {
    @get:Rule val rule = createComposeRule()

    @Test fun alpha_settled() {
        assertEquals(1f, titleAlpha(0, 0f), 0f); assertEquals(0f, titleAlpha(1, 0f), 0f)
    }

    @Test fun alpha_mid() {
        // halfway both titles show at half strength: the header is never empty mid-swipe
        assertEquals(0.5f, titleAlpha(0, 0.5f), 1e-6f); assertEquals(0.5f, titleAlpha(1, 0.5f), 1e-6f)
    }

    @Test fun alpha_quarter() {
        // the page you are leaving holds full strength for the first quarter; the next one has not started yet
        assertEquals(1f, titleAlpha(0, 0.25f), 1e-6f); assertEquals(0f, titleAlpha(1, 0.25f), 1e-6f)
        assertEquals(0f, titleAlpha(0, 0.75f), 1e-6f); assertEquals(1f, titleAlpha(1, 0.75f), 1e-6f)
    }

    @Test fun gear_tag() {
        val pos = mutableFloatStateOf(0f)
        rule.setContent { ElioTheme(false) { TabHeader(listOf("Today", "Week"), { pos.floatValue }, {}) { Text("sub $it") } } }
        rule.onNodeWithContentDescription("Settings").assertExists()
        val a = rule.onNodeWithTag("settingsGear").getUnclippedBoundsInRoot()
        pos.floatValue = 1.5f
        rule.waitForIdle()
        val b = rule.onNodeWithTag("settingsGear").getUnclippedBoundsInRoot()
        assertEquals(a, b)
    }

    @Test fun talkBackHearsOnlyTheCurrentTitleAsAHeading() {
        val pos = mutableFloatStateOf(0f)
        rule.setContent { ElioTheme(false) { TabHeader(listOf("Today", "Week", "Body"), { pos.floatValue }, {}) { Text("sub $it") } } }
        rule.onNode(hasText("Today") and isHeading()).assertExists()
        rule.onNodeWithText("Week").assertDoesNotExist()
        rule.onNodeWithText("Body").assertDoesNotExist()
        pos.floatValue = 0.8f
        rule.waitForIdle()
        rule.onNode(hasText("Week") and isHeading()).assertExists()
        rule.onNodeWithText("Today").assertDoesNotExist()
    }
}
