package io.github.srejitk.elio.ui.screens.after

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.ui.components.ZONE_MIX
import io.github.srejitk.elio.ui.components.inkOn
import io.github.srejitk.elio.ui.components.zoneShade
import io.github.srejitk.elio.ui.state.AfterState
import io.github.srejitk.elio.ui.state.SessionCost
import io.github.srejitk.elio.ui.state.TracePoint
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.MotionTokens

/** Shown across the lanes when the session has zone time but no heart rate line to draw. */
internal const val NO_TRACE = "No heart rate from the strap"

/** Label on a gap in the line wide enough to hold it. */
internal const val GAP_LABEL = "no heart rate"

private const val LANE_DP = 24
private const val CELL_DP = 64
private const val TOP_DP = 18 // room for the scrub readout above the lanes

/** "Z2 · 131 bpm at 9:20": what one moment of the session was. */
internal fun scrubLabel(p: TracePoint, zone: Int?): String =
    if (p.bpm == null) "No heart rate at ${zoneClock(p.sec)}" else "${p.bpm} bpm · Z${zone ?: "?"} at ${zoneClock(p.sec)}"

/** The zone (1..5) [bpm] falls in, from the user's [ranges]. */
internal fun zoneOf(bpm: Int, ranges: List<IntRange>): Int = ranges.indexOfFirst { bpm in it }.let { if (it < 0) (if (bpm < ranges[0].first) 1 else 5) else it + 1 }

/**
 * Time in each zone, Z5 at the top to Z1: the zone's range in bpm, a bar of its share of the longest zone in the zone's
 * shade, and its time. Zones 2 to 4 (the plan) sit on a green track. [zoneRanges] and [noHr] default from the state; the
 * bars grow in, and snap to full with reduced motion.
 */
@Composable
internal fun ZoneLanes(state: AfterState, modifier: Modifier = Modifier, ramp: List<Color>? = null, noHr: Boolean = false) {
    val c = ElioTheme.colors
    val colors = ramp ?: zoneColors(state.activity)
    val maxSec = (state.zoneSecs.maxOrNull() ?: 0).coerceAtLeast(1)
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val described = (1..5).joinToString(", ") { z -> "zone $z ${zoneClock(state.zoneSecs.getOrElse(z - 1) { 0 })}" }
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Time in each zone: $described" }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((i, z) in (5 downTo 1).withIndex()) {
            val sec = state.zoneSecs.getOrElse(z - 1) { 0 }
            val inPlan = z in 2..4
            val grow = rememberGrow(200 + i * 60)
            Row(Modifier.fillMaxWidth().heightIn(min = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Z$z", Modifier.width((22 * scale).dp), style = EbType.label.copy(fontWeight = FontWeight.Bold), color = if (inPlan) c.okInk else c.text2, maxLines = 1)
                Text(laneRange(state, z), Modifier.width((66 * scale).dp), style = EbType.label.copy(fontSize = 11.sp), color = c.text2, maxLines = 1)
                Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(if (inPlan) c.onTargetTint else c.sunk)) {
                    Box(Modifier.fillMaxWidth(sec.toFloat() / maxSec * grow).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(colors[z - 1]))
                }
                Text(if (noHr) "\u2014" else zoneClock(sec), Modifier.width((38 * scale).dp), style = EbType.label.copy(fontWeight = FontWeight.SemiBold),
                    color = if (sec > 0) c.text1 else c.text3, textAlign = TextAlign.End, maxLines = 1)
            }
        }
    }
}

/** The five zone colours for [a]: table tennis light uses its fixed ramp, everything else the formula. */
@Composable
internal fun zoneColors(a: io.github.srejitk.elio.engine.Activity): List<Color> {
    val c = ElioTheme.colors
    val ac = c.activity(a)
    return if (!c.isDark && a == io.github.srejitk.elio.engine.Activity.TABLE_TENNIS) ColorMath.ttLightRamp
    else ColorMath.zoneRamp(ac.fill, ac.ink, c.card, c.isDark)
}

private fun laneRange(s: AfterState, z: Int): String {
    s.zoneRanges.getOrNull(z - 1)?.let { return it }
    val r = s.zoneBpm?.takeIf { it.size == 5 } ?: return ""
    return when (z) { 1 -> "under ${r[1].first}"; 5 -> "${r[4].first} and up"; else -> "${r[z - 1].first}\u2013${r[z - 1].last}" }
}

/** 0 to 1 after [delayMs]; 1 at once with reduced motion. */
@Composable
internal fun rememberGrow(delayMs: Int): Float {
    val off = LocalAnimationsOff.current
    val p = remember { Animatable(if (off) 1f else 0f) }
    LaunchedEffect(off) { if (off) p.snapTo(1f) else p.animateTo(1f, tween(800, delayMs, MotionTokens.GROW_EASING)) }
    return p.value
}

/** Runs of null points as (from, to) seconds: where the strap or watch was not reading. */
internal fun gaps(trace: List<TracePoint>, durationSec: Int): List<Pair<Int, Int>> {
    if (trace.isEmpty()) return emptyList()
    val out = mutableListOf<Pair<Int, Int>>()
    var from: Int? = null
    trace.forEachIndexed { i, p ->
        // each point stands for the half window either side of it
        val half = if (trace.size > 1) ((trace.getOrNull(1)?.sec ?: 0) - trace[0].sec) / 2 else durationSec / 2
        if (p.bpm == null && from == null) from = (p.sec - half).coerceAtLeast(0)
        val open = from
        if (p.bpm != null && open != null) { out += open to (p.sec - half).coerceAtLeast(0); from = null }
        val still = from
        if (i == trace.lastIndex && still != null) out += still to durationSec
    }
    return out
}

/**
 * The session inside today's budget: earlier spending in grey, this session in its zone shades, what is left dashed.
 * Past the budget the bar rescales to hold everything and a tick marks where the budget ended.
 */
@Composable
internal fun CostBar(state: AfterState, cost: SessionCost, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    val a = c.activity(state.activity)
    val measurer = rememberTextMeasurer()
    val used = cost.earlierPts + state.spentPts
    val scaleTo = maxOf(cost.dayPts, used).coerceAtLeast(1)
    val overDay = used - cost.dayPts
    val left = (cost.dayPts - used).coerceAtLeast(0)
    Canvas(modifier.fillMaxWidth().height(44.dp).semantics {
        contentDescription = "Earlier ${Format.count(cost.earlierPts)} pts, this session ${Format.count(state.spentPts)}, " +
            if (overDay > 0) "${Format.count(overDay)} past today's ${Format.count(cost.dayPts)}" else "${Format.count(left)} left of ${Format.count(cost.dayPts)}"
    }) {
        val u = 1.dp.toPx(); val w = size.width; val bh = 22 * u
        fun dx(p: Float) = p / scaleTo * w
        val r = CornerRadius(8 * u)
        drawRoundRect(a.tint.copy(alpha = .5f), Offset.Zero, Size(dx(cost.dayPts.toFloat()), bh), r)
        drawRoundRect(c.text2.copy(alpha = .45f), Offset.Zero, Size(dx(cost.dayPts.toFloat()), bh), r,
            style = Stroke(u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 3 * u))))
        clipRect(0f, 0f, w, bh) {
            drawRoundRect(c.track, Offset.Zero, Size(dx(cost.earlierPts.toFloat()), bh), r)
            var x = dx(cost.earlierPts.toFloat())
            val total = cost.slices.sumOf { it.pts.toDouble() }.toFloat().coerceAtLeast(1f)
            cost.slices.forEach { s ->
                val sw = s.pts / total * dx(state.spentPts.toFloat())
                drawRect(zoneShade(a, s.zone, c.track, c.text2), Offset(x, 0f), Size(sw + .6f, bh))
                x += sw
            }
        }
        if (overDay > 0) {
            val tx = dx(cost.dayPts.toFloat())
            drawLine(c.text1, Offset(tx, -5 * u), Offset(tx, bh + 5 * u), 2 * u, StrokeCap.Round)
        }
        // three labels on one row: each keeps clear of the others, and the middle one drops when there is no room
        val st = EbType.label.copy(color = c.text2)
        val earlier = measurer.measure("Earlier ${Format.count(cost.earlierPts)}", st)
        val rightText = if (overDay > 0) "${Format.count(overDay)} past today" else "${Format.count(left)} left"
        val right = measurer.measure(rightText, st.copy(color = if (overDay > 0) c.text1 else c.text2))
        val mid = measurer.measure("This session", st.copy(color = c.text1, fontWeight = FontWeight.SemiBold))
        val baseY = bh + 6 * u
        drawText(earlier, topLeft = Offset(0f, baseY))
        drawText(right, topLeft = Offset(w - right.size.width, baseY))
        val minX = earlier.size.width + 8 * u; val maxX = w - right.size.width - 8 * u - mid.size.width
        if (maxX >= minX) {
            val want = dx(cost.earlierPts + state.spentPts / 2f) - mid.size.width / 2f
            drawText(mid, topLeft = Offset(want.coerceIn(minX, maxX), baseY))
        }
    }
}

private fun DrawScope.text(m: TextMeasurer, t: String, st: TextStyle, x: Float, y: Float, right: Boolean = false, center: Boolean = false) {
    val r = m.measure(t, st)
    drawText(r, topLeft = Offset(if (right) x - r.size.width else x, if (center) y - r.size.height / 2f else y))
}

/**
 * Text on a small pill in [halo], so a line under it does not cut through the letters. A stroked copy of the text
 * smeared the glyphs, so the backing is a shape.
 */
private fun DrawScope.haloText(m: TextMeasurer, t: String, st: TextStyle, x: Float, y: Float, halo: Color, u: Float, left: Boolean = false) {
    val r = m.measure(t, st)
    val tl = Offset(if (left) x else x - r.size.width / 2f, y - r.size.height / 2f)
    drawRoundRect(halo, Offset(tl.x - 3 * u, tl.y), Size(r.size.width + 6 * u, r.size.height.toFloat()), CornerRadius(4 * u))
    drawText(r, topLeft = tl)
}

/** A rectangle of diagonal hatching: time with no heart rate. */
private fun DrawScope.hatch(at: Offset, size: Size, fill: Color, line: Color, u: Float) {
    drawRect(fill, at, size)
    clipRect(at.x, at.y, at.x + size.width, at.y + size.height) {
        var x = at.x - size.height
        while (x < at.x + size.width) {
            drawLine(line, Offset(x, at.y + size.height), Offset(x + size.height, at.y), 1.5f * u)
            x += 6 * u
        }
    }
}
