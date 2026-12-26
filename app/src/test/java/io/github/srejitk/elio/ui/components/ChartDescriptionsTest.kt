package io.github.srejitk.elio.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import io.github.srejitk.elio.engine.Stage
import io.github.srejitk.elio.ui.state.NightBar
import io.github.srejitk.elio.ui.state.StageUi
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChartDescriptionsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun nightsAverageAgainstNeed() {
        val nights = listOf(NightBar("Tue", 440, 0, 465), NightBar("Wed", 400, 0, 465))
        assertEquals("Last 2 nights: average 7h 00, need 7h 45", nightBarsDescription(nights))
        assertEquals("No nights yet", nightBarsDescription(emptyList()))
        assertEquals("No nights yet", nightBarsDescription(listOf(NightBar("Wed", 0, 0, 465))))
    }

    @Test fun sparklineSaysLatestAndNormalRange() {
        assertEquals("HRV: no data yet", sparklineDescription("HRV", emptyList(), "ms"))
        assertEquals("HRV: latest 58 ms, normal 52 to 66 ms", sparklineDescription("HRV", listOf(55f, 60f, 58f), "ms", 52f, 66f))
    }

    @Test fun stageBarNamesEachStage() {
        assertEquals("Light 4h 25, deep 1h 20, REM 1h 35",
            stageBarDescription(listOf(StageUi(Stage.LIGHT, 265), StageUi(Stage.DEEP, 80), StageUi(Stage.REM, 95), StageUi(Stage.AWAKE, 0))))
    }

    @Test fun chartsExposeTheirDescriptions() {
        rule.setContent {
            ElioTheme(false) {
                androidx.compose.foundation.layout.Column {
                    Sparkline(emptyList(), null, null, name = "HRV")
                    StageBar(listOf(StageUi(Stage.DEEP, 80)))
                    NightBars(listOf(NightBar("Wed", 460, 0, 465)))
                }
            }
        }
        rule.onNodeWithContentDescription("HRV: no data yet").assertExists()
        rule.onNodeWithContentDescription("Deep 1h 20").assertExists()
        rule.onNodeWithContentDescription("Last night: average 7h 40, need 7h 45").assertExists()
        rule.onNodeWithText("7:40").assertDoesNotExist()
    }
}
