package io.github.srejitk.elio.ui.screens.energy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlin.math.roundToInt

private const val START_HOUR = 8f
private const val END_HOUR = 24f
private const val SPAN_HOURS = END_HOUR - START_HOUR

/**
 * Caffeine at a glance: 44dp strip from 08:00 to 24:00. Solid line with 15% amber fill to [nowHour],
 * dashed forecast after including [pending], faint sleep-safe line, purple bed tick and an amber dot
 * at bed when the level there is over the safe line.
 */
@Composable
fun CaffeineStrip(forecast: CoffeeForecast, nowHour: Float, pending: Pair<Float, Int>?, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Canvas(modifier.fillMaxWidth().height(44.dp)) {
        val w = size.width
        val h = size.height
        val top = h * (6f / 44f)
        val bottom = h * (41f / 44f)
        val plotH = bottom - top
        val maxMg = maxOf(110f, forecast.safeMg * 2.75f)

        fun xOf(hour: Float) = ((hour - START_HOUR) / SPAN_HOURS * w).coerceIn(0f, w)
        fun hourAt(x: Float) = START_HOUR + x / w * SPAN_HOURS
        fun yOf(mg: Float) = (bottom - mg / maxMg * plotH).coerceIn(top, bottom)

        fun levelPath(fromX: Float, toX: Float, extra: Pair<Float, Int>?): Path? {
            if (toX <= fromX) return null
            val n = ((toX - fromX) / w * 320f).roundToInt().coerceAtLeast(2)
            val path = Path()
            for (i in 0..n) {
                val x = fromX + (toX - fromX) * i / n
                val y = yOf(forecast.level(hourAt(x), extra))
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            return path
        }

        fun fillPath(line: Path, fromX: Float, toX: Float) = Path().apply {
            addPath(line)
            lineTo(toX, bottom)
            lineTo(fromX, bottom)
            close()
        }

        val safeY = yOf(forecast.safeMg)
        drawLine(
            c.text3.copy(alpha = 0.6f), Offset(0f, safeY), Offset(w, safeY), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx())),
        )

        val bedX = xOf(forecast.bedHour)
        drawLine(c.sleep.fill, Offset(bedX, 0f), Offset(bedX, h), 1.5.dp.toPx())

        val nowX = xOf(nowHour)
        val solid = levelPath(0f, nowX, null)
        if (solid != null) {
            drawPath(fillPath(solid, 0f, nowX), c.caffeine.fill.copy(alpha = 0.15f))
            drawPath(solid, c.caffeine.fill, style = Stroke(2.dp.toPx()))
        }

        val dashed = levelPath(nowX, w, pending)
        if (dashed != null) {
            drawPath(
                dashed, c.caffeine.fill,
                style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
            )
        }

        val atBed = forecast.level(forecast.bedHour, pending)
        if (atBed > forecast.safeMg) {
            drawCircle(c.caffeine.fill, 3.5.dp.toPx(), Offset(bedX, yOf(atBed)))
        }
    }
}
