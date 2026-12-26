package io.github.srejitk.elio.ui.screens.energy

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.srejitk.elio.data.ORIGINAL_DRINKS
import io.github.srejitk.elio.ui.state.LogCoffeeState
import io.github.srejitk.elio.ui.state.LoggedDoseUi
import io.github.srejitk.elio.ui.state.orderedPresets
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogDrinkSheetTest {
    @get:Rule val rule = createComposeRule()

    private val state = LogCoffeeState(orderedPresets(ORIGINAL_DRINKS, emptyList()), "", "", 16 * 60 + 25,
        Instant.parse("2026-11-07T00:00:00Z").toEpochMilli(), ZoneOffset.UTC)
    private val forecast = CoffeeForecast(listOf(8.5f to 130, 13.17f to 65), safeMg = 60f, startHour = 16.4167f, bedHour = 26.4167f, bedLabel = "02:25")
    private val now = { Instant.parse("2026-11-07T16:25:00Z") }

    private fun show(initialMg: Int = 95) = rule.setContent {
        ElioTheme(false) { LogCoffeeContent(state, { _, _ -> }, now, forecast, initialMg = initialMg) }
    }

    @Test fun title() {
        show()
        rule.onNodeWithText("Caffeine").assertIsDisplayed()
        rule.onNodeWithText("None yet today").assertIsDisplayed()
    }

    @Test fun chips_scroll() {
        show()
        ORIGINAL_DRINKS.forEach { d ->
            rule.onNode(hasScrollAction()).performScrollToNode(hasText(d.name) and hasClickAction())
            rule.onNode(hasText(d.name) and hasClickAction()).performClick()
            rule.onNodeWithText("Log ${d.name.lowercase()}, ${d.mg} mg").assertExists()
        }
    }

    @Test fun custom_last() {
        show()
        rule.onNodeWithContentDescription("Increase Coffee").performClick()
        rule.onNodeWithText("Custom").assertExists()
        rule.onNodeWithText("Log custom, 100 mg").assertExists()
    }

    @Test fun clear_once() {
        show()
        val line = rule.onNodeWithText("Clear by", substring = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
        val clock = Regex("""\d\d:\d\d""").find(line)!!.value
        rule.onAllNodesWithText(clock, substring = true).assertCountEquals(1)
    }

    @Test fun log_label() {
        show(initialMg = 42)
        rule.onNodeWithText("Log diet coke, 42 mg").assertExists()
    }

    @Test fun label_side() {
        org.junit.Assert.assertFalse(sleepSafeAtStart(18f, 16.4f, 27f))
        org.junit.Assert.assertTrue(sleepSafeAtStart(25f, 16.4f, 27f))
        org.junit.Assert.assertFalse(sleepSafeAtStart(null, 16.4f, 27f))
    }

    @Test fun gapReadsLikeEveryOtherDuration() {
        org.junit.Assert.assertEquals("45 min", gap(45))
        org.junit.Assert.assertEquals("4h 05", gap(245))
    }

    @Test fun editSaveSendsOriginalTime() {
        val originalAtMs = Instant.parse("2026-11-07T10:40:50Z").toEpochMilli()
        val dose = LoggedDoseUi(originalAtMs, 95, "10:40", "Coffee")
        var editedAtMs: Long? = null
        rule.setContent {
            ElioTheme(false) {
                LogCoffeeContent(
                    state, { _, _ -> }, now, forecast, doses = listOf(dose),
                    onEdit = { _, _, atMs -> editedAtMs = atMs },
                )
            }
        }
        rule.onNodeWithText("10:40 \u00b7 Coffee 95").performClick()
        rule.onNodeWithText("Save").performClick()
        assertEquals(originalAtMs, editedAtMs)
    }

    @Test fun choiceAndTypedAmountSurviveARestore() {
        val tester = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        tester.setContent { ElioTheme(false) { LogCoffeeContent(state, { _, _ -> }, now, forecast) } }
        rule.onNode(hasText("Espresso") and hasClickAction()).performClick()
        rule.onNodeWithContentDescription("Increase Espresso").performClick()
        tester.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Log custom, 70 mg").assertExists()
        rule.onNodeWithContentDescription("Decrease Custom").performClick()
        rule.onNodeWithText("Log espresso, 65 mg").assertExists()
    }
}
