package io.github.srejitk.elio.ui.screens.details

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.DetailMetric
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DetailsPagerTest {
    @get:Rule val rule = createComposeRule()

    private fun show(initial: DetailMetric = DetailMetric.SLEEP, tall: Boolean = false) = rule.setContent {
        ElioTheme(false) {
            DetailsScreen(initial, DetailMetric.entries, { "Title ${it.name}" }, { "Span ${it.name}" },
                { DetailHeroUi("Eyebrow ${it.name}", "7h 58", "min", "One ${it.name}", "Two ${it.name}") },
                {}) { m ->
                if (!tall) {
                    Text("Body ${m.name}")
                } else {
                    Column(Modifier.testTag("body-${m.name}")) {
                        Text("Top ${m.name}", Modifier.testTag("top-${m.name}"))
                        Spacer(Modifier.height(1600.dp))
                        Text("Bottom ${m.name}", Modifier.testTag("bottom-${m.name}"))
                    }
                }
            }
        }
    }

    private fun selectedChip(label: String) = rule.onNode(isSelected() and hasText(label)).assertIsDisplayed()

    @Test fun swipeLeftSelectsStages() {
        show()
        rule.onNodeWithText("Body SLEEP").assertIsDisplayed()
        rule.onNodeWithTag("details-pager").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("Body STAGES").assertIsDisplayed()
        rule.onNodeWithText("Title STAGES").assertIsDisplayed()
        selectedChip("Stages")
    }

    @Test fun chipTapMovesPager() {
        show()
        rule.onNodeWithText("Energy").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Body ENERGY").assertIsDisplayed()
        rule.onNodeWithText("Title ENERGY").assertIsDisplayed()
        selectedChip("Energy")
        rule.onNodeWithText("Sleep").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Body SLEEP").assertIsDisplayed()
        selectedChip("Sleep")
    }

    @Test fun lastPageDoesNotWrap() {
        show(DetailMetric.ENERGY)
        rule.onNodeWithText("Body ENERGY").assertIsDisplayed()
        rule.onNodeWithTag("details-pager").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("Body ENERGY").assertIsDisplayed()
        rule.onNodeWithText("Title ENERGY").assertIsDisplayed()
        selectedChip("Energy")
        rule.onNodeWithTag("details-pager").performTouchInput { swipeRight() }
        rule.waitForIdle()
        selectedChip("VO2 max")
    }

    @Test fun newPageStartsAtTop() {
        show(tall = true)
        rule.onNodeWithTag("top-SLEEP").assertIsDisplayed()
        rule.onNodeWithTag("bottom-SLEEP").performScrollTo()
        rule.waitForIdle()
        rule.onNodeWithTag("top-SLEEP").assertIsNotDisplayed()
        rule.onNodeWithTag("details-pager").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithTag("top-STAGES").assertIsDisplayed()
        rule.onNodeWithTag("details-pager").performTouchInput { swipeRight() }
        rule.waitForIdle()
        rule.onNodeWithTag("top-SLEEP").assertIsDisplayed()
    }
}
