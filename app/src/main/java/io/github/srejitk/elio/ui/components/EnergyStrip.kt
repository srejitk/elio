package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.state.WindowUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlin.math.abs

/** Clock time for x on a day that starts at startMin (minutes since midnight) and runs spanMin minutes. */
internal fun hourLabel(x: Float, startMin: Int = 360, spanMin: Int = 1080): String {
    val m = (startMin + x.coerceIn(0f, 1f) * spanMin).toInt()
    return "%02d:%02d".format(m / 60 % 24, m % 60)
}

/** Screen-reader summary of the energy strip: windows with clock ranges, coffees, last call and bed. */
internal fun energyStripDescription(strip: EnergyStripUi): String {
    fun t(x: Float) = hourLabel(x, strip.startMin, strip.spanMin)
    val parts = mutableListOf("Energy forecast.")
    strip.windows.filter { it.endX - it.startX > 0.005f }.forEach { parts += "${it.label} ${t(it.startX)} to ${t(it.endX)}." }
    if (strip.baseline.isNotEmpty()) parts += "A faint line shows energy without coffee."
    if (strip.coffeeXs.isNotEmpty()) parts += "Coffee at ${strip.coffeeXs.joinToString(", ") { t(it) }}."
    strip.lastCallX?.let { parts += "Last coffee by ${t(it)}." }
    strip.bedX?.let { parts += "Bed ${t(it)}." }
    return parts.joinToString(" ")
}

/** Whole-hour ticks (x 0..1 to hour of day, may run past 24) every 1, 2, 3, 4 or 6 h so at most [maxTicks] fit. */
internal fun hourTicks(startMin: Int, spanMin: Int, maxTicks: Int = 7): List<Pair<Float, Int>> {
    if (spanMin <= 0) return emptyList()
    val step = listOf(1, 2, 3, 4, 6).firstOrNull { spanMin / (it * 60) + 1 <= maxTicks } ?: 6
    val out = mutableListOf<Pair<Float, Int>>()
    var h = (startMin + step * 60 - 1) / (step * 60) * step
    while (h * 60 <= startMin + spanMin) {
        out += (h * 60 - startMin).toFloat() / spanMin to h
        h += step
    }
    return out
}

/** "06".."23", midnight at the end of the day reads "24". */
internal fun hourTickText(h: Int): String = if (h == 24) "24" else "%02d".format(h % 24)

/**
 * Greedy label packing. Labels come in priority order as (left, width); each takes the first row where it
 * clears every placed label by gap. null = dropped, it would collide in every row.
 */
internal fun packLabels(lefts: List<Float>, widths: List<Float>, gap: Float, rows: Int): List<Int?> {
    val placed = List(rows) { mutableListOf<ClosedFloatingPointRange<Float>>() }
    return lefts.indices.map { i ->
        val a = lefts[i]
        val b = a + widths[i]
        (0 until rows).firstOrNull { r -> placed[r].none { a < it.endInclusive + gap && b + gap > it.start } }
            ?.also { placed[it] += a..b }
    }
}

/**
 * [curve] cut where bed is ([lateFromX], null for none): the points up to bed, and the points after it starting from the
 * last one up to bed so the two pieces meet. Without a bed marker everything is up to bed.
 */
internal fun splitAtBed(curve: List<Pair<Float, Float>>, lateFromX: Float?): Pair<List<Pair<Float, Float>>, List<Pair<Float, Float>>> {
    if (lateFromX == null) return curve to emptyList()
    val upTo = curve.filter { it.first <= lateFromX + 1e-6f }
    val after = curve.filter { it.first > lateFromX + 1e-6f }
    return upTo to if (after.isEmpty() || upTo.isEmpty()) after else listOf(upTo.last()) + after
}

/**
 * The part of the no-coffee [baseline] that sits apart from [curve] (same x steps): from the point before the first gap
 * wider than [minGap] to the point after the last. Where coffee changes nothing the two lines are the same, and drawing
 * the faint one there would only show through the main line's dashes. Empty when they never part.
 */
internal fun baselineSpan(curve: List<Pair<Float, Float>>, baseline: List<Pair<Float, Float>>, minGap: Float = 0.004f): List<Pair<Float, Float>> {
    val apart = baseline.indices.filter { i -> curve.getOrNull(i)?.let { abs(it.second - baseline[i].second) > minGap } ?: true }
    if (apart.isEmpty()) return emptyList()
    return baseline.subList((apart.first() - 1).coerceAtLeast(0), (apart.last() + 2).coerceAtMost(baseline.size))
}

/** Linear y at x on a curve sorted by x, clamped at the ends; null when empty. */
internal fun curveYAt(curve: List<Pair<Float, Float>>, x: Float): Float? {
    if (curve.isEmpty()) return null
    if (x <= curve.first().first) return curve.first().second
    if (x >= curve.last().first) return curve.last().second
    for (i in 1 until curve.size) {
        val (x0, y0) = curve[i - 1]
        val (x1, y1) = curve[i]
        if (x <= x1) return if (x1 - x0 < 1e-6f) y1 else y0 + (y1 - y0) * (x - x0) / (x1 - x0)
    }
    return curve.last().second
}

internal fun alertnessWord(y: Float): String = when {
    y >= 0.67f -> "high energy"
    y >= 0.34f -> "medium energy"
    else -> "low energy"
}

/** A tap within slop of the current scrubber clears it, anywhere else moves it. */
internal fun toggleScrub(current: Float?, tapped: Float, widthPx: Float, slopPx: Float): Float? =
    if (current != null && abs(tapped - current) * widthPx < slopPx) null else tapped

/** Inverse pill read-out centred on cx with its top at top, kept inside the canvas width. */
internal fun DrawScope.drawTip(m: TextMeasurer, text: String, style: TextStyle, bg: Color, cx: Float, top: Float) {
    val t = m.measure(text, style)
    val padH = 8.dp.toPx()
    val padV = 3.dp.toPx()
    val w = t.size.width + 2 * padH
    val h = t.size.height + 2 * padV
    val left = (cx - w / 2f).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
    drawRoundRect(bg, Offset(left, top), Size(w, h), CornerRadius(h / 2f))
    drawText(t, topLeft = Offset(left + padH, top + padV))
}

/** Horizontal inset of every timeline plot, so the energy curve and caffeine band share one x scale. */
internal val CHART_PAD_X = 6.dp

internal fun PointerInputScope.stripFrac(x: Float): Float {
    val p = CHART_PAD_X.toPx()
    return ((x - p) / (size.width - 2 * p).coerceAtLeast(1f)).coerceIn(0f, 1f)
}

/**
 * Scrubber input that leaves plain drags to the scroll containers: tap toggles the read-out,
 * touch and hold shows it, then dragging moves it.
 */
internal fun Modifier.scrubInput(current: () -> Float?, set: (Float?) -> Unit): Modifier = this
    .pointerInput(Unit) {
        detectTapGestures(
            onTap = { o -> set(toggleScrub(current(), stripFrac(o.x), size.width.toFloat(), 16.dp.toPx())) },
            onLongPress = { o -> set(stripFrac(o.x)) },
        )
    }
    .pointerInput(Unit) {
        detectDragGesturesAfterLongPress(onDragStart = { o -> set(stripFrac(o.x)) }) { change, _ ->
            change.consume()
            set(stripFrac(change.position.x))
        }
    }

/**
 * Mind-energy forecast: title and dashed "forecast" chip, window labels, dashed curve with gradient fill,
 * past veil, now marker, marker lane (coffee, last call, bed). compact = Today (footer row, tappable);
 * full adds window pips, an hour axis, a legend and a scrubber. No surrounding card: the caller wraps it.
 * The Energy screen uses [EnergyTimeline] instead, which scrolls the plot sideways.
 */
@Composable
fun EnergyStrip(strip: EnergyStripUi, compact: Boolean, onClick: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    val base = if (onClick != null) modifier.pressClickable(onClick = onClick) else modifier
    Column(base.fillMaxWidth()) {
        EnergyStripTitle(strip)
        EnergyStripPlot(strip, compact)
        if (!compact) EnergyStripLegend(strip, "Higher = more alert. Tap, or touch and hold then drag, to read a time.")
        if (compact && strip.footer.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().height(32.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(strip.footer, style = EbType.body, color = c.text1)
                Text("›", style = EbType.rowTitle, color = c.text2)
            }
        }
    }
}

/** Strip title and the dashed "forecast" chip. */
@Composable
internal fun EnergyStripTitle(strip: EnergyStripUi) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(strip.title, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = ElioTheme.colors.text1)
        ForecastTag()
    }
}

/** The strip's canvas at whatever width it is given. Full (not compact) has the scrubber and an hour axis with up to [maxTicks] ticks. */
@Composable
internal fun EnergyStripPlot(strip: EnergyStripUi, compact: Boolean, modifier: Modifier = Modifier, maxTicks: Int = 7) {
    val c = ElioTheme.colors
    val measurer = rememberTextMeasurer()
    val curveH = if (compact) 80.dp else 130.dp
    val labelH = if (compact) 24.dp else 40.dp
    val pipH = if (compact) 0.dp else 12.dp
    val axisH = if (compact) 0.dp else 20.dp
    val laneH = 56.dp
    var scrubX by remember { mutableStateOf<Float?>(null) }
    // Windows clamped to nothing (outside the waking day) have no span to label.
    val windows = strip.windows.filter { it.endX - it.startX > 0.005f }
    fun time(x: Float) = hourLabel(x, strip.startMin, strip.spanMin)
    val scrub = if (compact) Modifier else Modifier.scrubInput({ scrubX }) { scrubX = it }
    Canvas(
        modifier.fillMaxWidth().height(labelH + curveH + pipH + axisH + laneH).padding(top = 8.dp)
            .semantics { contentDescription = energyStripDescription(strip) }.then(scrub),
    ) {
        val w = size.width
        val padX = CHART_PAD_X.toPx()
        val plotW = w - 2 * padX
        fun px(x: Float) = padX + ChartMath.xAt(x, plotW)
        val top = labelH.toPx()
        val ch = curveH.toPx()
        fun py(y: Float) = top + (1f - y.coerceIn(0f, 1f)) * (ch - 4.dp.toPx())
        val bottom = top + ch
        fun leftFor(t: TextLayoutResult, cx: Float) = (cx - t.size.width / 2f).coerceIn(0f, (w - t.size.width).coerceAtLeast(0f))

        // window labels: current first, then in order; two rows on the full strip, anything still colliding is dropped
        val current = windows.indexOfFirst { strip.nowX != null && strip.nowX >= it.startX && strip.nowX < it.endX }
        val order = windows.indices.sortedBy { if (it == current) -1 else it }
        val texts = order.map { i ->
            measurer.measure(windows[i].label, EbType.label.copy(
                color = if (i == current) c.text1 else c.text2,
                fontWeight = if (i == current) FontWeight.Bold else FontWeight.Medium,
            ))
        }
        val lefts = order.mapIndexed { k, i -> leftFor(texts[k], (px(windows[i].startX) + px(windows[i].endX)) / 2f) }
        val rows = packLabels(lefts, texts.map { it.size.width.toFloat() }, 6.dp.toPx(), if (compact) 1 else 2)
        rows.forEachIndexed { k, r ->
            if (r != null) drawText(texts[k], topLeft = Offset(lefts[k], top - 20.dp.toPx() - r * 18.dp.toPx()))
        }

        // without coffee: a faint thin line under the curve, only where coffee makes a difference
        val apart = baselineSpan(strip.curve, strip.baseline)
        if (apart.size >= 2) {
            val line = Path().apply { apart.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(px(x), py(y)) else lineTo(px(x), py(y)) } }
            drawPath(line, c.windowPip, style = Stroke(1.dp.toPx(), cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))))
        }

        // curve: dashed forecast stroke + gradient fill; the part past bed (you stayed up) is muted and finer-dashed
        val (upToBed, afterBed) = splitAtBed(strip.curve, strip.lateFromX)
        fun curvePath(pts: List<Pair<Float, Float>>) = Path().apply {
            pts.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(px(x), py(y)) else lineTo(px(x), py(y)) }
        }
        fun fillPath(line: Path, pts: List<Pair<Float, Float>>) = Path().apply {
            addPath(line); lineTo(px(pts.last().first), bottom); lineTo(px(pts.first().first), bottom); close()
        }
        if (upToBed.size >= 2) {
            val line = curvePath(upToBed)
            drawPath(fillPath(line, upToBed), Brush.verticalGradient(listOf(c.text1.copy(alpha = 0.20f), c.text1.copy(alpha = 0.02f)), startY = top, endY = bottom))
            drawPath(line, c.forecastLine, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
        }
        if (afterBed.size >= 2) {
            val line = curvePath(afterBed)
            drawPath(fillPath(line, afterBed), Brush.verticalGradient(listOf(c.text1.copy(alpha = 0.08f), c.text1.copy(alpha = 0.01f)), startY = top, endY = bottom))
            drawPath(line, c.windowPip, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))))
        }
        // past veil
        strip.nowX?.let { n -> drawRect(c.pastVeil, Offset(0f, top), Size(px(n), ch)) }

        // window pips and hour axis (full only)
        if (!compact) {
            windows.forEach { win -> drawPip(win, ::px, bottom + 6.dp.toPx(), c.windowPip) }
            val axisY = bottom + pipH.toPx() + 2.dp.toPx()
            val axisStyle = EbType.label.copy(color = c.text2)
            var lastRight = -1f
            hourTicks(strip.startMin, strip.spanMin, maxTicks).forEach { (x, h) ->
                val t = measurer.measure(hourTickText(h), axisStyle)
                val left = leftFor(t, px(x))
                if (left > lastRight + 4.dp.toPx()) {
                    drawText(t, topLeft = Offset(left, axisY))
                    lastRight = left + t.size.width
                }
            }
        }

        val laneY = bottom + pipH.toPx() + axisH.toPx() + 8.dp.toPx()
        val r = 11.dp.toPx()

        // now marker
        strip.nowX?.let { n ->
            val x = px(n)
            drawLine(c.text1, Offset(x, top), Offset(x, laneY + 20.dp.toPx()), 2.dp.toPx())
            drawCircle(c.text1, 5.dp.toPx(), Offset(x, top))
        }

        // marker lane; time labels in priority order (now, bed, last call, coffee), colliding ones dropped
        val timeStyle = EbType.label.copy(color = c.caffeine.ink)
        val laneLabels = mutableListOf<Pair<TextLayoutResult, Float>>()
        strip.nowX?.let { n ->
            val t = measurer.measure("Now", EbType.label.copy(color = c.text1, fontWeight = FontWeight.SemiBold))
            laneLabels += t to (px(n) + 6.dp.toPx()).coerceAtMost((w - t.size.width).coerceAtLeast(0f))
        }
        strip.coffeeXs.forEach { x ->
            drawCircle(c.caffeine.fill, r, Offset(px(x), laneY + r))
            drawCup(Offset(px(x), laneY + r), c.caffeineGlyph)
        }
        strip.lastCallX?.let { x ->
            drawCircle(c.caffeine.tint, r, Offset(px(x), laneY + r))
            drawCircle(c.caffeineLine, r - 1.dp.toPx(), Offset(px(x), laneY + r),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
            drawCup(Offset(px(x), laneY + r), c.caffeineLine)
        }
        strip.bedX?.let { x ->
            drawCircle(c.sleep.fill, r, Offset(px(x), laneY + r))
            drawMoon(Offset(px(x), laneY + r), Color.White, c.sleep.fill)
            val t = measurer.measure(time(x), EbType.label.copy(color = c.sleep.ink))
            laneLabels += t to leftFor(t, px(x))
        }
        strip.lastCallX?.let { x -> measurer.measure(time(x), timeStyle).let { t -> laneLabels += t to leftFor(t, px(x)) } }
        strip.coffeeXs.forEach { x -> measurer.measure(time(x), timeStyle).let { t -> laneLabels += t to leftFor(t, px(x)) } }
        val laneRows = packLabels(laneLabels.map { it.second }, laneLabels.map { it.first.size.width.toFloat() }, 4.dp.toPx(), 1)
        laneLabels.forEachIndexed { i, (t, left) ->
            if (laneRows[i] != null) drawText(t, topLeft = Offset(left, laneY + 2 * r + 2.dp.toPx()))
        }

        // scrubber: time, phase and energy level at the touched point
        scrubX?.let { sx ->
            val x = px(sx)
            drawLine(c.text2, Offset(x, top), Offset(x, bottom), 1.dp.toPx())
            val y = curveYAt(strip.curve, sx)
            if (y != null) {
                drawCircle(c.card, 6.dp.toPx(), Offset(x, py(y)))
                drawCircle(c.text1, 4.dp.toPx(), Offset(x, py(y)))
            }
            val phase = windows.firstOrNull { sx >= it.startX && sx < it.endX }?.label
            val text = listOfNotNull(time(sx), phase, y?.let(::alertnessWord)).joinToString(" · ")
            drawTip(measurer, text, EbType.label.copy(color = c.pillInk, fontWeight = FontWeight.SemiBold), c.pill, x, top - 24.dp.toPx())
        }
    }
}

/** Marker legend for the full strip, then a one-line [hint]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EnergyStripLegend(strip: EnergyStripUi, hint: String) {
    val c = ElioTheme.colors
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LegendItem("Phase window") {
            drawRoundRect(c.windowPip, Offset(0f, size.height / 2f - 2.dp.toPx()), Size(size.width, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
        }
        if (strip.baseline.isNotEmpty()) LegendItem("Without coffee") {
            drawLine(c.windowPip, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.dp.toPx(), cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx())))
        }
        if (strip.coffeeXs.isNotEmpty()) LegendItem("Coffee") {
            drawCircle(c.caffeine.fill, size.minDimension / 2f)
            drawCup(center, c.caffeineGlyph)
        }
        if (strip.lastCallX != null) LegendItem("Last call") {
            drawCircle(c.caffeine.tint, size.minDimension / 2f)
            drawCup(center, c.caffeineLine)
        }
        if (strip.bedX != null) LegendItem("Bed") {
            drawCircle(c.sleep.fill, size.minDimension / 2f)
            drawMoon(center, Color.White, c.sleep.fill)
        }
    }
    Text(hint, style = EbType.label, color = c.text2, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun LegendItem(text: String, icon: DrawScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp), onDraw = icon)
        Text(text, style = EbType.label, color = ElioTheme.colors.text2, modifier = Modifier.padding(start = 6.dp))
    }
}

private fun DrawScope.drawPip(w: WindowUi, px: (Float) -> Float, y: Float, color: Color) {
    drawRoundRect(color, Offset(px(w.startX), y), Size(px(w.endX) - px(w.startX), 4.dp.toPx()), CornerRadius(2.dp.toPx()))
}

private fun DrawScope.drawCup(c: Offset, color: Color) {
    val s = 1.dp.toPx()
    drawRoundRect(color, Offset(c.x - 5 * s, c.y - 3 * s), Size(8 * s, 7 * s), CornerRadius(1.5f * s))
    drawCircle(color, 2.5f * s, Offset(c.x + 4 * s, c.y), style = Stroke(1.2f * s))
}

private fun DrawScope.drawMoon(c: Offset, color: Color, cut: Color) {
    val r = 5.dp.toPx()
    drawCircle(color, r, c)
    drawCircle(cut, r * 0.85f, Offset(c.x + r * 0.55f, c.y - r * 0.35f))
}

/** Dashed "forecast" chip, 12/500 text2, 1px dashed border, radius 999. */
@Composable
private fun ForecastTag() {
    val c = ElioTheme.colors
    val stroke = c.forecastChipBorder
    Text(
        stringResource(R.string.forecast), style = EbType.label, color = c.text2,
        modifier = Modifier
            .dashedPill(stroke)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

private fun Modifier.dashedPill(color: Color): Modifier = this.drawBehind {
    drawRoundRect(
        color, cornerRadius = CornerRadius(size.height / 2f),
        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
    )
}

@Preview(showBackground = true) @Composable private fun StripLight() = ElioTheme(false) { StripSample(true) }

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun StripDark() = ElioTheme(true) { StripSample(true) }

@Preview(showBackground = true) @Composable private fun StripFullLight() = ElioTheme(false) { StripSample(false) }

@Composable private fun StripSample(compact: Boolean) {
    val curve = (0..40).map { i ->
        val x = i / 40f
        x to (0.5f + 0.3f * kotlin.math.sin(x * 12f) - 0.1f * x).coerceIn(0.05f, 0.95f)
    }
    val strip = EnergyStripUi(
        "Sharp until 11:30", curve, 0.25f,
        listOf(
            WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, "Sharp", 0.17f, 0.30f),
            WindowUi(io.github.srejitk.elio.engine.WindowKind.DIP, "Dip", 0.36f, 0.47f),
            WindowUi(io.github.srejitk.elio.engine.WindowKind.SECOND_WIND, "Second wind", 0.58f, 0.78f),
            WindowUi(io.github.srejitk.elio.engine.WindowKind.WIND_DOWN, "Wind-down", 0.88f, 1f),
        ),
        listOf(0.14f), 0.44f, 0.9f, "Dip from 12:30. Last call 14:00.",
    )
    Column(Modifier.background(ElioTheme.colors.card).padding(16.dp)) { EnergyStrip(strip, compact, onClick = {}) }
}
