package io.github.srejitk.elio.ui.screens.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.elapsedClock
import io.github.srejitk.elio.ui.components.inkOn
import io.github.srejitk.elio.ui.state.LiveMode
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "+w411dp-h900dp-xxhdpi")
class LiveSessionScreenTest {
    @get:Rule val rule = createComposeRule()

    private var pause = 0; private var resume = 0; private var end = 0; private var undo = 0; private var discard = 0

    private fun show(state: io.github.srejitk.elio.ui.state.LiveSessionState) {
        rule.setContent {
            ElioTheme(dark = false) {
                LiveSessionScreen(state, { pause++ }, { resume++ }, { end++ }, { undo++ }, {}, { discard++ })
            }
        }
    }

    private fun hold() = rule.onNodeWithContentDescription("Hold to end session").performSemanticsAction(SemanticsActions.OnClick)

    @Test fun discardViaMoreAsksThenDiscards() {
        show(LiveSessionSamples.live)
        rule.onNodeWithContentDescription("More: discard session").performClick()
        assertEquals(0, discard)
        rule.onNodeWithText("Discard this table tennis?").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Discard this table tennis?").assertDoesNotExist()
        assertEquals(0, discard)
        rule.onNodeWithContentDescription("More: discard session").performClick()
        rule.onNodeWithText("Discard session").performClick()
        assertEquals(1, discard); assertEquals(0, end)
    }

    @Test fun headerHasMinimiseTitleAndStarted() {
        var back = 0
        rule.setContent { ElioTheme(dark = false) { LiveSessionScreen(LiveDesign.story, {}, {}, {}, {}, { back++ }, startedLabel = "Started 20:00") } }
        rule.onNodeWithText("Table tennis").assertIsDisplayed()
        rule.onNodeWithText("Started 20:00").assertIsDisplayed()
        rule.onNodeWithText("Strap on").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back to Now, session keeps running").performClick()
        assertEquals(1, back)
    }

    @Test fun storyReadsLikeTheBoard() {
        show(LiveDesign.story)
        rule.onNodeWithText("Until you should ease off").assertExists()
        rule.onNodeWithText("11").assertExists()
        rule.onNodeWithText("Hard but fine. Keep it here.").assertExists()
        rule.onAllNodesWithText("142").assertCountEquals(2)
        rule.onNodeWithText("14:35").assertExists()
        rule.onNodeWithText("158").assertExists()
        rule.onNodeWithText("Drink between games").assertExists()
        rule.onNodeWithText("Pause").assertIsDisplayed()
    }

    @Test fun pauseAndHoldToEnd() {
        show(LiveDesign.story)
        rule.onNodeWithText("Pause").performClick()
        hold()
        assertEquals(1, pause); assertEquals(1, end); assertEquals(0, resume)
    }

    @Test fun strapLostChipAndHero() {
        show(LiveDesign.strapLost)
        rule.onNodeWithText("Reconnecting").assertIsDisplayed()
        rule.onNodeWithText("Until ease off, estimated").assertExists()
        rule.onNodeWithText("~11").assertExists()
        rule.onNodeWithText("Zones fill in when your watch syncs to Health Connect.").assertDoesNotExist()
        rule.onNodeWithText("Pause").assertIsDisplayed()
    }

    @Test fun noStrapSaysZonesComeFromTheWatch() {
        show(LiveSessionSamples.noStrap)
        rule.onNodeWithText("Reconnecting").assertDoesNotExist()
        rule.onNodeWithText("No strap. Your watch's heart rate fills in later.").assertExists()
        rule.onNodeWithText("Zones fill in when your watch syncs to Health Connect.").assertExists()
    }

    @Test fun pausedShowsResume() {
        show(LiveDesign.paused)
        rule.onNodeWithText("Paused").assertExists()
        rule.onNodeWithText("Pause").assertDoesNotExist()
        rule.onNodeWithText("Resume").performClick()
        assertEquals(1, resume); assertEquals(0, pause)
    }

    @Test fun undoVisible5s() {
        show(LiveSessionSamples.live)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Ended · Undo").assertDoesNotExist()
        hold()
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Ended · Undo").assertExists()
        rule.mainClock.advanceTimeBy(4_000)
        rule.onNodeWithText("Ended · Undo").assertExists()
        rule.onNodeWithText("Ended · Undo").performClick()
        assertEquals(1, undo)
        rule.mainClock.advanceTimeBy(1_200)
        rule.onNodeWithText("Ended · Undo").assertDoesNotExist()
    }

    @Test fun undoDisappearsAfter5s() {
        show(LiveSessionSamples.live)
        rule.mainClock.autoAdvance = false
        hold()
        rule.mainClock.advanceTimeBy(5_500)
        rule.onNodeWithText("Ended · Undo").assertDoesNotExist()
    }

    @Test fun heroTextCases() {
        assertEquals(HeroText("Until you should ease off", "11", "min", false, false), heroText(LiveDesign.story))
        assertEquals(HeroText("Ease off", "Now", "", true, false), heroText(LiveDesign.pastLine))
        assertEquals(true, heroText(LiveDesign.easeOffSoon).caution)
        assertEquals("Ease off soon. About 2 min at this pace.", LiveDesign.easeOffSoon.guidance)
        assertEquals(HeroText("Paused", "14:35", "active", false, true), heroText(LiveDesign.paused))
        assertEquals("~11", heroText(LiveDesign.strapLost).number)
        assertEquals("90+", heroText(LiveDesign.story.copy(easeOffMin = 120)).number)
        assertEquals("—", heroText(LiveDesign.story.copy(easeOffMin = null)).number)
    }

    @Test fun emptyHeartRateStillShowsTheCards() {
        show(LiveDesign.emptyHr)
        rule.onNodeWithText("Heart rate").assertExists()
        rule.onNodeWithText("Points").assertExists()
        rule.onNodeWithText("Average").assertExists()
    }

    @Test fun otherActivitiesRender() {
        var s by mutableStateOf(LiveDesign.easyRun)
        rule.setContent { ElioTheme(dark = true) { LiveSessionScreen(s, {}, {}, {}, {}, {}) } }
        for (st in listOf(LiveDesign.easyRun, LiveDesign.walk, LiveDesign.pastLine, LiveDesign.easeOffSoon)) {
            s = st
            rule.onNodeWithText(st.title).assertExists()
            rule.onNodeWithText(st.guidance).assertExists()
            rule.onNodeWithText("Pause").assertExists()
        }
    }

    @Test fun inkAndClock() {
        // round-6 dark table-tennis fill #3FA564 is mid-dark, so the zone-cell helper picks light ink;
        // the prototype's pill ink on that fill is the dark #08210F token.
        assertEquals(EbColors.Dark.text1, inkOn(EbColors.Dark.tableTennis.fill))
        assertEquals(androidx.compose.ui.graphics.Color(0xFF08210F), EbColors.Dark.tableTennis.pillInk)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF3FA564), EbColors.Dark.tableTennis.fill)
        assertEquals(EbColors.Dark.text1, inkOn(EbColors.Dark.tableTennis.tint))
        assertEquals("0:05", elapsedClock(5))
        assertEquals("59:59", elapsedClock(3599))
        assertEquals("1:00:00", elapsedClock(3600))
    }

    @Test fun activityColours() {
        // Pixel capture is not available under Robolectric, so assert the palette the hero reads from
        // is distinct per activity and that each activity renders its own title in the hero.
        val tints = listOf(Activity.RUN, Activity.STRENGTH, Activity.TABLE_TENNIS).map { EbColors.Light.activity(it).tint.toArgb() }
        assertEquals(3, tints.toSet().size)
        var s by mutableStateOf(LiveSessionSamples.run)
        rule.setContent { ElioTheme(dark = false) { LiveSessionScreen(s, {}, {}, {}, {}, {}) } }
        rule.onNodeWithTag("liveHero").assertExists()
        rule.onNodeWithText("Run", substring = true).assertExists()
        s = LiveSessionSamples.strength
        rule.onNodeWithText("Strength", substring = true).assertExists()
        s = LiveSessionSamples.live
        rule.onNodeWithText("Table tennis", substring = true).assertExists()
    }

    @Test fun keepsTheScreenOnWhileShown() {
        var shown by androidx.compose.runtime.mutableStateOf(true)
        var view: android.view.View? = null
        rule.setContent {
            view = androidx.compose.ui.platform.LocalView.current
            ElioTheme(false) { if (shown) LiveSessionScreen(LiveSessionSamples.live, {}, {}, {}, {}, {}) }
        }
        rule.runOnIdle { assertEquals(true, view?.keepScreenOn) }
        shown = false
        rule.runOnIdle { assertEquals(false, view?.keepScreenOn) }
    }
}
