package io.github.srejitk.elio.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import io.github.srejitk.elio.ui.screens.settings.drinksLine
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FieldTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aNumberGetsTheNumberPadAndANameTheTextKeyboard() {
        assertEquals(KeyboardType.Decimal, fieldKeyboard(numeric = true).keyboardType)
        assertEquals(KeyboardType.Text, fieldKeyboard(numeric = false).keyboardType)
        assertEquals(ImeAction.Done, fieldKeyboard(true).imeAction)
        assertEquals(ImeAction.Done, fieldKeyboard(false).imeAction)
    }

    @Test fun fieldIsFoundByItsLabelAndCarriesItsError() {
        var error by mutableStateOf<String?>(null)
        rule.setContent { ElioTheme(false) { Field("Weight", "72", "kg", error, {}) } }
        val field = rule.onNodeWithContentDescription("Weight")
        field.assert(hasSetTextAction())
        field.assert(SemanticsMatcher("no state") { it.config.getOrNull(SemanticsProperties.StateDescription) == null })
        error = "Enter 30 to 300 kg."
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Enter 30 to 300 kg."))
    }

    @Test fun doneOnTheKeyboardRunsOnDone() {
        var done = 0
        rule.setContent { ElioTheme(false) { Field("Name", "Matcha", null, null, {}, onDone = { done++ }) } }
        rule.onNodeWithContentDescription("Name").performImeAction()
        assertEquals(1, done)
    }

    @Test fun drinksLineCountsOneDrinkInTheSingular() {
        assertEquals("1 drink", drinksLine(1))
        assertEquals("0 drinks", drinksLine(0))
        assertEquals("3 drinks", drinksLine(3))
    }
}
