package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Stage
import io.github.srejitk.elio.ui.state.ActivityDayUi
import io.github.srejitk.elio.ui.state.NightBar
import io.github.srejitk.elio.ui.state.StageUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import java.time.LocalDate
import kotlin.math.roundToInt

/** Nearest point index for pointer x on n points spread from padPx to widthPx - rightPx. */
internal fun nearestIndex(x: Float, n: Int, widthPx: Float, padPx: Float, rightPx: Float): Int? {
    if (n <= 0) return null
    if (n == 1) return 0
    val step = (widthPx - padPx - rightPx) / (n - 1)
    if (step <= 0f) return n - 1
    return ((x - padPx) / step).roundToInt().coerceIn(0, n - 1)
}

/** Day name for point i of n daily points ending today. */
internal fun daysAgoLabel(i: Int, n: Int): String = when (val d = n - 1 - i) {
    0 -> "Today"
    1 -> "Yesterday"
    else -> "$d days ago"
}

/** Whole numbers when the scale spans 10 or more (or the value is whole), else one decimal. */
internal fun sparkValue(v: Float, spread: Float): String =
    if (spread >= 10f || v == v.roundToInt().toFloat()) v.roundToInt().toString() else Format.oneDecimal(v)

/** What TalkBack reads for a trend line: "HRV: latest 58 ms, normal 52 to 66", or "HRV: no data yet". */
internal fun sparklineDescription(name: String, values: List<Float>, unit: String = "", bandLow: Float? = null, bandHigh: Float? = null): String {
    if (values.isEmpty()) return "$name: no data yet"
    val spread = (maxOf(values.max(), bandHigh ?: -Float.MAX_VALUE) - minOf(values.min(), bandLow ?: Float.MAX_VALUE))
    val u = if (unit.isBlank()) "" else " $unit"
    val latest = "$name: latest ${sparkValue(values.last(), spread)}$u"
    return if (bandLow != null && bandHigh != null) "$latest, normal ${sparkValue(bandLow, spread)} to ${sparkValue(bandHigh, spread)}$u"
    else if (values.size > 1) "$latest, ${values.size} readings from ${sparkValue(values.min(), spread)} to ${sparkValue(values.max(), spread)}$u"
    else latest
}

/** What TalkBack reads for one night's stages: "Light 4h 25, deep 1h 20, REM 1h 35". */
internal fun stageBarDescription(stages: List<StageUi>): String {
    val shown = stages.filter { it.minutes > 0 }
    if (shown.isEmpty()) return "No sleep stages"
    return shown.joinToString(", ") { s ->
        val name = when (s.stage) { Stage.LIGHT -> "light"; Stage.DEEP -> "deep"; Stage.REM -> "REM"; Stage.AWAKE -> "awake" }
        "$name ${Format.duration(s.minutes)}"
    }.replaceFirstChar { it.uppercase() }
}

/** What TalkBack reads for a run of nights: "Last 2 nights: average 7h 00, need 7h 45", or "No nights yet". */
internal fun nightBarsDescription(nights: List<NightBar>): String {
    val had = nights.filter { it.hasData }
    if (had.isEmpty()) return "No nights yet"
    val avg = had.sumOf { it.asleepMin + it.napMin } / had.size
    val count = if (nights.size == 1) "Last night" else "Last ${nights.size} nights"
    return "$count: average ${Format.duration(avg)}, need ${Format.duration(nights.last().needMin)}"
}

/** Indices for about [count] evenly spaced x ticks over n points, always the first and the last. */
internal fun tickIndices(n: Int, count: Int = 4): List<Int> = when {
    n <= 0 -> emptyList()
    n <= count -> (0 until n).toList()
    else -> (0 until count).map { Math.round(it * (n - 1) / (count - 1f)) }.distinct()
}

/**
 * Line of values (oldest first) over an optional normal-range band, dot on the last point. With [trend] (same length,
 * e.g. a 7-night average) the raw nights draw thin and muted and the trend carries the bold line, so one spiky night
 * does not dominate. The right gutter labels the band edges (or min and max without a band). [ticks] (point index to
 * label) draw under the plot, the last one bold. Drag (and tap when [tapToInspect]) shows the nearest point's day
 * ([labels], else days ago) and value with [unit]. Drag only by default so a tap still reaches a clickable parent card.
 */
@Composable
fun Sparkline(
    values: List<Float>, bandLow: Float?, bandHigh: Float?, modifier: Modifier = Modifier, height: Dp = 52.dp,
    labels: List<String>? = null, unit: String = "", tapToInspect: Boolean = false,
    trend: List<Float>? = null, ticks: List<Pair<Int, String>> = emptyList(),
    /** What the line measures, for TalkBack: "HRV". */
    name: String = "Trend",
) {
    val c = ElioTheme.colors
    val measurer = rememberTextMeasurer()
    var sel by remember(values) { mutableStateOf<Int?>(null) }
    val padX = 8.dp
    val gutter = 34.dp
    val tickLane = if (ticks.isEmpty()) 0.dp else 22.dp
    val tap = if (!tapToInspect) Modifier else Modifier.pointerInput(values) {
        detectTapGestures(onTap = { o ->
            val i = nearestIndex(o.x, values.size, size.width.toFloat(), padX.toPx(), gutter.toPx())
            sel = if (i == sel) null else i
        })
    }
    Canvas(
        modifier.fillMaxWidth().height(height + tickLane)
            .semantics { contentDescription = sparklineDescription(name, values, unit, bandLow, bandHigh) }
            .pointerInput(values) {
                fun idx(x: Float) = nearestIndex(x, values.size, size.width.toFloat(), padX.toPx(), gutter.toPx())
                detectHorizontalDragGestures(onDragStart = { o -> sel = idx(o.x) }) { change, _ ->
                    change.consume()
                    sel = idx(change.position.x)
                }
            }
            .then(tap),
    ) {
        if (values.isEmpty()) return@Canvas
        val lo = minOf(values.min(), bandLow ?: Float.MAX_VALUE)
        val hi = maxOf(values.max(), bandHigh ?: -Float.MAX_VALUE)
        val padY = 8.dp.toPx()
        val plotH = height.toPx()
        val px = padX.toPx()
        val plotRight = size.width - gutter.toPx()
        fun yOf(n: Float) = padY + n * (plotH - 2 * padY)
        val axis = EbType.label.copy(color = c.text2)
        val spread = hi - lo

        // right gutter: band edges (or min / max), nudged apart when they would touch
        fun edgeLabels(top: Float, bottom: Float, yTop: Float, yBottom: Float) {
            val t = measurer.measure(sparkValue(top, spread), axis)
            val b = measurer.measure(sparkValue(bottom, spread), axis)
            val maxTop = (plotH - t.size.height).coerceAtLeast(0f)
            val tTop = (yTop - t.size.height / 2f).coerceIn(0f, maxTop)
            val bTop = (yBottom - b.size.height / 2f).coerceIn(0f, (plotH - b.size.height).coerceAtLeast(0f))
            val x = plotRight + 8.dp.toPx()
            drawText(t, topLeft = Offset(x, tTop))
            if (bTop >= tTop + t.size.height) drawText(b, topLeft = Offset(x, bTop))
        }
        // The band carries no word inside it: the gutter numbers and the range line under the chart name it.
        if (bandLow != null && bandHigh != null) {
            val y = ChartMath.normalise(listOf(bandHigh, bandLow), lo, hi).map(::yOf)
            drawRoundRect(c.card2, Offset(0f, y[0]), Size(plotRight + 4.dp.toPx(), y[1] - y[0]), CornerRadius(8.dp.toPx()))
            edgeLabels(bandHigh, bandLow, y[0], y[1])
        } else if (values.size > 1 && spread > 0f) {
            edgeLabels(hi, lo, yOf(0f), yOf(1f))
        }
        val ys = ChartMath.normalise(values, lo, hi).map(::yOf)
        val step = if (values.size > 1) (plotRight - px) / (values.size - 1) else 0f
        fun line(points: List<Float>) = Path().apply {
            points.forEachIndexed { i, y -> if (i == 0) moveTo(px, y) else lineTo(px + i * step, y) }
        }
        val smooth = trend?.takeIf { it.size == values.size && it.size > 1 }
        if (smooth == null) {
            drawPath(line(ys), c.text1, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawPath(line(ys), c.text2.copy(alpha = 0.45f), style = Stroke(1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val ts = ChartMath.normalise(smooth, lo, hi).map(::yOf)
            drawPath(line(ts), c.text1, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawCircle(c.text1, 5.dp.toPx(), Offset(px + (values.size - 1) * step, ys.last()))
        ticks.forEachIndexed { k, (i, text) ->
            if (i !in values.indices) return@forEachIndexed
            val last = k == ticks.lastIndex
            val t = measurer.measure(text, if (last) axis.copy(color = c.text1, fontWeight = FontWeight.Bold) else axis)
            val x = (px + i * step - t.size.width / 2f).coerceIn(0f, (size.width - t.size.width).coerceAtLeast(0f))
            drawText(t, topLeft = Offset(x, plotH + 4.dp.toPx()))
        }
        sel?.takeIf { it in values.indices }?.let { i ->
            val p = Offset(px + i * step, ys[i])
            drawLine(c.text2.copy(alpha = 0.6f), Offset(p.x, 0f), Offset(p.x, plotH), 1.dp.toPx())
            drawCircle(c.card, 6.dp.toPx(), p)
            drawCircle(c.text1, 4.dp.toPx(), p)
            val day = labels?.getOrNull(i) ?: daysAgoLabel(i, values.size)
            val text = "$day · ${sparkValue(values[i], spread)}" + if (unit.isBlank()) "" else " $unit"
            val t = measurer.measure(text, EbType.label.copy(color = c.pillInk, fontWeight = FontWeight.SemiBold))
            val padH = 8.dp.toPx()
            val padV = 3.dp.toPx()
            val w = t.size.width + 2 * padH
            val h = t.size.height + 2 * padV
            // beside the point, on whichever side has room
            val right = p.x + 10.dp.toPx()
            val left = (if (right + w <= size.width) right else p.x - 10.dp.toPx() - w).coerceAtLeast(0f)
            val top = (p.y - h / 2f).coerceIn(0f, (plotH - h).coerceAtLeast(0f))
            drawRoundRect(c.pill, Offset(left, top), Size(w, h), CornerRadius(h / 2f))
            drawText(t, topLeft = Offset(left + padH, top + padV))
        }
    }
}

/** One night's composition: width proportional to minutes, 3dp gaps. Light = soft sleep, Deep = solid, REM = sleepLight. */
@Composable
fun StageBar(stages: List<StageUi>, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Canvas(modifier.fillMaxWidth().height(14.dp).semantics { contentDescription = stageBarDescription(stages) }) {
        val shown = stages.filter { it.minutes > 0 }
        val total = shown.sumOf { it.minutes }
        if (total <= 0) return@Canvas
        val gap = 3.dp.toPx()
        val avail = size.width - gap * (shown.size - 1)
        var x = 0f
        shown.forEachIndexed { i, s ->
            val w = avail * s.minutes / total
            val first = i == 0
            val last = i == shown.lastIndex
            val color = when (s.stage) {
                Stage.DEEP -> c.stages.deep
                Stage.REM -> c.stages.rem
                Stage.LIGHT -> c.stages.light
                Stage.AWAKE -> c.stages.awake.copy(alpha = 0.25f)
            }
            drawRoundSegment(color, x, w, size.height, if (first) 7.dp.toPx() else 3.dp.toPx(), if (last) 7.dp.toPx() else 3.dp.toPx())
            x += w + gap
        }
    }
}

private fun DrawScope.drawRoundSegment(color: Color, x: Float, w: Float, h: Float, left: Float, right: Float) {
    val p = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                x, 0f, x + w, h,
                CornerRadius(left), CornerRadius(right), CornerRadius(right), CornerRadius(left),
            ),
        )
    }
    drawPath(p, color)
}

/**
 * Seven sleep nights. Solid bar to what was slept (axis starts at 6h), dashed stub up to need, nap block
 * in sleepLight on top, dashed need line, value above, weekday below (last = today, bold).
 */
@Composable
fun NightBars(nights: List<NightBar>, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    val measurer = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(176.dp).semantics { contentDescription = nightBarsDescription(nights) }) {
        if (nights.isEmpty()) return@Canvas
        val baseMin = 360
        val topMin = (nights.maxOf { maxOf(it.asleepMin + it.napMin, it.needMin) } + 15).coerceAtLeast(baseMin + 60)
        val plotTop = 20.dp.toPx()
        val plotH = 120.dp.toPx()
        val baseY = plotTop + plotH
        fun yOf(min: Int) = baseY - ChartMath.nightFraction(min, baseMin, topMin) * plotH
        val slot = size.width / nights.size
        val barW = 24.dp.toPx()
        val need = nights.last().needMin
        drawLine(c.text2.copy(alpha = 0.6f), Offset(0f, yOf(need)), Offset(size.width, yOf(need)), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
        nights.forEachIndexed { i, n ->
            val today = i == nights.lastIndex
            val cx = slot * i + slot / 2f
            val x = cx - barW / 2f
            val yTop = yOf(n.asleepMin)
            val r6 = 6.dp.toPx()
            val r4 = 4.dp.toPx()
            val short = n.asleepMin < n.needMin
            val topR = if (short) r4 else r6
            val bar = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(x, yTop, x + barW, baseY,
                    CornerRadius(topR), CornerRadius(topR), CornerRadius(r4), CornerRadius(r4)))
            }
            drawPath(bar, c.sleep.fill)
            var labelY = yTop
            if (short) {
                val stubTop = yOf(n.needMin)
                val stub = Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(x, stubTop, x + barW, yTop,
                        CornerRadius(r6), CornerRadius(r6), CornerRadius(r4), CornerRadius(r4)))
                }
                drawPath(stub, c.sleep.fill, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                labelY = stubTop
            }
            if (n.napMin > 0) {
                val nTop = yOf(n.asleepMin + n.napMin)
                val nap = Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(x, nTop, x + barW, yTop,
                        CornerRadius(r6), CornerRadius(r6), CornerRadius(0f), CornerRadius(0f)))
                }
                drawPath(nap, c.sleepLight)
                labelY = nTop
            }
            val weight = if (today) FontWeight.Bold else FontWeight.Medium
            centered(measurer, Format.duration(n.asleepMin), cx, labelY - 18.dp.toPx(),
                EbType.label.copy(color = c.text1, fontWeight = weight))
            centered(measurer, n.dayLabel, cx, baseY + 8.dp.toPx(),
                EbType.label.copy(color = if (today) c.text1 else c.text2, fontWeight = weight))
        }
    }
}

private fun DrawScope.centered(m: TextMeasurer, text: String, cx: Float, y: Float, style: TextStyle) {
    val t = m.measure(text, style)
    drawText(t, topLeft = Offset(cx - t.size.width / 2f, y.coerceAtLeast(0f)))
}

/** Bar height for [pts] on a plot [plot] tall scaled to [scale]; 0 for no or zero points, at least [min] otherwise. */
internal fun activityBarHeight(pts: Int?, scale: Int, plot: Dp, min: Dp = 6.dp): Dp {
    val v = pts ?: 0
    if (v <= 0 || scale <= 0) return 0.dp
    return (plot * (v.toFloat() / scale).coerceAtMost(1f)).coerceAtLeast(min)
}

/** Bar scale: the busiest day (at least 1), so small weeks still fill the plot. */
internal fun activityScale(days: List<ActivityDayUi>): Int = days.maxOfOrNull { it.pts ?: 0 }?.coerceAtLeast(1) ?: 1

/** The daily budget is drawn only once a day reached it, so it never floats alone far above tiny bars. */
internal fun budgetMarkerShown(days: List<ActivityDayUi>, budget: Int): Boolean =
    budget > 0 && days.any { (it.pts ?: 0) >= budget }

/** Spoken label for one day: "Mon 780 pts", "Sat rest day", "Fri nothing recorded". */
internal fun activityDayDescription(d: ActivityDayUi): String = when (val p = d.pts) {
    null -> "${d.label} nothing recorded"
    0 -> "${d.label} rest day"
    else -> "${d.label} ${Format.count(p)} pts"
}

/**
 * Seven-day activity bars scaled to the busiest day. Only days with points print a value (today always does);
 * rest and unrecorded days sit on a faint baseline with no "0". The daily [budget] shows as a subtle dashed marker
 * only when a day reached it. Graphite bars; today in `text1` with a bold label. Each day is a 48dp tap target when
 * [onDay] is set, opening that day for the detail.
 */
@Composable
fun ActivityBars(days: List<ActivityDayUi>, budget: Int, modifier: Modifier = Modifier, onDay: ((LocalDate) -> Unit)? = null) {
    if (days.isEmpty()) return
    val c = ElioTheme.colors
    val plot = 72.dp
    val valueLane = 20.dp // 16dp label + 4dp gap above each bar
    val scale = activityScale(days)
    val marker = budgetMarkerShown(days, budget)
    Row(
        modifier.fillMaxWidth().drawBehind {
            if (marker) {
                val y = (valueLane + plot).toPx() - plot.toPx() * (budget.toFloat() / scale).coerceAtMost(1f)
                drawLine(
                    c.forecastLine.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
                )
            }
        },
    ) {
        days.forEach { d ->
            val pts = d.pts ?: 0
            val base = Modifier.weight(1f).heightIn(min = 48.dp).testTag("bar-${d.date}")
            val tap = if (onDay != null) base.pressClickable(role = Role.Button) { onDay(d.date) } else base
            Column(
                tap.semantics(mergeDescendants = true) { contentDescription = activityDayDescription(d) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.height(valueLane + plot), verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (pts > 0 || d.isToday) {
                        Text(
                            Format.count(pts), style = EbType.label.copy(fontWeight = if (d.isToday) FontWeight.Bold else FontWeight.Medium),
                            color = c.text1, maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    val h = activityBarHeight(d.pts, scale, plot)
                    if (h == 0.dp) {
                        val tone = if (d.pts == null) c.reserve.copy(alpha = c.reserve.alpha * 0.5f) else c.reserve
                        Box(Modifier.width(28.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(tone))
                    } else {
                        Box(
                            Modifier.width(28.dp).height(h).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(if (d.isToday) c.text1 else c.strength.fill),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    d.label, style = EbType.caption.copy(fontWeight = if (d.isToday) FontWeight.Bold else FontWeight.Medium),
                    color = if (d.isToday) c.text1 else c.text2,
                )
            }
        }
    }
}

@Preview(showBackground = true) @Composable private fun MiniLight() = ElioTheme(false) { MiniSample() }

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun MiniDark() = ElioTheme(true) { MiniSample() }

@Composable private fun MiniSample() {
    Column(Modifier.background(ElioTheme.colors.card).padding(16.dp)) {
        Sparkline(listOf(55f, 52f, 60f, 54f, 63f, 50f, 58f, 56f, 58f), 52f, 66f)
        StageBar(listOf(StageUi(Stage.LIGHT, 265), StageUi(Stage.DEEP, 80), StageUi(Stage.REM, 95)))
        NightBars(
            listOf(
                NightBar("Thu", 460, 0, 465), NightBar("Fri", 430, 0, 465), NightBar("Sat", 485, 20, 465),
                NightBar("Sun", 455, 0, 465), NightBar("Mon", 470, 0, 465), NightBar("Tue", 450, 0, 465), NightBar("Wed", 440, 0, 465),
            ),
        )
        ActivityBars(
            listOf(null, 420, 0, 150, 780, 40, 170).mapIndexed { i, p ->
                val d = LocalDate.of(2026, 10, 15 + i)
                ActivityDayUi(d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }, d, p, i == 6)
            },
            560,
        )
    }
}
