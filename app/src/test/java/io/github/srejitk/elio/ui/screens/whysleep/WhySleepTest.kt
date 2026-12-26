package io.github.srejitk.elio.ui.screens.whysleep

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.ui.screens.sleep.SleepSamples
import io.github.srejitk.elio.ui.screens.sleep.SleepScreen
import io.github.srejitk.elio.ui.screens.why.WhySamples
import io.github.srejitk.elio.ui.screens.why.WhyScreen
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WhySleepTest {
    @get:Rule val rule = createComposeRule()

    @Test fun contributorRoutes() {
        val routes = mutableListOf<String>()
        rule.setContent { ElioTheme(false) { WhyScreen(WhySamples.wed21, {}, { routes += it }) } }
        rule.onNodeWithText("Sleep").assertExists()
        rule.onNodeWithText("Legs").performClick()
        assertEquals(emptyList<String>(), routes)
        rule.onNodeWithText("Recovery signal").performScrollTo().performClick()
        assertEquals(listOf("hrv"), routes)
    }

    @Test fun sleepShowsBedtime() {
        var remind = 0; var reg = 0; var stages = 0
        rule.setContent { ElioTheme(false) { SleepScreen(SleepSamples.wed21, {}, { stages++ }, { reg++ }, { remind++ }) } }
        rule.onNodeWithText(SleepSamples.wed21.directive).assertExists()
        rule.onNode(hasText("Remind me", substring = true)).performScrollTo().performClick()
        rule.onNodeWithText("Regularity").performScrollTo().performClick()
        rule.onNodeWithText("Sleep stages").performScrollTo().performClick()
        assertEquals("remind,reg,stages", "1,1,1", "$remind,$reg,$stages")
    }
}
