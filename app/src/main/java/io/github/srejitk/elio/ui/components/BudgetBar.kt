package io.github.srejitk.elio.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.Motion
import io.github.srejitk.elio.ui.theme.MotionTokens

/** Outer corners 10/7 (hero/compact) on the ends, 4/3 inside. */
private fun segShape(first: Boolean, last: Boolean, outer: Dp, inner: Dp) = RoundedCornerShape(
    topStart = if (first) outer else inner, bottomStart = if (first) outer else inner,
    topEnd = if (last) outer else inner, bottomEnd = if (last) outer else inner,
)

/**
 * The first of [candidates] (longest first) that fits [maxPx] on one line, or null so a segment shows no label rather than a
 * word cut in half.
 */
internal fun fitLabel(measurer: TextMeasurer, style: TextStyle, candidates: List<String>, maxPx: Int): String? =
    candidates.firstOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= maxPx }

/**
 * Budget composition. Spent = solid fill, planned = tint + fill outline with label, reserve (activity == null)
 * = outline only. Widths via ChartMath.segmentWidths (min 8px for any non-zero segment).
 */
@Composable
fun BudgetBar(segments: List<Segment>, total: Int, hero: Boolean, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    val h = if (hero) 32.dp else 14.dp
    val outer = if (hero) 10.dp else 7.dp
    val inner = if (hero) 4.dp else 3.dp
    val gap = 3.dp
    val tm = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth().height(h)) {
        val d = LocalDensity.current
        val widths = if (total <= 0) segments.map { 0f }
        else ChartMath.segmentWidths(segments, with(d) { maxWidth.toPx() }, with(d) { gap.toPx() })
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap)) {
            val shown = segments.indices.filter { widths[it] > 0f }
            segments.forEachIndexed { i, s ->
                if (widths[i] <= 0f) return@forEachIndexed
                val shape = segShape(i == shown.first(), i == shown.last(), outer, inner)
                val act = s.activity
                val a = act?.let { c.activity(it) }
                val desc = when {
                    act == null -> "${Format.count(s.pts)} points in reserve"
                    s.planned -> "${Format.activityName(act)}, ${Format.count(s.pts)} points planned"
                    else -> "${Format.activityName(act)}, ${Format.count(s.pts)} points spent"
                }
                val m = Modifier.width(with(d) { widths[i].toDp() }).height(h).semantics(mergeDescendants = true) { contentDescription = desc }
                when {
                    a == null || act == null -> Box(m.border(1.5.dp, c.reserve, shape))
                    s.planned -> Box(m.clip(shape).background(a.tint).border(1.5.dp, a.fill, shape), Alignment.Center) {
                        val style = EbType.caption.copy(fontWeight = FontWeight.SemiBold)
                        val n = Format.count(s.pts)
                        // full name, then just the points, then nothing; never a word cut mid-way
                        val label = if (hero) fitLabel(tm, style, listOf("${Format.activityName(act)} $n", "$n pts"), (widths[i] - 2 * with(d) { 6.dp.toPx() }).toInt()) else null
                        if (label != null) Text(label, style = style, color = a.ink, maxLines = 1, softWrap = false)
                    }
                    else -> Box(m.clip(shape).background(a.fill))
                }
            }
        }
    }
}

/**
 * Live session progress: [walk 20dp] [activity segment: spent fill, remainder tint with outline, ease-off tick]
 * [reserve outline]. easeOff null hides the tick; showWalk false drops the walk segment (screen 21).
 */
@Composable
fun SpendBar(
    activity: Activity, spent: Int, easeOff: Int?, plan: Int,
    modifier: Modifier = Modifier, showWalk: Boolean = true,
) {
    val c = ElioTheme.colors
    val a = c.activity(activity)
    val gap = 3.dp
    val shape = RoundedCornerShape(10.dp)
    BoxWithConstraints(modifier.fillMaxWidth().height(48.dp)) {
        val walkW = if (showWalk) 20.dp else 0.dp
        val reserveW = 48.dp
        val gaps = if (showWalk) gap * 2 else gap
        val mainW = (maxWidth - walkW - reserveW - gaps).coerceAtLeast(0.dp)
        val target = if (plan > 0) (spent.toFloat() / plan).coerceIn(0f, 1f) else 0f
        val frac by animateFloatAsState(
            target, if (LocalAnimationsOff.current) snap() else tween(MotionTokens.VALUE_MS, easing = Motion.EaseOut), label = "spendFrac",
        )
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap)) {
            if (showWalk) Box(
                Modifier.width(walkW).height(24.dp),
            ) { Box(Modifier.width(walkW).height(24.dp).clip(RoundedCornerShape(12.dp)).background(c.walk.fill)) }
            Box(Modifier.width(mainW).height(24.dp)) {
                Box(Modifier.fillMaxWidth().height(24.dp).clip(shape).background(a.tint).border(1.5.dp, a.fill, shape))
                Box(Modifier.width(mainW * frac).height(24.dp).clip(shape).background(a.fill))
                if (easeOff != null && plan > 0) {
                    Box(
                        Modifier.offset(x = mainW * (easeOff.toFloat() / plan).coerceIn(0f, 1f) - 1.dp, y = (-3).dp)
                            .width(2.dp).height(30.dp).background(c.text1),
                    )
                }
            }
            Box(Modifier.width(reserveW).height(24.dp).border(1.5.dp, c.reserve, shape))
        }
        Text("${Format.count(spent)} spent", style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = a.ink,
            modifier = Modifier.offset(x = walkW + gap, y = 28.dp))
        if (easeOff != null && plan > 0) {
            Text("$easeOff", style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = c.text1,
                modifier = Modifier.offset(x = walkW + gap + mainW * (easeOff.toFloat() / plan).coerceIn(0f, 1f) + 6.dp, y = 28.dp))
        }
    }
}

@Preview(showBackground = true) @Composable private fun BudgetBarLight() = ElioTheme(false) { BudgetBarSample() }

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun BudgetBarDark() = ElioTheme(true) { BudgetBarSample() }

@Composable private fun BudgetBarSample() {
    val segs = listOf(
        Segment(Activity.WALK, 60, false), Segment(Activity.TABLE_TENNIS, 560, true), Segment(null, 280, false),
    )
    androidx.compose.foundation.layout.Column(Modifier.background(ElioTheme.colors.card).padding(16.dp)) {
        BudgetBar(segs, 900, hero = true)
        Spacer(Modifier.height(16.dp))
        BudgetBar(segs, 900, hero = false)
        Spacer(Modifier.height(16.dp))
        SpendBar(Activity.TABLE_TENNIS, 210, 480, 560)
    }
}
