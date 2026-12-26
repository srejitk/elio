package io.github.srejitk.elio.ui.components

import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.Segment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartMathTest {
    private fun seg(pts: Int) = Segment(Activity.WALK, pts, false)

    @Test fun proportionalWidthsFillTheBarMinusGaps() {
        val w = ChartMath.segmentWidths(listOf(seg(60), seg(560), seg(280)), 330f, 4f)
        assertEquals(330f - 8f, w.sum(), 0.01f)
        assertEquals(21.5f, w[0], 0.2f)
        assertEquals(200.4f, w[1], 0.2f)
        assertEquals(100.2f, w[2], 0.2f)
    }

    @Test fun tinySegmentMinWidth() {
        val w = ChartMath.segmentWidths(listOf(seg(1), seg(500), seg(499)), 330f, 4f)
        assertEquals(8f, w[0], 0.001f)
        assertEquals(322f, w.sum(), 0.01f)
        assertTrue(w[1] > w[0] && w[2] > w[0])
    }

    @Test fun zeroTotal() {
        val w = ChartMath.segmentWidths(listOf(seg(0), seg(0)), 330f, 4f)
        assertEquals(listOf(0f, 0f), w)
        assertEquals(emptyList<Float>(), ChartMath.segmentWidths(emptyList(), 330f, 4f))
    }

    @Test fun zeroPtsSegmentAmongOthersGetsNoWidth() {
        val w = ChartMath.segmentWidths(listOf(seg(0), seg(100)), 100f, 4f)
        assertEquals(0f, w[0], 0.001f)
        assertEquals(96f, w[1], 0.01f)
    }

    @Test fun singleSegmentTakesAll() {
        assertEquals(listOf(330f), ChartMath.segmentWidths(listOf(seg(5)), 330f, 4f))
    }

    @Test fun zoneIndexIsBoundedAndLabelled() {
        assertEquals(listOf("Z1", "Z2", "Z3", "Z4", "Z5"), ChartMath.ZONE_LABELS)
    }

    @Test fun nightBarFractionsCapAtPlot() {
        // bars start at 6h: 7h 20 asleep => (440-360)/(480-360)
        assertEquals(80f / 120f, ChartMath.nightFraction(440, 360, 480), 0.001f)
        assertEquals(0f, ChartMath.nightFraction(300, 360, 480), 0f)
        assertEquals(1f, ChartMath.nightFraction(600, 360, 480), 0f)
    }

    @Test fun sparklineYNormalisesAndHandlesFlat() {
        assertEquals(listOf(1f, 0f), ChartMath.normalise(listOf(0f, 10f), 0f, 10f))
        assertEquals(listOf(0.5f, 0.5f), ChartMath.normalise(listOf(5f, 5f), 5f, 5f))
    }

    @Test fun xAtMapsFractionToPixels() {
        assertEquals(50f, ChartMath.xAt(0.5f, 100f), 0f)
        assertEquals(100f, ChartMath.xAt(2f, 100f), 0f)
        assertEquals(0f, ChartMath.xAt(-1f, 100f), 0f)
    }
}
