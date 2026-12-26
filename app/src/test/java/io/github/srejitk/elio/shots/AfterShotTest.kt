package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import io.github.srejitk.elio.ui.screens.after.AfterSamples
import io.github.srejitk.elio.ui.screens.after.AfterScreen
import io.github.srejitk.elio.ui.state.AfterOutcome
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AfterShotTest {
    private val saved = "Saved to Health Connect."

    @androidx.compose.runtime.Composable
    private fun After(s: io.github.srejitk.elio.ui.state.AfterState, undo: String? = null, removed: Boolean = false) =
        AfterScreen(s, onChangeActivity = {}, onDelete = {}, onDone = {}, undoText = undo, undoSecondsLeft = if (undo != null) 5 else null, removed = removed)

    @Test fun samplesTellTheHandoffDay() {
        val p = AfterSamples.onPlan
        assertEquals(264, p.spentPts); assertEquals(158, p.peakBpm); assertEquals(313, p.earlierPts); assertEquals(900, p.budgetPts)
        assertEquals(AfterOutcome.ON_PLAN, p.outcome); assertEquals("Today · 20:00–20:45 · strap", p.sourceLine)
        assertEquals(40, p.traceBpm.count { it == null } * 20)
        assertEquals(AfterOutcome.OVER_PLAN, AfterSamples.overPlan.outcome)
        assertEquals(AfterOutcome.EASY, AfterSamples.easy.outcome)
        assertEquals(AfterOutcome.NO_HR, AfterSamples.noHr.outcome); assertTrue(AfterSamples.noHr.peakBpm == null)
    }

    @Test fun onPlan() = shoot("after", "on-plan", height = 1500) { After(AfterSamples.onPlan) }

    @Test fun overPlan() = shoot("after", "over-plan", height = 1500) { After(AfterSamples.overPlan) }

    @Test fun easy() = shoot("after", "easy", height = 1500) { After(AfterSamples.easy) }

    @Test fun noHr() = shoot("after", "no-hr", height = 1500) { After(AfterSamples.noHr) }

    @Test fun undo() = shoot("after", "undo", height = 844) { After(AfterSamples.onPlan, undo = saved) }

    @Test fun removed() = shoot("after", "removed", height = 844) { After(AfterSamples.onPlan, removed = true) }

    @Test fun font130() = shoot("after", "font130", fontScale = 1.3f, height = 1900) { After(AfterSamples.onPlan) }

    @Test fun noHrFont130() = shoot("after", "no-hr-font130", fontScale = 1.3f, height = 1900) { After(AfterSamples.noHr) }

    @OptIn(ExperimentalTestApi::class)
    @Test fun noHrDropsTheRibbonAndZoneTable() = runComposeUiTest {
        setContent { ElioTheme(false) { After(AfterSamples.noHr) } }
        onNodeWithText("~338").assertExists()
        onNodeWithText("Estimated from time: 45 min at 7.5 a minute.").assertExists()
        onNodeWithText("249 pts left today.").assertExists()
        onNodeWithText("Time in each zone", substring = true).assertDoesNotExist()
        onNodeWithText("Plan \u00b7 280", substring = true).assertDoesNotExist()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun withHrKeepsTheZoneTable() = runComposeUiTest {
        setContent { ElioTheme(false) { After(AfterSamples.onPlan) } }
        onNodeWithText("~264").assertDoesNotExist()
        onNodeWithText("Estimated from time", substring = true).assertDoesNotExist()
        onNodeWithText("Time in each zone", substring = true).assertExists()
    }
}
