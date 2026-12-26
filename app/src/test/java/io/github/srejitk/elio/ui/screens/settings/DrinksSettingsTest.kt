package io.github.srejitk.elio.ui.screens.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.srejitk.elio.data.DEFAULT_DRINKS
import io.github.srejitk.elio.data.Drink
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DrinksSettingsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val state = SettingsState(Profile(34, true, 72.0), "7h 45", "Usual", "22:00", ThemePref.SYSTEM, "Connected", "0.1")

    private fun detail(saved: MutableList<Profile> = mutableListOf()) =
        rule.setContent { ElioTheme(false) { SettingsDetailScreen("drinks", state, { saved += it; true }, {}) } }

    private fun field(tag: String) = rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))

    @Test fun lists_defaults() {
        detail()
        DEFAULT_DRINKS.forEachIndexed { i, _ -> rule.onNodeWithTag("drink_$i").assertExists() }
        rule.onNodeWithText("Instant coffee").assertExists()
        rule.onNodeWithText("60 mg").assertExists()
    }

    @Test fun add_drink() {
        val saved = mutableListOf<Profile>()
        detail(saved)
        rule.onNodeWithTag("addDrink").performScrollTo().performClick()
        field("drinkName").performTextReplacement("Matcha")
        field("drinkMg").performTextReplacement("70")
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(Drink("Matcha", 70), saved.single().drinks.last())
        assertEquals(8, saved.single().drinks.size)
    }

    @Test fun remove_drink() {
        val saved = mutableListOf<Profile>()
        detail(saved)
        rule.onNodeWithTag("drink_0").performClick()
        rule.onNodeWithTag("drinkRemove").performScrollTo().performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(6, saved.single().drinks.size)
        assertEquals(false, saved.single().drinks.any { it.name == "Coffee" })
    }

    @Test fun edit_drink() {
        val saved = mutableListOf<Profile>()
        detail(saved)
        rule.onNodeWithTag("drink_0").performClick()
        field("drinkMg").performTextReplacement("100")
        rule.onNodeWithTag("drinkUpdate").performScrollTo().performClick()
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(Drink("Coffee", 100), saved.single().drinks[0])
        assertEquals(7, saved.single().drinks.size)
    }

    @Test fun remove_needs_link() {
        detail()
        rule.onNodeWithTag("drink_2").performClick()
        rule.onNodeWithTag("draftBar").assertDoesNotExist()
    }

    private fun bounds(bad: String) {
        detail()
        rule.onNodeWithTag("addDrink").performScrollTo().performClick()
        field("drinkName").performTextReplacement("Matcha")
        field("drinkMg").performTextReplacement(bad)
        rule.onNodeWithText("Enter 1 to 500 mg.").assertExists()
        rule.onNodeWithTag("draftSave").assertIsNotEnabled()
    }

    @Test fun mg_bounds_zero() = bounds("0")

    @Test fun mg_bounds_501() = bounds("501")

    @Test fun name_capped_at_24_with_emoji() {
        val saved = mutableListOf<Profile>()
        detail(saved)
        rule.onNodeWithTag("addDrink").performScrollTo().performClick()
        field("drinkName").performTextReplacement("🍵".repeat(30))
        field("drinkMg").performTextReplacement("50")
        rule.onNodeWithTag("draftSave").performClick()
        assertEquals(24, saved.single().drinks.last().name.codePointCount(0, saved.single().drinks.last().name.length))
    }

    @Test fun row_present() {
        rule.setContent { ElioTheme(false) { SettingsScreen(state, {}, {}, {}) } }
        rule.onNodeWithTag("row_drinks").assertExists()
        rule.onNodeWithText("7 drinks").assertExists()
    }
}
