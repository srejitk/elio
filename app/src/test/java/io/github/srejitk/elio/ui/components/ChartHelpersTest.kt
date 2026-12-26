package io.github.srejitk.elio.ui.components

import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.WindowKind
import io.github.srejitk.elio.ui.screens.detail.rowIndexAt
import io.github.srejitk.elio.ui.screens.detail.wakeAfter
import io.github.srejitk.elio.ui.state.CaffeinePoint
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.state.WindowUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartHelpersTest {
    @Test fun activityBarsScaleToTheLargerOfPointsAndBudget() {
        assertEquals(72.dp, activityBarHeight(900, 900, 72.dp))
        assertEquals(36.dp, activityBarHeight(450, 900, 72.dp))
        assertEquals(6.dp, activityBarHeight(5, 900, 72.dp)) // tiny days stay visible
        assertEquals(0.dp, activityBarHeight(0, 900, 72.dp)) // a rest day sits on the baseline
        assertEquals(0.dp, activityBarHeight(null, 900, 72.dp))
        assertEquals(72.dp, activityBarHeight(1200, 900, 72.dp)) // never past the plot
    }

    @Test fun ticksDefaultDayEveryThreeHours() {
        assertEquals(listOf(6, 9, 12, 15, 18, 21, 24), hourTicks(360, 1080).map { it.second })
        assertEquals("24", hourTickText(24))
        assertEquals("03", hourTickText(27))
    }

    @Test fun ticksFollowALateDay() {
        // 10:06 wake to 03:01 bed
        assertEquals(listOf("12", "15", "18", "21", "24", "03"), hourTicks(606, 1015).map { hourTickText(it.second) })
        assertEquals("18:33", hourLabel(0.5f, 606, 1015))
    }

    @Test fun ticksHourlyWhenAllowed() {
        assertEquals((6..24).toList(), hourTicks(360, 1080, 1080 / 60 + 2).map { it.second })
    }

    @Test fun timelineWidthAndInitialScroll() {
        assertEquals(1f, timelineWidthFactor(240), 1e-6f)
        assertEquals(16f / 6f, timelineWidthFactor(960), 1e-4f)
        assertEquals(4f, timelineWidthFactor(1440), 1e-6f)
        assertEquals(5f, timelineWidthFactor(2400), 1e-6f)
        // now a third into a 300px viewport of 800px content
        assertEquals(300, initialScrollPx(0.5f, 800f, 300f))
        assertEquals(0, initialScrollPx(0.05f, 800f, 300f))
        assertEquals(500, initialScrollPx(1f, 800f, 300f))
        assertEquals(0, initialScrollPx(null, 800f, 300f))
    }

    @Test fun packLabelsUsesSecondRowThenDrops() {
        assertEquals(listOf(0, 1, 0, null), packLabels(listOf(0f, 5f, 50f, 8f), listOf(40f, 40f, 30f, 10f), 6f, 2))
        assertEquals(listOf(0, null), packLabels(listOf(0f, 20f), listOf(30f, 30f), 4f, 1))
    }

    @Test fun curveInterpolates() {
        assertEquals(0.25f, curveYAt(listOf(0f to 0f, 1f to 1f), 0.25f)!!, 1e-6f)
        assertEquals(1f, curveYAt(listOf(0f to 0f, 1f to 1f), 2f)!!, 1e-6f)
        assertNull(curveYAt(emptyList(), 0.5f))
    }

    @Test fun tapNearScrubberClears() {
        assertNull(toggleScrub(0.5f, 0.51f, 300f, 16f))
        assertEquals(0.8f, toggleScrub(0.5f, 0.8f, 300f, 16f)!!, 1e-6f)
    }

    @Test fun sparklineHelpers() {
        assertEquals(2, nearestIndex(100f, 5, 208f, 8f, 0f))
        assertEquals(0, nearestIndex(100f, 1, 208f, 8f, 0f))
        assertEquals("Today", daysAgoLabel(29, 30))
        assertEquals("Yesterday", daysAgoLabel(28, 30))
        assertEquals("47", sparkValue(47f, 0f))
        assertEquals("58", sparkValue(58.4f, 14f))
    }

    @Test fun sparklineTicksSpreadFirstToLast() {
        assertEquals(listOf(0, 10, 19, 29), tickIndices(30))
        assertEquals(listOf(0, 1, 2), tickIndices(3))
        assertEquals(emptyList<Int>(), tickIndices(0))
    }

    @Test fun activityScaleFollowsTheBusiestDayAndBudgetOnlyWhenReached() {
        fun days(vararg p: Int?) = p.mapIndexed { i, v -> io.github.srejitk.elio.ui.state.ActivityDayUi("d$i", java.time.LocalDate.of(2026, 10, 15 + i), v, i == p.lastIndex) }
        val quiet = days(0, null, 13, 170)
        assertEquals(170, activityScale(quiet))
        assertEquals(false, budgetMarkerShown(quiet, 300)) // no lonely line far above tiny bars
        assertEquals(true, budgetMarkerShown(days(320, 100), 300))
        assertEquals(1, activityScale(days(null, 0)))
        assertEquals("d1 nothing recorded", activityDayDescription(quiet[1]))
        assertEquals("d0 rest day", activityDayDescription(quiet[0]))
        assertEquals("d3 170 pts", activityDayDescription(quiet[3]))
    }

    @Test fun regularityTapIndex() {
        assertNull(rowIndexAt(10f, 20f, 24f, 14))
        assertEquals(0, rowIndexAt(21f, 20f, 24f, 14))
        assertEquals(1, rowIndexAt(44f, 20f, 24f, 14))
        assertEquals(13, rowIndexAt(20f + 24f * 14 - 1f, 20f, 24f, 14))
        assertNull(rowIndexAt(20f + 24f * 14 + 1f, 20f, 24f, 14))
        assertEquals(31f, wakeAfter(23f, 7f), 0f)
        assertEquals(34f, wakeAfter(27f, 10f), 0f)
    }

    @Test fun energyDescriptionListsWindowsAndMarkers() {
        val w = { k: WindowKind, l: String, a: Float, b: Float -> WindowUi(k, l, a, b) }
        val strip = EnergyStripUi("Energy", emptyList(), null,
            listOf(w(WindowKind.WARMING_UP, "Morning peak", 0.1f, 0.3f), w(WindowKind.WARMING_UP, "Gone", 0.5f, 0.5f)),
            listOf(0.2f), 0.4f, 0.9f, "")
        assertEquals("Energy forecast. Morning peak 07:48 to 11:24. Coffee at 09:36. Last coffee by 13:12. Bed 22:12.", energyStripDescription(strip))
        assertEquals("Energy forecast.", energyStripDescription(EnergyStripUi("E", emptyList(), null, emptyList(), emptyList(), null, null, "")))
    }

    @Test fun descriptionMentionsTheFaintWithoutCoffeeLineOnlyWhenThereIsOne() {
        val line = listOf(0f to .2f, .5f to .6f, 1f to .3f)
        fun strip(baseline: List<Pair<Float, Float>>) = EnergyStripUi("E", line, null, emptyList(), listOf(0.2f), null, null, "", baseline = baseline)
        assertEquals("Energy forecast. A faint line shows energy without coffee. Coffee at 09:36.", energyStripDescription(strip(line)))
        assertEquals("Energy forecast. Coffee at 09:36.", energyStripDescription(strip(emptyList())))
    }

    @Test fun baselineIsDrawnOnlyWhereItPartsFromTheCurve() {
        val curve = listOf(0f to .2f, .2f to .4f, .4f to .8f, .6f to .5f, .8f to .3f, 1f to .1f)
        // same until x .2, apart at .4 and .6, the same again from .8
        val base = listOf(0f to .2f, .2f to .4f, .4f to .5f, .6f to .3f, .8f to .3f, 1f to .1f)
        // from the last point that still meets the curve to the first that meets it again: the line leaves and rejoins it
        assertEquals(listOf(.2f to .4f, .4f to .5f, .6f to .3f, .8f to .3f), baselineSpan(curve, base))
        assertEquals(emptyList<Pair<Float, Float>>(), baselineSpan(curve, curve))
        assertEquals(emptyList<Pair<Float, Float>>(), baselineSpan(curve, emptyList()))
        // a gap under the threshold is not a gap
        assertEquals(emptyList<Pair<Float, Float>>(), baselineSpan(curve, curve.map { it.first to it.second - 0.001f }))
        // apart from the first point: no point before it to start from
        assertEquals(listOf(0f to .9f, .2f to .4f), baselineSpan(base, base.mapIndexed { i, p -> if (i == 0) p.first to .9f else p }))
    }

    @Test fun caffeineDescriptionNamesPeakAndLateSteps() {
        val pts = listOf(CaffeinePoint(0.1f, 0f), CaffeinePoint(0.2f, 95f), CaffeinePoint(0.6f, 20f))
        assertEquals("Caffeine in body peaks at 95 mg around 09:36. Getting late from 10:30, too late for sleep from 15:00.",
            caffeineDescription(pts, 0.25f, 0.5f, 360, 1080))
        assertEquals("No caffeine logged today.", caffeineDescription(emptyList(), 0.3f, 0.5f, 360, 1080))
    }

    @Test fun lateCurveIsSplitAtBedForDrawing() {
        val curve = listOf(0f to .2f, .4f to .8f, .6f to .5f, .8f to .3f, 1f to .1f)
        val (up, after) = splitAtBed(curve, .6f)
        assertEquals(listOf(0f to .2f, .4f to .8f, .6f to .5f), up)
        // the late piece starts where the first ends, so the line is unbroken
        assertEquals(listOf(.6f to .5f, .8f to .3f, 1f to .1f), after)
        // no bed marker: all of it is the day up to bed; a bed before the curve starts: all of it is late
        assertEquals(curve to emptyList<Pair<Float, Float>>(), splitAtBed(curve, null))
        assertEquals(emptyList<Pair<Float, Float>>() to curve, splitAtBed(curve, -1f))
        // a curve that ends at bed has nothing after it
        assertEquals(curve to emptyList<Pair<Float, Float>>(), splitAtBed(curve, 1f))
    }
}
