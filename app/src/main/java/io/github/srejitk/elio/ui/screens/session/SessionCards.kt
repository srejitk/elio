package io.github.srejitk.elio.ui.screens.session

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.LiveSessionState
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val HR_LO = 95f
private const val HR_HI = 185f
private val DEFAULT_BOUNDS = listOf(125, 137, 150, 162)
private val ZONE_WORDS = listOf("", "very easy", "easy", "moderate", "hard", "very hard")

/** The five zone colours of [a]: table tennis by day uses the fixed ramp, the rest the mix formula. */
@Composable
private fun zoneColors(a: Activity): List<Color> {
    val c = ElioTheme.colors
    val ac = c.activity(a)
    return if (a == Activity.TABLE_TENNIS && !c.isDark) ColorMath.ttLightRamp
    else ColorMath.zoneRamp(ac.fill, ac.ink, c.card, c.isDark)
}

private fun posOf(bpm: Number) = ((bpm.toFloat() - HR_LO) / (HR_HI - HR_LO)).coerceIn(0f, 1f)

private fun zoneOf(bpm: Int, bounds: List<Int>): Int = 1 + bounds.count { bpm > it }

/** Live hero: eyebrow label, 72 sp number with its unit, then the guidance line. Caution turns it amber. */
@Composable
fun SessionHero(label: String, number: String, unit: String, guidance: String, caution: Boolean) {
    val c = ElioTheme.colors
    val warnInk = c.caffeine.ink
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = EbType.cardTitle.copy(fontSize = 14.sp), color = if (caution) warnInk else c.text2Strong)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(number, style = EbType.numeralLive, color = if (caution) warnInk else c.text1)
            if (unit.isNotEmpty()) Text(unit, style = EbType.cardFigure.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp), color = c.text2, modifier = Modifier.padding(bottom = 10.dp))
        }
        Text(guidance, style = EbType.guidance, color = c.text1, modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
    }
}

/** Heart rate card: zone words, bpm, 60 zone-coloured bars with the target band, the Z1 to Z5 strip, marker and ticks. */
@Composable
fun HeartRateCard(state: LiveSessionState, activity: Activity) {
    val c = ElioTheme.colors
    val a = c.activity(activity)
    val ramp = zoneColors(activity)
    val lost = state.strapLost
    val bounds = state.zoneBounds.takeIf { it.size == 4 } ?: emptyList()
    val target = state.targetZones
    val bpm = state.bpm
    val z = state.zone
    val above = z != null && target != null && z > target.last
    val words = when {
        lost -> "Waiting for the strap"
        z == null -> "No heart rate"
        state.mode == io.github.srejitk.elio.ui.state.LiveMode.PAUSED -> "Zone $z · resting"
        else -> "Zone $z · ${ZONE_WORDS[z.coerceIn(1, 5)]}" + when {
            target == null -> ""
            z in target -> ", in your range"
            z > target.last -> ", above your range"
            else -> ", below your range"
        }
    }
    val wordsInk = if (lost || above) c.caffeine.ink else a.ink
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.heart_rate), style = EbType.cardTitle, color = c.text1)
                Text(words, style = EbType.headerDetail.copy(fontWeight = FontWeight.Medium), color = wordsInk)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeartGlyph(if (lost) c.text3 else c.walk.fill)
                Text(if (lost || bpm == null) "—" else bpm.toString(), style = EbType.pageTitle.copy(fontSize = 26.sp, letterSpacing = (-0.5).sp), color = c.text1)
                Text(stringResource(R.string.bpm), style = EbType.headerDetail.copy(fontSize = 14.sp), color = c.text2)
            }
        }
        BarsGraph(state, ramp, a.fill, a.ink, bounds, target, lost)
        if (bounds.isNotEmpty()) ZoneStrip(bounds, ramp, target, z, bpm, lost, a.ink)
    }
}

@Composable
private fun HeartGlyph(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val s = size.width / 24f
        val p = Path().apply {
            moveTo(12f * s, 21f * s)
            cubicTo(12f * s, 21f * s, 4.5f * s, 16.4f * s, 2.4f * s, 11.6f * s)
            cubicTo(0.9f * s, 8f * s, 3.2f * s, 4f * s, 7f * s, 4f * s)
            cubicTo(9.1f * s, 4f * s, 10.6f * s, 5.2f * s, 12f * s, 7f * s)
            cubicTo(13.4f * s, 5.2f * s, 14.9f * s, 4f * s, 17f * s, 4f * s)
            cubicTo(20.8f * s, 4f * s, 23.1f * s, 8f * s, 21.6f * s, 11.6f * s)
            cubicTo(19.5f * s, 16.4f * s, 12f * s, 21f * s, 12f * s, 21f * s)
            close()
        }
        drawPath(p, color)
    }
}

@Composable
private fun BarsGraph(state: LiveSessionState, ramp: List<Color>, fill: Color, ink: Color, bounds: List<Int>, target: IntRange?, lost: Boolean) {
    val c = ElioTheme.colors
    val bars = state.hrBars.takeLast(60)
    val bandFill = ColorMath.mix(c.card, fill, if (c.isDark) 0.16f else 0.10f)
    val bandLine = ColorMath.mix(c.card, ink, if (c.isDark) 0.55f else 0.45f)
    val grey = c.text3
    val desc = "Heart rate over the last 5 minutes, one bar every 5 seconds"
    Box(Modifier.fillMaxWidth().height(66.dp).semantics { contentDescription = desc; role = Role.Image }) {
        Canvas(Modifier.fillMaxWidth().height(52.dp)) {
            val maxH = size.height
            fun h(b: Float) = posOf(b) * maxH
            if (target != null && bounds.size == 4) {
                val lo = if (target.first <= 1) HR_LO.toInt() else bounds[target.first - 2]
                val hi = if (target.last >= 5) HR_HI.toInt() else bounds[target.last - 1]
                val top = maxH - h(hi.toFloat())
                val bh = h(hi.toFloat()) - h(lo.toFloat())
                drawRect(bandFill, Offset(0f, top), Size(size.width, bh))
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                val sw = 1.dp.toPx()
                drawLine(bandLine, Offset(0f, top), Offset(size.width, top), sw, pathEffect = dash)
                drawLine(bandLine, Offset(0f, top + bh), Offset(size.width, top + bh), sw, pathEffect = dash)
            }
            val gap = 1.dp.toPx()
            val bw = (size.width - gap * 59) / 60f
            val offsetBars = 60 - bars.size
            bars.forEachIndexed { i, v ->
                val bh = maxOf(3.dp.toPx(), h(v.toFloat()))
                val col = when {
                    lost && i == bars.lastIndex -> grey
                    bounds.isEmpty() -> fill
                    else -> ramp[zoneOf(v, bounds) - 1]
                }
                val x = (offsetBars + i) * (bw + gap)
                val r = 2.dp.toPx()
                val p = Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(x, maxH - bh, x + bw, maxH, CornerRadius(r), CornerRadius(r), CornerRadius.Zero, CornerRadius.Zero))
                }
                drawPath(p, col)
            }
        }
        Text(stringResource(R.string.n5_min_ago), style = EbType.chartLabel.copy(fontWeight = FontWeight.Normal), color = c.text2, modifier = Modifier.align(Alignment.BottomStart))
        Text(stringResource(R.string.now_2), style = EbType.chartLabel.copy(fontWeight = FontWeight.Normal), color = c.text2, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

/** Places its child centred on x, whatever its width, without changing the parent's width. */
private fun Modifier.centredAt(x: Float): Modifier = layout { m, cs ->
    val p = m.measure(cs.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
    layout(0, p.height) { p.place(x.toInt() - p.width / 2, 0) }
}

@Composable
private fun ZoneStrip(bounds: List<Int>, ramp: List<Color>, target: IntRange?, zone: Int?, bpm: Int?, lost: Boolean, ink: Color) {
    val c = ElioTheme.colors
    val full = listOf(HR_LO.toInt()) + bounds + listOf(HR_HI.toInt())
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = maxWidth
        fun xOf(v: Number): Dp = w * posOf(v)
        Column {
            if (target != null) {
                val l = xOf(full[target.first - 1])
                val r = xOf(full[target.last])
                Box(Modifier.padding(start = l).width(r - l)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(if (target.first == target.last) "Your zone" else "Your zones", style = EbType.chartLabel.copy(letterSpacing = 0.3.sp), color = ink, maxLines = 1, softWrap = false)
                        Spacer(Modifier.height(2.dp))
                        Box(Modifier.fillMaxWidth().height(6.dp).drawBehind {
                            val sw = 1.5.dp.toPx(); val rr = 3.dp.toPx()
                            val p = Path().apply {
                                moveTo(sw / 2, size.height); lineTo(sw / 2, rr); quadraticTo(sw / 2, sw / 2, rr, sw / 2)
                                lineTo(size.width - rr, sw / 2); quadraticTo(size.width - sw / 2, sw / 2, size.width - sw / 2, rr); lineTo(size.width - sw / 2, size.height)
                            }
                            drawPath(p, ink, style = Stroke(sw))
                        })
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().height(18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (n in 1..5) {
                        val frac = posOf(full[n]) - posOf(full[n - 1])
                        val shape = when (n) {
                            1 -> RoundedCornerShape(9.dp, 3.dp, 3.dp, 9.dp)
                            5 -> RoundedCornerShape(3.dp, 9.dp, 9.dp, 3.dp)
                            else -> RoundedCornerShape(3.dp)
                        }
                        val bg = if (lost) c.card2 else ramp[n - 1]
                        val on = if (lost) c.text1 else if (n >= 4 && !(c.isDark && n == 5)) Color.White else if (c.isDark && n == 5) c.base else c.text1
                        Box(
                            Modifier.weight(frac, fill = true).fillMaxHeight().alpha(if (lost || n == zone) 1f else 0.55f).clip(shape).background(bg),
                            contentAlignment = Alignment.Center,
                        ) { Text("Z$n", style = EbType.chartMicro.copy(fontWeight = FontWeight.Bold), color = on, maxLines = 1) }
                    }
                }
                if (!lost && bpm != null) {
                    Box(Modifier.offset(x = xOf(bpm) - 4.dp).align(Alignment.CenterStart).requiredHeight(34.dp).width(8.dp)
                        .background(c.card, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxHeight().width(4.dp).clip(RoundedCornerShape(2.dp)).background(c.text1))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth()) {
                for (v in bounds) {
                    Text(v.toString(), style = EbType.chartLabel.copy(fontWeight = FontWeight.Normal), color = c.text2, maxLines = 1,
                        modifier = Modifier.centredAt(with(androidx.compose.ui.platform.LocalDensity.current) { xOf(v).toPx() }))
                }
                Spacer(Modifier.heightIn(min = 14.dp))
            }
        }
    }
}

private fun pointsLine(s: LiveSessionState): String {
    val plan = s.planPts
    val left = maxOf(0, plan - s.spentPts)
    val over = s.spentPts - plan
    val tilde = if (s.strapLost) "~" else ""
    return when {
        over > 0 -> "$over over the plan. Tomorrow starts below usual."
        s.spentPts >= s.easeOffPts -> "Past the ease-off line. $left left before the plan runs out."
        else -> "$tilde$left left in this plan · ${maxOf(0, s.easeOffPts - s.spentPts)} until ease off"
    }
}

/** Points card: spent of plan, the zone-shaded ribbon, the ease-off marker and the pts line. */
@Composable
fun PointsRibbonCard(state: LiveSessionState, activity: Activity) {
    val c = ElioTheme.colors
    val a = c.activity(activity)
    val ramp = zoneColors(activity)
    val lost = state.strapLost
    val plan = maxOf(1, state.planPts)
    val tilde = if (lost) "~" else ""
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.points), style = EbType.cardTitle, color = c.text1)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$tilde${state.spentPts}", style = EbType.cardFigure.copy(letterSpacing = 0.sp), color = c.text1)
                Text(" of $plan planned", style = EbType.bodyLarge.copy(fontSize = 15.sp), color = c.text2)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = maxWidth
            val easeX = w * (state.easeOffPts.toFloat() / plan).coerceIn(0f, 1f)
            Column {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(16.dp).clip(RoundedCornerShape(8.dp)).background(c.sunk)) {
                        Row(Modifier.fillMaxHeight()) {
                            if (state.ribbon.isEmpty()) {
                                val f = (state.spentPts.toFloat() / plan).coerceIn(0f, 1f)
                                if (f > 0f) Box(Modifier.fillMaxHeight().width(w * f).background(if (lost) c.text3 else a.fill))
                            } else {
                                var used = 0f
                                for (sl in state.ribbon) {
                                    val f = (sl.pts / plan).coerceAtMost(1f - used)
                                    if (f <= 0f) continue
                                    used += f
                                    val col = when {
                                        lost -> c.text3
                                        sl.zone in 1..5 -> ramp[sl.zone - 1]
                                        else -> lerp(c.sunk, c.text3, 0.25f)
                                    }
                                    Box(Modifier.fillMaxHeight().width(w * f).background(col))
                                }
                            }
                        }
                    }
                    Box(Modifier.offset(x = easeX - 1.dp).width(2.dp).height(24.dp).clip(RoundedCornerShape(1.dp)).background(c.text1))
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().heightIn(min = 14.dp)) {
                    Text("Ease off · ${state.easeOffPts}", style = EbType.chartLabel, color = c.text1, maxLines = 1, softWrap = false,
                        modifier = Modifier.centredAt(with(androidx.compose.ui.platform.LocalDensity.current) { easeX.toPx() }))
                }
            }
        }
        Text(pointsLine(state), style = EbType.headerDetail, color = c.text2)
    }
}

/** Hold to end: a 60 dp pill that fills over 900 ms ("Keep holding"); an early release retracts, TalkBack click ends at once. */
@Composable
fun HoldToEndButton(onEnd: () -> Unit, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    var pressed by remember { mutableStateOf(false) }
    val off = LocalAnimationsOff.current
    HoldFace(
        progress = progress.value, holding = pressed,
        modifier = modifier
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "Hold to end session"
                onClick(label = "End session") { onEnd(); true }
            }
            .pointerInput(off) {
                detectTapGestures(onPress = {
                    pressed = true
                    coroutineScope {
                        val job = launch {
                            progress.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                            onEnd()
                        }
                        tryAwaitRelease()
                        job.cancel()
                    }
                    pressed = false
                    progress.animateTo(0f, if (off) snap() else tween(250))
                })
            },
    )
}

internal const val HOLD_MS = 900

/** The button drawn at a fixed [progress] (0..1), for boards and tests. */
@Composable
internal fun HoldToEndStatic(progress: Float, modifier: Modifier = Modifier) = HoldFace(progress, progress > 0f, modifier)

@Composable
private fun HoldFace(progress: Float, holding: Boolean, modifier: Modifier) {
    val c: EbColors = ElioTheme.colors
    val shape = RoundedCornerShape(30.dp)
    BoxWithConstraints(
        modifier.height(60.dp).clip(shape).background(c.card).border(1.5.dp, c.holdRing, shape),
        contentAlignment = Alignment.Center,
    ) {
        val label = if (holding) "Keep holding" else "Hold to end"
        val full = maxWidth
        Text(label, style = EbType.buttonLarge, color = c.text1, textAlign = TextAlign.Center, maxLines = 1)
        // the fill, with the label again in its ink: both copies are centred on the full button, so they line up
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).align(Alignment.CenterStart).clipToBounds().background(c.text1)) {
            Box(Modifier.layout { m, cs ->
                val pl = m.measure(androidx.compose.ui.unit.Constraints.fixed(full.roundToPx(), cs.maxHeight))
                layout(cs.maxWidth, cs.maxHeight) { pl.place(0, 0) }
            }, contentAlignment = Alignment.Center) {
                Text(label, style = EbType.buttonLarge, color = c.card, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}
