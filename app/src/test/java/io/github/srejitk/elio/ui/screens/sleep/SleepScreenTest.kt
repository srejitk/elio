package io.github.srejitk.elio.ui.screens.sleep

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Stage
import io.github.srejitk.elio.ui.screens.detail.StagesDetailBody
import io.github.srejitk.elio.ui.screens.detail.laneAlpha
import io.github.srejitk.elio.ui.state.StagesState
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SleepScreenTest {
    @get:Rule val rule = createComposeRule()
    private val s = SleepSamples.mon14

    private fun sleep(dark: Boolean = false, st: io.github.srejitk.elio.ui.state.SleepState = s, remind: () -> Unit = {}, on: Boolean = false) =
        rule.setContent { ElioTheme(dark) { Column(Modifier.verticalScroll(rememberScrollState())) { SleepDetailBody(st, remind, on) } } }

    @Test fun defaultReadsTheAverageAndShowsEveryCard() {
        sleep()
        rule.onNodeWithTag("sleep-reading").assertIsDisplayed()
        rule.onNodeWithText("Last 14 nights").assertExists()
        rule.onNodeWithText("Need 7h 22").assertExists()
        rule.onNodeWithText("Tonight").performScrollTo().assertExists()
        rule.onNodeWithText(s.debtLine).performScrollTo().assertExists()
        rule.onNodeWithText("Last 7 nights").performScrollTo().assertExists()
        assertEquals(14, s.nights.size)
    }

    @Test fun tonightCaptionsShowInFullAboveNextRow() {
        sleep()
        val bed = rule.onNodeWithText("Bed by").performScrollTo()
        bed.assertIsDisplayed()
        rule.onNodeWithText("Up").assertIsDisplayed()
        val next = s.breakdown.first().first
        val bedB = bed.getUnclippedBoundsInRoot()
        val upB = rule.onNodeWithText("Up").getUnclippedBoundsInRoot()
        val nextB = rule.onNodeWithText(next).getUnclippedBoundsInRoot()
        org.junit.Assert.assertTrue("Bed by overlaps next row", bedB.bottom <= nextB.top)
        org.junit.Assert.assertTrue("Up overlaps next row", upB.bottom <= nextB.top)
    }

    @Test fun tapNightReads() {
        sleep()
        rule.onNodeWithTag("night-13").assertIsNotSelected()
        rule.onNodeWithTag("night-8").performClick()
        rule.onNodeWithTag("night-8").assertIsSelected()
        rule.onNodeWithText(s.nights[8].detail, substring = true).assertExists()
        // tapping the same night again returns to the average
        rule.onNodeWithTag("night-8").performClick()
        rule.onNodeWithTag("night-8").assertIsNotSelected()
    }

    @Test fun remindPillCallsBackAndSwapsWhenOn() {
        var n = 0
        sleep(remind = { n++ })
        rule.onNodeWithText("Remind me at 22:45").performScrollTo().performClick()
        assertEquals(1, n)
    }

    @Test fun reminderOnShowsSecondaryPill() {
        sleep(on = true)
        rule.onNodeWithText("Reminder on \u00b7 22:45").performScrollTo().assertExists()
    }

    private val deepSleepStages = StagesState(
        title = "Deep came early.",
        stages = listOf(io.github.srejitk.elio.ui.state.StageUi(Stage.LIGHT, 265), io.github.srejitk.elio.ui.state.StageUi(Stage.DEEP, 80),
            io.github.srejitk.elio.ui.state.StageUi(Stage.REM, 95), io.github.srejitk.elio.ui.state.StageUi(Stage.AWAKE, 11)),
        spans = listOf(io.github.srejitk.elio.ui.state.StageSpanUi(0.0f, 0.2f, Stage.LIGHT), io.github.srejitk.elio.ui.state.StageSpanUi(0.2f, 0.4f, Stage.DEEP),
            io.github.srejitk.elio.ui.state.StageSpanUi(0.4f, 0.7f, Stage.REM), io.github.srejitk.elio.ui.state.StageSpanUi(0.7f, 0.72f, Stage.AWAKE),
            io.github.srejitk.elio.ui.state.StageSpanUi(0.72f, 1f, Stage.LIGHT)),
        line = "", startLabel = "23:40", endLabel = "07:20",
    )

    @Test fun stagesIsolateLane() {
        rule.setContent { ElioTheme(false) { Column(Modifier.verticalScroll(rememberScrollState())) { StagesDetailBody(deepSleepStages) } } }
        rule.onNodeWithTag("stages-reading").assertExists()
        rule.onNodeWithText("Half your deep sleep landed before", substring = true).assertExists()
        rule.onNodeWithTag("stage-row-DEEP").performScrollTo().performClick()
        rule.onNodeWithText("Deep \u00b7 1h 20", substring = true).assertExists()
        rule.onNodeWithTag("stage-row-DEEP").assertIsSelected()
        assertEquals(1f, laneAlpha(Stage.DEEP, Stage.DEEP), 0f)
        assertEquals(0.25f, laneAlpha(Stage.DEEP, Stage.REM), 0f)
        assertEquals(1f, laneAlpha(null, Stage.REM), 0f)
        rule.onNodeWithTag("stage-row-DEEP").performClick()
        rule.onNodeWithText("Tap a stage to see it on its own.", substring = true).assertExists()
    }

    @Test fun noStagesCard() {
        rule.setContent { ElioTheme(false) { Column(Modifier.verticalScroll(rememberScrollState())) { StagesDetailBody(deepSleepStages.copy(stages = emptyList(), spans = emptyList())) } } }
        rule.onNodeWithText("What Elio uses instead").assertExists()
        rule.onNodeWithTag("stage-row-DEEP").assertDoesNotExist()
    }

    @Test fun stageColoursAreD4() {
        // light theme: the design's stage colours; dark has its own set
        var light: io.github.srejitk.elio.ui.theme.StageColors? = null; var dark: io.github.srejitk.elio.ui.theme.StageColors? = null
        rule.setContent { ElioTheme(false) { light = ElioTheme.colors.stages }; }
        rule.waitForIdle()
        assertEquals(Color(0xFFB9B7E0), light!!.light); assertEquals(Color(0xFF7C79C9), light!!.rem)
        assertEquals(Color(0xFF3D3A78), light!!.deep); assertEquals(Color(0xFFE9A08F), light!!.awake)
    }
}
