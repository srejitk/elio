package io.github.srejitk.elio.ui.components

import io.github.srejitk.elio.ui.state.Segment

/** Pure geometry for the chart composables, JVM-testable. */
object ChartMath {
    const val TINY_SEGMENT_MIN_PX = 8f
    val ZONE_LABELS = listOf("Z1", "Z2", "Z3", "Z4", "Z5")

    /**
     * Widths proportional to pts across totalPx minus the gaps between segments.
     * Segments with pts > 0 never go below 8px; the rest share what remains. Zero pts gets 0.
     * A zero total returns all zeros.
     */
    fun segmentWidths(segments: List<Segment>, totalPx: Float, gapPx: Float): List<Float> {
        val n = segments.size
        if (n == 0) return emptyList()
        val avail = (totalPx - gapPx * (n - 1)).coerceAtLeast(0f)
        val pts = segments.map { it.pts.coerceAtLeast(0).toFloat() }
        if (pts.sum() <= 0f) return List(n) { 0f }
        val widths = FloatArray(n)
        val pinned = BooleanArray(n)
        for (i in 0 until n) if (pts[i] == 0f) pinned[i] = true
        repeat(n) {
            var remaining = avail
            var freePts = 0f
            for (i in 0 until n) {
                if (pinned[i]) remaining -= widths[i] else freePts += pts[i]
            }
            if (freePts <= 0f) return@repeat
            var changed = false
            for (i in 0 until n) {
                if (!pinned[i]) {
                    val w = pts[i] / freePts * remaining.coerceAtLeast(0f)
                    if (w < TINY_SEGMENT_MIN_PX) {
                        widths[i] = minOf(TINY_SEGMENT_MIN_PX, avail)
                        pinned[i] = true
                        changed = true
                    }
                }
            }
            if (!changed) {
                for (i in 0 until n) if (!pinned[i]) widths[i] = pts[i] / freePts * remaining.coerceAtLeast(0f)
                return widths.toList()
            }
        }
        return widths.toList()
    }

    /** Fraction of the plot for a night bar whose axis starts at baseMin and ends at topMin. */
    fun nightFraction(minutes: Int, baseMin: Int, topMin: Int): Float {
        if (topMin <= baseMin) return 0f
        return ((minutes - baseMin).toFloat() / (topMin - baseMin)).coerceIn(0f, 1f)
    }

    /** Maps values to 0..1 with 1 = min (top of chart is drawn by the caller as 1 - y). Flat input gives 0.5. */
    fun normalise(values: List<Float>, lo: Float, hi: Float): List<Float> {
        if (hi <= lo) return values.map { 0.5f }
        return values.map { 1f - ((it - lo) / (hi - lo)).coerceIn(0f, 1f) }
    }

    fun xAt(fraction: Float, widthPx: Float): Float = fraction.coerceIn(0f, 1f) * widthPx
}
