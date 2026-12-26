package io.github.srejitk.elio.ui.screens.today

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NowCardsUndoTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tappingLogCallsOnLogCoffeeWithoutShowingUndo() {
        var clicks = 0
        rule.setContent {
            ElioTheme(false) {
                LogCard(NowSamples.s1530, onLogCoffee = { clicks++ }, onAddWater = {}, onSleep = {})
            }
        }
        rule.onNodeWithText("Log").performClick()
        assertEquals(1, clicks)
        rule.onNodeWithText("Undo").assertDoesNotExist()
        rule.onNodeWithText("Log").assertIsDisplayed()
    }

    @Test fun bumpingCoffeeLoggedTickShowsUndo() {
        val tick = mutableIntStateOf(0)
        rule.setContent {
            ElioTheme(false) {
                LogCard(NowSamples.s1530, onLogCoffee = {}, onAddWater = {}, onSleep = {}, coffeeLoggedTick = tick.intValue)
            }
        }
        rule.onNodeWithText("Undo").assertDoesNotExist()
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { tick.intValue = 1 }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
        rule.onNodeWithText("Undo").assertIsDisplayed()
    }
}
