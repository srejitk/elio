package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.state.CaffeinePoint
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlin.math.roundToInt

/** Screen-reader summary of the caffeine curve: peak mg and time, and when it turns late. */
internal fun caffeineDescription(points: List<CaffeinePoint>, lateX: Float, tooLateX: Float, startMin: Int, spanMin: Int): String {
    val peak = points.maxByOrNull { it.mg }?.takeIf { it.mg >= 1f } ?: return "No caffeine logged today."
    fun t(x: Float) = hourLabel(x, startMin, spanMin)
    return "Caffeine in body peaks at ${peak.mg.roundToInt()} mg around ${t(peak.x)}. " +
        "Getting late from ${t(lateX)}, too late for sleep from ${t(tooLateX)}."
}

/**
 * "Caffeine in body" curve (x 0..1 over the waking day) plus the three-step Fine / Getting late / Too late bar
 * and the hour axis. points: measured body mg, solid. Anything from [forecastFromX] on is drawn dashed
 * (a planned cup); default draws all solid. lateX and tooLateX are the 0..1 step boundaries. startMin and
 * spanMin place x on the clock (default 06:00 to 24:00). No caffeine: one line instead of an empty plot
 * ([emptyText] false leaves that line to the caller). Same x inset as the energy strip, so the two align.
 * Tap, or touch and hold then drag, to read mg at a time.
 */
@Composable
fun CaffeineBand(
    points: List<CaffeinePoint>, lateX: Float, tooLateX: Float,
    modifier: Modifier = Modifier, forecastFromX: Float? = null,
    startMin: Int = 360, spanMin: Int = 1080, maxTicks: Int = 7, emptyText: Boolean = true,
) {
    val c = ElioTheme.colors
    val measurer = rememberTextMeasurer()
    val label = EbType.label.copy(color = c.caffeine.ink)
    val axis = EbType.label.copy(color = c.text2)
    val hasCaffeine = points.any { it.mg >= 1f }
    var scrubX by remember { mutableStateOf<Float?>(null) }
    Column(modifier.fillMaxWidth()) {
        if (!hasCaffeine) {
            if (emptyText) Text(stringResource(R.string.no_caffeine_logged_today), style = EbType.body, color = c.text2, modifier = Modifier.padding(vertical = 8.dp))
        } else Canvas(
            Modifier.fillMaxWidth().height(88.dp)
                .semantics { contentDescription = caffeineDescription(points, lateX, tooLateX, startMin, spanMin) }
                .scrubInput({ scrubX }) { scrubX = it },
        ) {
            val w = size.width
            val h = size.height
            val padX = CHART_PAD_X.toPx()
            fun px(x: Float) = padX + ChartMath.xAt(x, w - 2 * padX)
            val plotTop = 20.dp.toPx()
            val peak = points.maxByOrNull { it.mg }
            val maxMg = (peak?.mg ?: 0f).coerceAtLeast(1f)
            fun yOf(mg: Float) = h - 2f - (mg / maxMg).coerceIn(0f, 1f) * (h - 2f - plotTop)
            fun pt(p: CaffeinePoint) = Offset(px(p.x), yOf(p.mg))
            // y scale: dashed guide at the peak, its mg above the peak so it stays in view when scrolled
            drawLine(c.divider, Offset(0f, yOf(maxMg)), Offset(w, yOf(maxMg)), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx())))
            val peakText = measurer.measure("${maxMg.roundToInt()} mg", axis)
            val peakLeft = ((peak?.let { px(it.x) } ?: 0f) - peakText.size.width / 2f).coerceIn(0f, (w - peakText.size.width).coerceAtLeast(0f))
            drawText(peakText, topLeft = Offset(peakLeft, 0f))
            val solid = points.filter { forecastFromX == null || it.x <= forecastFromX }
            val dashed = if (forecastFromX == null) emptyList() else points.filter { it.x >= forecastFromX }
            if (solid.size >= 2) {
                val line = Path().apply { solid.forEachIndexed { i, p -> val o = pt(p); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                val fill = Path().apply {
                    addPath(line); lineTo(pt(solid.last()).x, h); lineTo(pt(solid.first()).x, h); close()
                }
                drawPath(fill, Brush.verticalGradient(listOf(c.caffeine.fill.copy(alpha = 0.55f), c.caffeine.fill.copy(alpha = 0.12f))))
                drawPath(line, c.caffeineLine, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
            }
            if (dashed.size >= 2) {
                val line = Path().apply { dashed.forEachIndexed { i, p -> val o = pt(p); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                drawPath(line, c.caffeineLine, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                if (forecastFromX != null) { // always set when there is a dashed part
                    val x = px(forecastFromX)
                    drawLine(c.caffeineLine, Offset(x, plotTop), Offset(x, h), 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx())))
                }
            }
            drawLine(c.divider, Offset(0f, h - 1f), Offset(w, h - 1f), 1.dp.toPx())
            scrubX?.let { sx ->
                val x = px(sx)
                val mg = curveYAt(points.map { it.x to it.mg }, sx) ?: 0f
                drawLine(c.caffeineLine, Offset(x, plotTop), Offset(x, h), 1.dp.toPx())
                drawCircle(c.card, 6.dp.toPx(), Offset(x, yOf(mg)))
                drawCircle(c.caffeineLine, 4.dp.toPx(), Offset(x, yOf(mg)))
                val planned = forecastFromX != null && sx > forecastFromX
                val text = "${hourLabel(sx, startMin, spanMin)} · ${mg.roundToInt()} mg" + if (planned) " planned" else ""
                drawTip(measurer, text, EbType.label.copy(color = c.pillInk, fontWeight = FontWeight.SemiBold), c.pill, x, 0f)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            val w = size.width
            val padX = CHART_PAD_X.toPx()
            val r = CornerRadius(3.dp.toPx())
            val a = padX + ChartMath.xAt(lateX, w - 2 * padX)
            val b = padX + ChartMath.xAt(tooLateX, w - 2 * padX)
            val g = 2.dp.toPx()
            drawRoundRect(c.caffeine.tint, Offset(0f, 0f), Size((a - g).coerceAtLeast(0f), size.height), r)
            drawRoundRect(c.caffeineMid, Offset(a, 0f), Size((b - a - g).coerceAtLeast(0f), size.height), r)
            drawRoundRect(c.caffeine.fill, Offset(b, 0f), Size((w - b).coerceAtLeast(0f), size.height), r)
        }
        Canvas(Modifier.fillMaxWidth().height(40.dp).padding(top = 4.dp)) {
            val w = size.width
            val padX = CHART_PAD_X.toPx()
            fun px(x: Float) = padX + ChartMath.xAt(x, w - 2 * padX)
            val a = px(lateX)
            val b = px(tooLateX)
            // step labels: centred in their step, kept inside it where they fit
            listOf(Triple("Fine", 0f, a), Triple("Getting late", a, b), Triple("Too late for sleep", b, w)).forEach { (s, from, to) ->
                val t = measurer.measure(s, label)
                val left = ((from + to) / 2f - t.size.width / 2f).coerceIn(from, (to - t.size.width).coerceAtLeast(from))
                    .coerceIn(0f, (w - t.size.width).coerceAtLeast(0f))
                drawText(t, topLeft = Offset(left, 0f))
            }
            var lastRight = -1f
            hourTicks(startMin, spanMin, maxTicks).forEach { (x, hour) ->
                val t = measurer.measure(hourTickText(hour), axis)
                val left = (px(x) - t.size.width / 2f).coerceIn(0f, (w - t.size.width).coerceAtLeast(0f))
                if (left > lastRight + 4.dp.toPx()) {
                    drawText(t, topLeft = Offset(left, 18.dp.toPx()))
                    lastRight = left + t.size.width
                }
            }
        }
    }
}

@Preview(showBackground = true) @Composable private fun CaffeineLight() = ElioTheme(false) { CaffeineSample() }

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun CaffeineDark() = ElioTheme(true) { CaffeineSample() }

@Composable private fun CaffeineSample() {
    val pts = listOf(0.1f to 0f, 0.15f to 90f, 0.2f to 80f, 0.35f to 50f, 0.5f to 35f, 0.62f to 30f)
        .map { CaffeinePoint(it.first, it.second) } + listOf(CaffeinePoint(0.62f, 30f), CaffeinePoint(0.7f, 110f), CaffeinePoint(0.95f, 40f))
    Box(Modifier.background(ElioTheme.colors.card).padding(16.dp)) {
        CaffeineBand(pts, lateX = 0.33f, tooLateX = 0.5f, forecastFromX = 0.62f)
    }
}
