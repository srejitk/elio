package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.SessionRowUi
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
class ComponentsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun pillClick() {
        var n = 0
        rule.setContent { ElioTheme(false) { ActionPill("Start run", null, { n++ }) } }
        rule.onNodeWithText("Start run").assertHeightIsAtLeast(52.dp).performClick()
        assertEquals(1, n)
    }

    @Test fun navSelects() {
        val got = mutableListOf<Int>()
        rule.setContent { ElioTheme(true) { ElioNavBar(0, { got += it }) } }
        rule.onNodeWithText("Trends").performClick()
        rule.onNodeWithText("You").performClick()
        assertEquals(listOf(1, 2), got)
    }

    @Test fun rowHit48dp() {
        var clicked = false
        val row = SessionRowUi("a", Activity.WALK, "Walk", "07:30 · 20 min · done", 60, true)
        rule.setContent { ElioTheme(false) { SessionRow(row, { clicked = true }) } }
        rule.onNodeWithText("Walk").assertExists()
        rule.onNodeWithText("60").performClick()
        assertEquals(true, clicked)
        rule.onNodeWithText("60").assertExists()
    }

    @Test fun rowHeightAtLeast48() {
        val row = SessionRowUi("a", Activity.WALK, "Walk", "x", 60, true)
        rule.setContent { ElioTheme(false) { SessionRow(row, {}, androidx.compose.ui.Modifier.testTag("row")) } }
        rule.onNodeWithTag("row").assertHeightIsAtLeast(48.dp)
    }

    @Test fun optionRowClick() {
        var n = 0
        rule.setContent { ElioTheme(false) { OptionRow("20-min nap", "13:30", true, { n++ }) } }
        rule.onNodeWithText("20-min nap").performClick()
        assertEquals(1, n)
    }

    @Test fun switchToggles() {
        var on = false
        rule.setContent { ElioTheme(false) { SwitchRow("Alerts", on, { on = it }) } }
        rule.onNodeWithText("Alerts").performClick()
        rule.onNode(androidx.compose.ui.test.hasStateDescription("Off")).performClick()
        assertTrue(on)
    }
}
