package io.github.srejitk.elio.ui.screens.details

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.DetailMetric
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DetailsScreenTest {
    @get:Rule val rule = createComposeRule()
    private var backs = 0
    private var learning: String? = null

    private fun show(dark: Boolean = false) = rule.setContent {
        ElioTheme(dark) {
            DetailsScreen(DetailMetric.SLEEP, DetailMetric.entries, { "Title ${it.name}" }, { "Span ${it.name}" },
                { DetailHeroUi("Eyebrow ${it.name}", "7h 58", "min", "One ${it.name}", "Two ${it.name}", learning.takeIf { _ -> it == DetailMetric.SLEEP }) },
                { backs++ }) { Text("Body ${it.name}") }
        }
    }

    @Test fun chipSwitchesInPlace() {
        show()
        rule.onNodeWithText("Body SLEEP").assertIsDisplayed()
        rule.onNodeWithText("HRV").performClick()
        rule.onNodeWithText("Body HRV").assertIsDisplayed()
        rule.onNodeWithText("Title HRV").assertIsDisplayed()
        rule.onNodeWithText("Span HRV").assertIsDisplayed()
        rule.onNodeWithText("Two HRV").assertIsDisplayed()
        assertEquals(0, backs)
        rule.onNodeWithText("Energy").performClick()
        rule.onNodeWithText("Body ENERGY").assertIsDisplayed()
    }

    @Test fun backCallsOnBack() {
        show()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backs)
    }

    @Test fun heroTintFamily() {
        assertEquals(DetailFamily.SLEEP, detailFamily(DetailMetric.SLEEP))
        assertEquals(DetailFamily.SLEEP, detailFamily(DetailMetric.STAGES))
        assertEquals(DetailFamily.SLEEP, detailFamily(DetailMetric.REGULARITY))
        assertEquals(DetailFamily.TEAL, detailFamily(DetailMetric.HRV))
        assertEquals(DetailFamily.TEAL, detailFamily(DetailMetric.VO2))
        assertEquals(DetailFamily.AMBER, detailFamily(DetailMetric.ENERGY))
        val got = mutableMapOf<DetailMetric, androidx.compose.ui.graphics.Color>()
        val c = arrayOfNulls<io.github.srejitk.elio.ui.theme.EbColors>(1)
        rule.setContent { ElioTheme(true) { c[0] = ElioTheme.colors; DetailMetric.entries.forEach { got[it] = detailPalette(it).tint } } }
        rule.waitForIdle()
        assertEquals(c[0]!!.sleep.tint, got[DetailMetric.STAGES])
        assertEquals(c[0]!!.meditation.tint, got[DetailMetric.VO2])
        assertEquals(c[0]!!.caffeine.tint, got[DetailMetric.ENERGY])
        assertNotEquals(got[DetailMetric.SLEEP], got[DetailMetric.HRV])
    }

    @Test fun learningStripShown() {
        show()
        rule.onNodeWithTag("detail-hero").assertIsDisplayed()
        rule.onNodeWithTag("detail-learning").assertDoesNotExist()
    }

    @Test fun learningStripShownWhenSet() {
        learning = "Learning your baseline · night 4 of 14\nSleep need 7h 22, from your nights so far."
        show()
        rule.onNodeWithTag("detail-learning").assertIsDisplayed()
        rule.onNodeWithText("Learning your baseline · night 4 of 14").assertIsDisplayed()
        rule.onNodeWithText("HRV").performClick()
        rule.onNodeWithTag("detail-learning").assertDoesNotExist()
    }
}
