package io.github.srejitk.elio.ui.screens.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.ForecastChip
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.Scene
import io.github.srejitk.elio.ui.components.curveYAt
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/** The planned activity on the curve: [activity] null = sleep (wind down). [atHour] is clock hours, may pass 24. */
data class SceneAsk(val activity: Activity?, val atHour: Float, val line1: String, val line2: String)

/** A finished activity: a small check mark on the curve at [atHour] with [label] beside it. */
data class SceneDone(val atHour: Float, val label: String)

private const val W = 390f
private const val BASE = 188f
private const val PLOT = 84f
private const val X0 = 20f
private const val X1 = 370f
internal fun sceneX(h: Float, hStart: Float, spanH: Float): Float =
    if (spanH <= 0f) X0 else X0 + (h - hStart) * (X1 - X0) / spanH

internal fun sceneTicks(hStart: Float, spanH: Float): List<Float> =
    generateSequence(kotlin.math.ceil(hStart / 3f) * 3f) { it + 3f }.takeWhile { it <= hStart + spanH }.toList()

/**
 * The lit band at the top of Today: dashed forecast with a now marker, today's ask as a bordered callout with a
 * stem, the done mark, window lanes, last call and bed. [ask] and [done] come from the day plan, not the strip.
 */
@Composable
fun TodayScene(strip: EnergyStripUi, onPlan: () -> Unit, ask: SceneAsk? = null, done: SceneDone? = null) {
    val c = ElioTheme.colors
    val measurer = rememberTextMeasurer()
    val pBell = rememberVectorPainter(Glyphs.bell)
    val pCheck = rememberVectorPainter(Glyphs.check)
    val pWalk = rememberVectorPainter(Glyphs.walk)
    val pPaddle = rememberVectorPainter(Glyphs.paddle)
    val pShuttle = rememberVectorPainter(Glyphs.shuttle)
    val pDumbbell = rememberVectorPainter(Glyphs.dumbbell)
    val pCup = rememberVectorPainter(Glyphs.cup)
    val pMoon = rememberVectorPainter(Glyphs.moon)
    val hStart = strip.startMin / 60f
    fun hourOf(x: Float) = hStart + x * strip.spanMin / 60f
    fun px(h: Float) = sceneX(h, hStart, strip.spanMin / 60f)
    fun xFrac(h: Float) = (h - hStart) * 60f / strip.spanMin
    fun py(y: Float) = BASE - 8f - y * PLOT
    fun clock(h: Float): String { val m = Math.round(h * 60); return "%02d:%02d".format(m / 60 % 24, m % 60) }
    val nowH = strip.nowX?.let { hourOf(it) }
    fun askPaint(a: SceneAsk): Pair<Painter, ActivityColors> = when (a.activity) {
        null -> pBell to c.sleep
        Activity.WALK, Activity.EVERYDAY -> pWalk to c.walk
        Activity.TABLE_TENNIS -> pPaddle to c.tableTennis
        Activity.BADMINTON -> pShuttle to c.badminton
        else -> pDumbbell to c.activity(a.activity)
    }

    Scene(height = 306.dp) {
        Box(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 16.dp)) { ForecastChip() }
        Canvas(
            Modifier.fillMaxSize()
                .semantics {
                    contentDescription = "Energy forecast for today"
                    if (ask != null) onClick(label = "Open energy plan" + (ask.activity?.let { ": $it" } ?: "")) { onPlan(); true }
                }
                .pointerInput(ask) {
                    detectTapGestures { o ->
                        val u = size.width / W
                        if (ask != null && askBounds(strip, ask, measurer, u, ::px, ::py, density).contains(o)) onPlan()
                    }
                },
        ) {
            val u = size.width / W
            fun x(v: Float) = v * u
            val lbl = EbType.label
            val baseColor = c.base

            // curve + fill
            val pts = strip.curve.map { (xf, y) -> Offset(x(px(hourOf(xf))), py(y) * u) }
            if (pts.size >= 2) {
                val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                val fill = Path().apply { addPath(line); lineTo(pts.last().x, BASE * u); lineTo(pts.first().x, BASE * u); close() }
                val topY = pts.minOf { it.y }
                drawPath(fill, Brush.verticalGradient(listOf(c.text1.copy(alpha = c.scene.curveA), c.text1.copy(alpha = c.scene.curveB)), startY = topY, endY = BASE * u))
                drawPath(line, c.forecastLine, style = Stroke(1.5f * u, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * u, 4f * u))))
            }
            // axis + ticks + hours
            val tickHours = sceneTicks(hStart, strip.spanMin / 60f)
            tickHours.forEach { h -> drawLine(c.scene.hairline, Offset(x(px(h)), BASE * u), Offset(x(px(h)), (BASE + 5f) * u), 1f * u) }
            drawLine(c.scene.hairline, Offset(x(X0), BASE * u), Offset(x(X1), BASE * u), 1f * u)
            tickHours.forEach { h ->
                val s = "%02d".format(h.toInt() % 24)
                text(measurer, s, lbl.copy(color = c.text2), x(px(h)), (BASE + 20f) * u, if (h == tickHours.first()) 0 else 1)
            }
            // windows: pip for each, label for current + next
            val wins = strip.windows.filter { it.endX - it.startX > 0.005f }
            val cur = wins.indexOfFirst { strip.nowX != null && strip.nowX >= it.startX && strip.nowX < it.endX }
            var prevEnd = -1e9f
            wins.forEachIndexed { i, w ->
                val a = px(hourOf(w.startX)); val b = px(hourOf(w.endX))
                val on = i == cur; val nxt = cur >= 0 && i == cur + 1
                drawRoundRect(c.text1.copy(alpha = if (on) .6f else .28f), Offset(x(a + 1f), (BASE + 32f) * u),
                    Size(x(maxOf(b - a - 3f, 4f)), 4f * u), CornerRadius(2f * u))
                if (on || nxt) {
                    val style = lbl.copy(color = if (on) c.text1 else c.text2, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                    val tl = measurer.measure(w.label, style)
                    val left = maxOf(x(a + 4f), prevEnd + 14f * u)
                    drawText(tl, topLeft = Offset(left, (BASE + 54f) * u - tl.firstBaseline))
                    prevEnd = left + tl.size.width
                }
            }
            // past veil
            if (nowH != null) { // set exactly when strip.nowX is
                val nx = x(px(nowH))
                val top = 0f
                val h = (BASE + 16f) * u
                drawIntoCanvas { cv ->
                    cv.saveLayer(Rect(0f, top, size.width, h), Paint())
                    drawRect(
                        Brush.horizontalGradient(0f to baseColor.copy(alpha = .5f), .72f to baseColor.copy(alpha = .5f), 1f to baseColor.copy(alpha = 0f), startX = nx - W * u, endX = nx),
                        Offset(nx - W * u, top), Size(W * u, h),
                    )
                    drawRect(
                        Brush.verticalGradient(0f to Color.Transparent, .3f to Color.Black, .8f to Color.Black, 1f to Color.Transparent, startY = top, endY = h),
                        Offset(0f, top), Size(size.width, h), blendMode = BlendMode.DstIn,
                    )
                    cv.restore()
                }
            }
            // done mark
            if (done != null) {
                val cx = px(done.atHour); val cy = py(curveYAt(strip.curve, xFrac(done.atHour)) ?: 0.5f)
                val above = py(curveYAt(strip.curve, xFrac(done.atHour - 1.5f)) ?: 0.5f) > cy
                text(measurer, done.label, EbType.label.copy(color = c.text2), x(cx - 14f), (if (above) cy - 8f else cy + 20f) * u, 2)
                drawRoundRect(c.tableTennis.fill.copy(alpha = .28f), Offset(x(cx - 9f), (cy - 9f) * u), Size(18f * u, 18f * u), CornerRadius(6f * u))
                glyph(pCheck, c.tableTennis.ink, x(cx - 7.2f), (cy - 7.2f) * u, 14.4f * u)
            }
            // ask: stem, callout, marker
            if (ask != null) {
                val (gp, col) = askPaint(ask)
                val cx = px(ask.atHour); val cy = py(curveYAt(strip.curve, xFrac(ask.atHour)) ?: 0.5f)
                val t1 = measurer.measure(ask.line1, EbType.caption.copy(fontWeight = FontWeight.SemiBold, color = col.ink))
                val t2 = measurer.measure(ask.line2, lbl.copy(color = c.text1))
                val w = maxOf(t1.size.width, t2.size.width) / u + 24f
                val left = (cx - w / 2f).coerceIn(X0, X1 - w)
                drawLine(col.fill, Offset(x(cx), 74f * u), Offset(x(cx), (cy - 13f) * u), 1.5f * u, StrokeCap.Round)
                drawRoundRect(col.tint, Offset(x(left), 34f * u), Size(w * u, 40f * u), CornerRadius(12f * u))
                drawRoundRect(col.fill, Offset(x(left), 34f * u), Size(w * u, 40f * u), CornerRadius(12f * u), Stroke(1.5f * u))
                drawText(t1, topLeft = Offset(x(left + 12f), (34f + 17f) * u - t1.firstBaseline))
                drawText(t2, topLeft = Offset(x(left + 12f), (34f + 32f) * u - t2.firstBaseline))
                drawRoundRect(col.tint, Offset(x(cx - 11.25f), (cy - 11.25f) * u), Size(22.5f * u, 22.5f * u), CornerRadius(8f * u))
                drawRoundRect(col.fill, Offset(x(cx - 11.25f), (cy - 11.25f) * u), Size(22.5f * u, 22.5f * u), CornerRadius(8f * u), Stroke(1.5f * u))
                if (ask.activity == Activity.TABLE_TENNIS) paddle(col.ink, x(cx - 10f), (cy - 10f) * u, 20f * u / 24f)
                else glyph(gp, col.ink, x(cx - 10f), (cy - 10f) * u, 20f * u)
            }
            // lane C: last call, bed
            val dashed = PathEffect.dashPathEffect(floatArrayOf(2f * u, 3f * u))
            strip.lastCallX?.let { lx ->
                val past = strip.nowX != null && strip.nowX > lx
                val lh = hourOf(lx); val cx = px(lh); val ly = BASE + 76f
                val a = if (past) .6f else 1f
                drawLine(c.caffeine.line.copy(alpha = .7f * a), Offset(x(cx), (BASE + 8f) * u), Offset(x(cx), (ly - 11f) * u), 1f * u, pathEffect = dashed)
                val gx = cx.coerceIn(X0 + 10f, X1 - 10f)
                val ctr = Offset(x(gx), ly * u)
                if (past) {
                    drawCircle(c.reserveStrong, 10f * u, ctr, style = Stroke(1.5f * u))
                    glyph(pCheck, c.text2, ctr.x - 7.5f * u, ctr.y - 7.5f * u, 15f * u)
                } else {
                    drawCircle(c.caffeine.tint, 10f * u, ctr)
                    drawCircle(c.caffeine.line, 10f * u, ctr, style = Stroke(1.5f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * u, 2.5f * u))))
                    glyph(pCup, c.caffeine.ink, ctr.x - 7.5f * u, ctr.y - 7.5f * u, 15f * u)
                }
                text(measurer, if (past) "Last call passed" else "Last call ${clock(lh)}",
                    lbl.copy(fontWeight = FontWeight.SemiBold, color = if (past) c.text2 else c.caffeine.ink), x(gx - 15f), (ly + 4f) * u, 2)
            }
            strip.bedX?.let { bxf ->
                val bh = hourOf(bxf); val cx = px(bh).coerceAtMost(X1); val ly = BASE + 102f
                drawLine(c.sleep.fill.copy(alpha = .7f), Offset(x(cx), (BASE + 8f) * u), Offset(x(cx), (ly - 11f) * u), 1f * u, pathEffect = dashed)
                val gx = cx.coerceAtMost(X1 - 11f)
                val ctr = Offset(x(gx), ly * u)
                drawCircle(c.sleep.fill, 11f * u, ctr)
                glyph(pMoon, c.sleep.pillInk, ctr.x - 7f * u, ctr.y - 7f * u, 14f * u)
                text(measurer, "Bed by ${clock(bh)}", lbl.copy(fontWeight = FontWeight.SemiBold, color = c.sleep.ink), x(gx - 15f), (ly + 4f) * u, 2)
            }
            // now marker
            if (nowH != null) { // set exactly when strip.nowX is
                val nxD = px(nowH)
                val ny = py(curveYAt(strip.curve, strip.nowX) ?: 0.5f)
                drawLine(c.text1, Offset(x(nxD), 84f * u), Offset(x(nxD), BASE * u), 2f * u, StrokeCap.Round)
                drawCircle(c.text1, 5.5f * u, Offset(x(nxD), ny * u))
                drawCircle(baseColor, 5.5f * u, Offset(x(nxD), ny * u), style = Stroke(2.5f * u))
                val pw = 78f
                var pl = (nxD - pw / 2f).coerceIn(16f, W - 16f - pw)
                val py0 = BASE - 26f
                // near the ask's marker (the wind-down bell late in the day) the pill steps aside rather than cover it
                if (ask != null) {
                    val ax = px(ask.atHour); val ay = py(curveYAt(strip.curve, xFrac(ask.atHour)) ?: 0.5f)
                    val m = Rect(ax - 15.25f, ay - 15.25f, ax + 15.25f, ay + 15.25f)
                    if (pl < m.right && pl + pw > m.left && py0 < m.bottom && py0 + 22f > m.top) {
                        pl = if (m.left - pw >= 16f) m.left - pw else (m.right).coerceAtMost(W - 16f - pw)
                    }
                }
                drawRoundRect(c.pill, Offset(x(pl), py0 * u), Size(pw * u, 22f * u), CornerRadius(11f * u))
                text(measurer, "Now ${clock(nowH)}", lbl.copy(fontWeight = FontWeight.Bold, color = c.pillInk), x(pl + pw / 2f), (py0 + 15f) * u, 1)
            }
        }
    }
}

/** Tap target around the callout and its marker, in canvas px. */
private fun askBounds(
    strip: EnergyStripUi, ask: SceneAsk, m: TextMeasurer, u: Float, px: (Float) -> Float, py: (Float) -> Float, density: Float,
): Rect {
    val cx = px(ask.atHour)
    val xf = (ask.atHour - strip.startMin / 60f) * 60f / strip.spanMin
    val cy = py(curveYAt(strip.curve, xf) ?: 0.5f)
    val w = maxOf(
        m.measure(ask.line1, EbType.caption.copy(fontWeight = FontWeight.SemiBold)).size.width,
        m.measure(ask.line2, EbType.label).size.width,
    ) / u + 24f
    val left = (cx - w / 2f).coerceIn(X0, X1 - w)
    return Rect(left * u, 34f * u, (left + w) * u, (cy + 24f) * u).let { Rect(minOf(it.left, (cx - 24f) * u), it.top, maxOf(it.right, (cx + 24f) * u), it.bottom) }
}

/** The r5 table-tennis mark: filled blade, thick handle, ball. Drawn on the 24 grid scaled by [k]. */
private fun DrawScope.paddle(tint: Color, x: Float, y: Float, k: Float) {
    translate(x, y) {
        withTransform({ rotate(-40f, Offset(13.2f * k, 9.8f * k)) }) {
            drawOval(tint, Offset((13.2f - 6.6f) * k, (9.8f - 5.4f) * k), Size(13.2f * k, 10.8f * k))
        }
        drawLine(tint, Offset(8.6f * k, 15.2f * k), Offset(5f * k, 19.2f * k), 4.4f * k, StrokeCap.Round)
        drawCircle(tint, 1.7f * k, Offset(20.4f * k, 19f * k))
    }
}

private fun DrawScope.glyph(p: Painter, tint: Color, x: Float, y: Float, size: Float) {
    translate(x, y) { with(p) { draw(Size(size, size), colorFilter = ColorFilter.tint(tint)) } }
}

/** Draws [s] with its first baseline at [baseline]; anchor 0 = start at x, 1 = centred, 2 = ends at x. */
private fun DrawScope.text(m: TextMeasurer, s: String, style: TextStyle, x: Float, baseline: Float, anchor: Int) {
    val t = m.measure(s, style)
    val left = when (anchor) { 0 -> x; 1 -> x - t.size.width / 2f; else -> x - t.size.width }
    drawText(t, topLeft = Offset(left, baseline - t.firstBaseline))
}
