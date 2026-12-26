package io.github.srejitk.elio.shots

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.screens.today.LogCard
import io.github.srejitk.elio.ui.screens.today.NextStepCard
import io.github.srejitk.elio.ui.screens.today.NoteCard
import io.github.srejitk.elio.ui.screens.today.NowHeader
import io.github.srejitk.elio.ui.screens.today.PointsCard
import io.github.srejitk.elio.ui.screens.today.TodayDesignSamples
import io.github.srejitk.elio.ui.state.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NowCardsShotTest {
    private val dip = NowHeroUi("In the dip until 16:30 · 60 min", "Walk 10 min",
        "Lifts you for about an hour, with nothing left at bedtime. A coffee still fits until 14:20.", "Start walk", NowAction.START_WALK, NowTint.ACTIVITY, Activity.WALK,
        alt = NowHeroUi("Room for one more cup", "Coffee fits until 14:20", "A filter coffee now leaves ~12 mg at 23:30.", "Log a coffee", NowAction.LOG_COFFEE, NowTint.CAFFEINE))
    private val running = NowHeroUi("Table tennis · running", "Your session is running", "Back to the live screen to see the clock.", "Back to session", NowAction.BACK_TO_SESSION, NowTint.ACTIVITY, Activity.TABLE_TENNIS)
    private val windDown = NowHeroUi("Bed in 40 min", "Wind down now", "Lights out at 23:30 gives you 7h 20 before your 06:50 alarm.", null, NowAction.WIND_DOWN, NowTint.SLEEP)
    private val segs = listOf(Segment(Activity.WALK, 240, false), Segment(Activity.TABLE_TENNIS, 280, true), Segment(null, 380, true))
    private val story = TodayState(TodayMode.NORMAL, "Mon 14 Dec · slept 7h 29", "", 660, 900, Tone.NORMAL, segs, emptyList(),
        "Room for 25 min of walking before table tennis.", emptyList(), null, 60, null, WaterUi(1250, 2900, "1,250 of 2,900 ml", "250 ml behind pace", 0.43f))

    private val syncing = NowNoteUi(NowNoteKind.SYNCING, "Last night still syncing", "Plan is from your usual rhythm. Open Zepp so your strap hands over the night; Elio redoes the plan when it lands.", "Open Zepp", null, false)
    private val noSleep = NowNoteUi(NowNoteKind.NO_SLEEP, "No sleep recorded last night", "Elio is treating it as a night awake.", "Stayed up", "I slept…", true)

    @Test fun heroDip() = shoot("nowcards", "hero-dip", height = 420) { Pad { NowHeader("Afternoon", "Monday 14 Dec", 71) {}; NextStepCard(dip) {} } }

    @Test fun heroSessionRunning() = shoot("nowcards", "hero-session-running", height = 360) { Pad { NextStepCard(running) {} } }

    @Test fun heroWindDown() = shoot("nowcards", "hero-wind-down", height = 360) { Pad { NextStepCard(windDown) {} } }

    @Test fun noteSyncing() = shoot("nowcards", "note-syncing", height = 300) { Pad { NoteCard(syncing, onAction = {}) } }

    @OptIn(ExperimentalTestApi::class)
    @Test fun noteNoSleep() = shootAfter("nowcards", "note-no-sleep", 1f, 420, { onNodeWithText("I slept…").performClick() }) { Pad { NoteCard(noSleep, onAction = {}) } }

    @Test fun points1530() = shoot("nowcards", "points-1530", height = 560) { Pad { PointsCard(story1530, {}) } }
    private fun x(h: Float) = (h - 6f) / 18f
    private val story1530: TodayState get() {
        val base = TodayDesignSamples.s1625
        val strip = base.strip!!.copy(
            nowX = x(15.5f), lastCallX = x(14f + 20f / 60f), bedX = x(23.5f), coffeeXs = emptyList(),
            windows = listOf(WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, "Warm-up", 0f, x(9f)), WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, "Dip", x(14.5f), x(16.5f)),
                WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, "Second wind", x(20f), 1f)))
        return story.copy(strip = strip, nowMin = 930,
            rows = listOf(SessionRowUi("tt", Activity.TABLE_TENNIS, "Table tennis", "20:00 \u00b7 45 min", 280, false)),
            ask = PlanMarkUi(Activity.TABLE_TENNIS, 20f, "Table tennis", "20:00"))
    }

    @Test fun pointsEstimated() = shoot("nowcards", "points-estimated", height = 420) { Pad { PointsCard(story.copy(tone = Tone.ESTIMATED), {}) } }

    @Test fun pointsAfterHardDay() = shoot("nowcards", "points-hard-day", height = 420) {
        Pad { PointsCard(story.copy(leftPts = 830, totalPts = 830, segments = listOf(Segment(null, 830, true)), usualNote = "120 pts lower than usual: yesterday went over budget.", roomFor = "Room for 75 min of table tennis or 95 min of running."), {}) }
    }

    @Test fun pointsAfterShortNights() = shoot("nowcards", "points-short-nights", height = 420) {
        Pad { PointsCard(story.copy(leftPts = 740, totalPts = 740, segments = listOf(Segment(null, 740, true)), usualNote = "180 pts lower than usual: your last 4 nights were all short."), {}) }
    }

    @Test fun logRows() = shoot("nowcards", "log-rows", height = 360) { Pad { LogCard(story, {}, {}, {}) } }

    @Test fun font130() = shoot("nowcards", "font130", fontScale = 1.3f, height = 1500) {
        Pad { NowHeader("Afternoon", "Monday 14 Dec", 71) {}; NextStepCard(dip) {}; NoteCard(syncing, onAction = {}); PointsCard(story, {}); LogCard(story, {}, {}, {}) }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun waterUndoPill() = shootAfter("nowcards", "log-water-undo", 1f, 360, {
        mainClock.autoAdvance = false
        onNodeWithText("+250 ml").performClick()
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(1_500)
        mainClock.advanceTimeByFrame()
    }) { Pad { LogCard(story, {}, {}, {}) } }

    @OptIn(ExperimentalTestApi::class)
    @Test fun caffeineUndoPill() = shootAfter("nowcards", "log-caffeine-undo", 1f, 360, {
        mainClock.autoAdvance = false
        onNodeWithTag("coffeeLogged").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(1_500)
        mainClock.advanceTimeByFrame()
    }) {
        var tick by remember { mutableIntStateOf(0) }
        Box(Modifier.testTag("coffeeLogged").clickable { tick++ }) {
            Pad { LogCard(story, {}, {}, {}, coffeeLoggedTick = tick) }
        }
    }
}

@androidx.compose.runtime.Composable
private fun Pad(content: @androidx.compose.runtime.Composable () -> Unit) =
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }

class NowChartMathTest {
    @Test fun timeToFractionMapsTheDay() {
        org.junit.Assert.assertEquals(0.5278f, io.github.srejitk.elio.ui.screens.today.timeToFraction(930f), 0.0001f)
        org.junit.Assert.assertEquals(0f, io.github.srejitk.elio.ui.screens.today.timeToFraction(360f), 0f)
        org.junit.Assert.assertEquals(1f, io.github.srejitk.elio.ui.screens.today.timeToFraction(1440f), 0f)
    }

    @Test fun dipSpanIgnoresNowAndLastCall() {
        val strip = EnergyStripUi("E", emptyList(), 0.6f, emptyList(), emptyList(), 0.5f, 0.9f, "")
        org.junit.Assert.assertEquals(870f to 990f, io.github.srejitk.elio.ui.screens.today.dipSpanMin(strip))
        val w = strip.copy(windows = listOf(WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, "Dip", 0.5f, 0.6f)))
        org.junit.Assert.assertEquals(900f to 1008f, io.github.srejitk.elio.ui.screens.today.dipSpanMin(w))
    }
}
