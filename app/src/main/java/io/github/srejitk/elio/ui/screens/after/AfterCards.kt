package io.github.srejitk.elio.ui.screens.after

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.Eyebrow
import io.github.srejitk.elio.ui.components.growFromBaseline
import io.github.srejitk.elio.ui.state.AfterOutcome
import io.github.srejitk.elio.ui.state.AfterState
import io.github.srejitk.elio.ui.state.MeaningIcon
import io.github.srejitk.elio.ui.state.MeaningRowUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.MotionTokens
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun noHrText(s: AfterState): String {
    val base = "No heart rate was recorded: the strap wasn\u2019t found and the watch had nothing for this time. Points are estimated from time"
    val min = s.durationMin?.takeIf { it > 0 } ?: return "$base."
    val rate = s.spentPts / min.toFloat()
    val shown = if (rate % 1f == 0f) rate.toInt().toString() else Format.oneDecimal(rate)
    return "$base, $shown a minute for ${s.activity.name.lowercase().replace('_', ' ')}."
}
private const val TRACE_LO = 95
private const val TRACE_HI = 185
private const val PLOT_H = 96
private const val MAX_BARS = 75

private fun eyebrowOf(o: AfterOutcome, removed: Boolean) = when {
    removed -> "Removed · Restore keeps it"
    o == AfterOutcome.NO_HR -> "Saved · points estimated"
    o == AfterOutcome.OVER_PLAN -> "Saved · over the plan"
    else -> "Saved · inside the plan"
}

/** Diagonal hatching over [size]: time with nothing measured. */
private fun DrawScope.hatchLines(color: Color, w: Float = size.width, h: Float = size.height) {
    val u = 1.dp.toPx()
    clipRect(0f, 0f, w, h) {
        var x = -h
        while (x < w) { drawLine(color, Offset(x, h), Offset(x + h, 0f), 1.5f * u); x += 6 * u }
    }
}

/** Places the child with its [fraction] of its own width left of [at] (a 0..1 share of the parent's width). */
private fun Modifier.atShare(at: Float, fraction: Float) = layout { m, cs ->
    val p = m.measure(Constraints(maxWidth = Constraints.Infinity))
    layout(cs.maxWidth, p.height) { p.place((cs.maxWidth * at - p.width * fraction).roundToInt().coerceAtLeast(0), 0) }
}

/**
 * The result: tinted card (radius 32; caffeine tint over the plan), eyebrow, title, the points counting up against the
 * plan, a zone ribbon with a "Plan" tick and the cost line. [planPts] defaults to the "of N" in the state's plan line.
 */
@Composable
fun ResultHero(state: AfterState, removed: Boolean, planPts: Int? = null) {
    val c = ElioTheme.colors
    val over = state.outcome == AfterOutcome.OVER_PLAN
    val noHr = state.outcome == AfterOutcome.NO_HR
    val tint = if (over) c.caffeine.tint else c.okTint
    val ink = if (over) c.caffeine.ink else c.okInk
    val plan = planPts ?: Regex("of (\\d[\\d,]*)").find(state.planLine)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
    val pts = state.spentPts
    val off = LocalAnimationsOff.current
    val anim = remember { Animatable(if (off) 1f else 0f) }
    LaunchedEffect(off, pts) { if (off) anim.snapTo(1f) else { anim.snapTo(0f); anim.animateTo(1f, tween(1100, easing = MotionTokens.GROW_EASING)) } }
    val shown = if (off) pts else (pts * anim.value.coerceIn(0f, 1f)).roundToInt()
    val ramp = zoneColors(state.activity)
    val zoned = state.zoneSecs.sum().coerceAtLeast(1)
    val scale = max(plan ?: pts, pts).coerceAtLeast(1) * 1.06f
    val line = state.cost?.line ?: state.planLine
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(tint).padding(20.dp)
            .semantics { contentDescription = "Result" },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Eyebrow(eyebrowOf(state.outcome, removed), ink)
        Text(state.title, style = EbType.heroHeadline, color = c.text1)
        Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            Text(Format.count(shown), style = EbType.numeralResult, color = c.text1, maxLines = 1, softWrap = false)
            Text(if (plan != null) "pts of ${Format.count(plan)} planned" else "pts", Modifier.padding(bottom = 6.dp), style = EbType.bodyLarge.copy(fontSize = 15.sp), color = c.text2Strong)
        }
        Box(Modifier.fillMaxWidth().height(40.dp)) {
            Row(
                Modifier.padding(top = 4.dp).fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))
                    .background(if (c.isDark) Color.Black.copy(alpha = .32f) else Color.White.copy(alpha = .65f)),
            ) {
                val segs = if (noHr) listOf(1 to pts.toFloat()) else (1..5).map { z -> z to pts * state.zoneSecs.getOrElse(z - 1) { 0 } / zoned.toFloat() }.filter { it.second > 0f }
                for ((z, v) in segs) {
                    val w = (v / scale).coerceIn(0.001f, 1f)
                    val m = if (noHr) Modifier.drawBehind { hatchLines(c.text3.copy(alpha = .5f)) }.background(c.text3.copy(alpha = .35f)) else Modifier.background(ramp[z - 1])
                    Box(Modifier.weight(w, fill = true).fillMaxSize().then(m))
                }
                Box(Modifier.weight((1f - segs.sumOf { (it.second / scale).toDouble() }.toFloat()).coerceAtLeast(0.001f)))
            }
            if (plan != null) {
                val at = (plan / scale).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(22.dp).atShare(at, .5f)) { Box(Modifier.size(2.dp, 22.dp).clip(RoundedCornerShape(1.dp)).background(c.text1)) }
                Text("Plan · ${Format.count(plan)}", Modifier.padding(top = 22.dp).fillMaxWidth().atShare(at, if (at > .85f) .85f else .5f),
                    style = EbType.label.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = c.text1, maxLines = 1, softWrap = false)
            }
        }
        Text(line, style = EbType.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), color = c.text2Strong)
    }
}

private fun bucketBars(trace: List<Int?>): List<Int?> {
    if (trace.isEmpty()) return emptyList()
    val per = ceil(trace.size / MAX_BARS.toFloat()).toInt().coerceAtLeast(1)
    return trace.chunked(per).map { g ->
        val v = g.filterNotNull()
        if (v.size * 2 < min(per, g.size)) null else v.average().roundToInt()
    }
}

private fun clockPlus(label: String?, sec: Int): String? {
    val p = label?.split(":")?.takeIf { it.size == 2 } ?: return null
    val m = ((p[0].toIntOrNull() ?: return null) * 60 + (p[1].toIntOrNull() ?: return null) + sec / 60).let { (it % 1440 + 1440) % 1440 }
    return "%02d:%02d".format(m / 60, m % 60)
}

/**
 * Heart rate card: zone-coloured bars growing from the baseline over dashed bpm ticks, the strap gap hatched and named,
 * clock ticks under it, then "Time in each zone" lanes. Without heart rate the plot is a sunk box.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeartTraceCard(state: AfterState) {
    val c = ElioTheme.colors
    val ramp = zoneColors(state.activity)
    val measurer = rememberTextMeasurer()
    val bars = bucketBars(state.traceBpm)
    val hasHr = state.outcome != AfterOutcome.NO_HR && bars.any { it != null }
    val bounds = state.zoneBpm?.takeIf { it.size == 5 }?.let { r -> (1..4).map { r[it].first } } ?: listOf(125, 137, 150, 162)
    fun zoneOf(b: Int) = bounds.count { b >= it } + 1
    fun yOf(b: Int) = ((b - TRACE_LO).toFloat() / (TRACE_HI - TRACE_LO)).coerceIn(0f, 1f) * PLOT_H
    val avg = state.avgBpm; val peak = state.peakBpm
    val aria = "Heart rate over ${state.durationSec / 60} minutes" + (avg?.let { ", average $it" } ?: "") + (peak?.let { ", peak $it beats a minute" } ?: "") +
        (state.gapLabel?.let { ". $it" } ?: "")
    val nulls = bars.indices.filter { bars[it] == null }
    val ticks = listOf(0, 15, 30).filter { it * 60 < state.durationSec }.map { it * 60 } + state.durationSec
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.heart_rate), Modifier.weight(1f), style = EbType.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = c.text1)
            Text(stringResource(R.string.coloured_by_zone), style = EbType.label, color = c.text2)
        }
        if (hasHr) {
            Box(Modifier.fillMaxWidth().height((PLOT_H + 24).dp).semantics { contentDescription = aria }) {
                Canvas(Modifier.fillMaxSize()) {
                    val u = 1.dp.toPx(); val left = 32 * u
                    val st = EbType.label.copy(fontSize = 10.sp, color = c.text3)
                    bounds.forEach { v ->
                        val y = (PLOT_H - yOf(v)) * u
                        val m = measurer.measure(v.toString(), st)
                        drawText(m, topLeft = Offset(left - 6 * u - m.size.width, y - m.size.height / 2f))
                        drawLine(c.grid, Offset(left, y), Offset(size.width, y), u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 3 * u)))
                    }
                    val xs = ticks.map { left + it.toFloat() / state.durationSec.coerceAtLeast(1) * (size.width - left) }
                    ticks.forEachIndexed { i, sec ->
                        val m = measurer.measure(clockPlus(state.startLabel, sec) ?: return@forEachIndexed, st)
                        val x = when (i) { 0 -> xs[i]; ticks.lastIndex -> xs[i] - m.size.width; else -> xs[i] - m.size.width / 2f }
                        drawText(m, topLeft = Offset(x, (PLOT_H + 4) * u))
                    }
                }
                Row(Modifier.padding(start = 32.dp).fillMaxWidth().height(PLOT_H.dp).align(Alignment.TopStart), horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.Bottom) {
                    bars.forEachIndexed { i, b ->
                        val shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)
                        if (b == null) Box(Modifier.weight(1f).fillMaxSize().drawBehind { hatchLines(c.hatch) }.growFromBaseline(i))
                        else Box(Modifier.weight(1f).height(max(3f, yOf(b)).dp).clip(shape).background(ramp[zoneOf(b) - 1]).growFromBaseline(i))
                    }
                }
                val gap = state.gapLabel
                if (gap != null && nulls.isNotEmpty()) {
                    val mid = (nulls.first() + nulls.last() + 1) / 2f / bars.size
                    Canvas(Modifier.fillMaxSize()) {
                        val u = 1.dp.toPx(); val left = 32 * u
                        val m = measurer.measure(gap, EbType.label.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.text2))
                        val x = (left + mid * (size.width - left) - m.size.width / 2f).coerceIn(left, size.width - m.size.width - 5 * u)
                        drawRoundRect(c.card, Offset(x - 5 * u, 8 * u), Size(m.size.width + 10 * u, m.size.height.toFloat()), androidx.compose.ui.geometry.CornerRadius(4 * u))
                        drawText(m, topLeft = Offset(x, 8 * u))
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.sunk).padding(14.dp)) {
                Text(noHrText(state), style = EbType.body.copy(lineHeight = 20.sp), color = c.text2Strong)
            }
        }
        Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(stringResource(R.string.time_in_each_zone_bpm), Modifier.weight(1f), style = EbType.label.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = c.text1)
                Text(stringResource(R.string.plan_zones_2_4), style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = c.okInk)
            }
            ZoneLanes(state, ramp = ramp, noHr = !hasHr)
        }
    }
}

/** "Today, with this session": earlier spending, this session in its green, what is left hatched (amber when over). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayWithSessionCard(state: AfterState) {
    val c = ElioTheme.colors
    val earlier = state.earlierPts ?: 0
    val budget = (state.budgetPts ?: (earlier + state.spentPts)).coerceAtLeast(1)
    val pts = state.spentPts
    val left = budget - earlier - pts
    val session = zoneColors(state.activity)[3]
    data class Seg(val w: Float, val color: Color, val hatch: Boolean, val text: String)
    val segs = listOf(
        Seg(earlier / budget.toFloat(), c.text3, false, "Earlier today ${Format.count(earlier)}"),
        Seg(min(pts, max(0, budget - earlier)) / budget.toFloat(), session, false, "This session ${Format.count(pts)}"),
        if (left > 0) Seg(left / budget.toFloat(), c.track, true, "Left ${Format.count(left)}") else Seg(0f, c.caffeine.fill, false, "Over by ${Format.count(-left)}"),
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(16.dp).semantics { contentDescription = "Today's points" }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.today_with_this_session), Modifier.weight(1f), style = EbType.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = c.text1)
            Text("${Format.count(earlier + pts)} of ${Format.count(budget)} used", style = EbType.caption.copy(fontSize = 13.sp), color = c.text2)
        }
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            segs.filter { it.w > 0f }.forEach { s ->
                Box(Modifier.weight(s.w).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(s.color).then(if (s.hatch) Modifier.drawBehind { hatchLines(c.hatch) } else Modifier))
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            segs.filter { it.w > 0f || left <= 0 && it.text.startsWith("Over") }.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(s.color).then(if (s.hatch) Modifier.drawBehind { hatchLines(c.hatch) } else Modifier))
                    Text(s.text, style = EbType.label, color = c.text2)
                }
            }
        }
    }
}

/** "What it means": rows of a tinted icon, a small head and a line. */
@Composable
fun MeaningCard(rows: List<MeaningRowUi>) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(horizontal = 16.dp, vertical = 4.dp).semantics { contentDescription = "What it means" }) {
        rows.forEachIndexed { i, r ->
            val (tint, ink) = when (r.icon) {
                MeaningIcon.MOON -> c.sleep.tint to c.sleep.ink
                MeaningIcon.SUN -> c.caffeine.tint to c.caffeine.ink
                MeaningIcon.HEART -> c.walk.tint to c.walk.ink
            }
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.dividerSoft))
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(tint), contentAlignment = Alignment.Center) {
                    Icon(when (r.icon) { MeaningIcon.MOON -> Icons.Filled.DarkMode; MeaningIcon.SUN -> Icons.Outlined.WbSunny; MeaningIcon.HEART -> Icons.Filled.Favorite }, null, Modifier.size(16.dp), tint = ink)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(r.head, style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = c.text2)
                    Text(r.text, style = EbType.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), color = c.text1)
                }
            }
        }
    }
}
