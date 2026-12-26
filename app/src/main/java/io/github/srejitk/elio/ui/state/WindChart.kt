package io.github.srejitk.elio.ui.state

import java.time.Instant
import java.time.ZoneId

/** An hour label on the Wind down chart, at [frac] (0..1) across the plot. */
data class WindTick(val frac: Float, val label: String)

/**
 * The window and scale of the Wind down chart: [startMs]..[endMs] across, [lo]..[hi] up, and where the Now marker sits
 * ([nowFrac] null when now is outside the window).
 */
data class WindFrame(
    val startMs: Long, val endMs: Long, val lo: Double, val hi: Double, val nowFrac: Float?, val ticks: List<WindTick>,
) {
    /** Across the plot, clamped to 0..1 so nothing draws outside it. */
    fun x(ms: Long): Float = ((ms - startMs).toDouble() / (endMs - startMs)).toFloat().coerceIn(0f, 1f)

    /** Up the plot, clamped to 0..1. */
    fun y(v: Double): Float = ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)

    fun inWindow(ms: Long) = ms in startMs..endMs
}

object WindChart {
    private const val HOUR = 3_600_000L
    private const val MIN_WIDTH = 3 * HOUR
    private const val HEADROOM = 0.08

    fun frame(c: WindChartData): WindFrame {
        val start = minOf(c.nowMs - HOUR, c.windDownMs - 2 * HOUR)
        var end = c.lightsOutMs + HOUR / 2
        if (end - start < MIN_WIDTH) end = start + MIN_WIDTH
        val inside = c.curve.filter { it.atMs in start..end }.map { it.alertness }
        var lo = inside.minOrNull() ?: 0.0
        var hi = inside.maxOrNull() ?: 1.0
        val span = if (hi - lo < 1e-9) 1.0 else hi - lo
        lo -= span * HEADROOM
        hi += span * HEADROOM
        if (hi - lo < 1e-9) hi = lo + 1.0
        val nowFrac = if (c.nowMs in start..end) ((c.nowMs - start).toDouble() / (end - start)).toFloat() else null
        // an hour label every hour for a short window, thinning out as it widens
        val width = end - start
        val step = when { width <= 6 * HOUR -> 1; width <= 12 * HOUR -> 2; else -> 3 }
        val zone = ZoneId.of(c.zoneId)
        val ticks = mutableListOf<WindTick>()
        var t = Instant.ofEpochMilli(start).atZone(zone).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli()
        while (t <= end) {
            val h = Instant.ofEpochMilli(t).atZone(zone).hour
            if (t >= start && h % step == 0) ticks += WindTick(((t - start).toDouble() / width).toFloat(), "%02d".format(h))
            t += HOUR
        }
        return WindFrame(start, end, lo, hi, nowFrac, ticks)
    }

    /** The curve's alertness at [ms], straight between its two neighbours; the nearest end outside it; null for no curve. */
    fun valueAt(curve: List<ChartPoint>, ms: Long): Double? {
        if (curve.isEmpty()) return null
        val after = curve.indexOfFirst { it.atMs >= ms }
        if (after < 0) return curve.last().alertness
        if (after == 0) return curve.first().alertness
        val a = curve[after - 1]; val b = curve[after]
        if (b.atMs == a.atMs) return b.alertness
        return a.alertness + (b.alertness - a.alertness) * (ms - a.atMs).toDouble() / (b.atMs - a.atMs)
    }
}
