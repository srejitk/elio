package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.state.CaffeinePoint
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlin.math.roundToInt

/** How many viewport widths the day spans: about 6 hours per screen, never narrower than the viewport, at most 5
 * (a full day plus the evening before). */
internal fun timelineWidthFactor(spanMin: Int): Float = (spanMin / 360f).coerceIn(1f, 5f)

/** Initial scroll so now sits a third of the way into the viewport; 0 without a now marker. */
internal fun initialScrollPx(nowX: Float?, contentPx: Float, viewportPx: Float): Int {
    if (nowX == null) return 0
    val max = (contentPx - viewportPx).coerceAtLeast(0f)
    return (nowX.coerceIn(0f, 1f) * contentPx - viewportPx / 3f).coerceIn(0f, max).roundToInt()
}

/** Fades the content into [color] at whichever viewport edge has more to scroll to. */
private fun Modifier.edgeFade(scroll: ScrollState, viewportPx: Float, color: Color): Modifier = drawWithContent {
    drawContent()
    val fw = 24.dp.toPx()
    val l = scroll.value.toFloat()
    if (scroll.value > 0) {
        drawRect(Brush.horizontalGradient(listOf(color, Color.Transparent), startX = l, endX = l + fw), Offset(l, 0f), Size(fw, size.height))
    }
    if (scroll.value < scroll.maxValue) {
        val r = l + viewportPx
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color), startX = r - fw, endX = r), Offset(r - fw, 0f), Size(fw, size.height))
    }
}

/**
 * Energy and caffeine screen chart: the full energy strip and the caffeine band on one wide canvas inside a
 * single horizontal scroll, so both hour axes stay aligned. Opens scrolled to now; swipe right to reach late-night doses from yesterday. The title, [caffeineHeader]
 * (pinned to the viewport while the plots scroll under it) and the legend stay put. Scrubbing is tap, or touch
 * and hold then drag, so swipes always pan.
 */
@Composable
fun EnergyTimeline(
    strip: EnergyStripUi,
    caffeine: List<CaffeinePoint>,
    lateX: Float,
    tooLateX: Float,
    caffeineHeader: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ElioTheme.colors
    val scroll = rememberScrollState()
    val hasCaffeine = caffeine.any { it.mg >= 1f }
    // hourly ticks once the day is wide enough for them
    val ticks = strip.spanMin / 60 + 2
    Column(modifier.fillMaxWidth()) {
        EnergyStripTitle(strip)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val viewport = maxWidth
            val content = viewport * timelineWidthFactor(strip.spanMin)
            val density = LocalDensity.current
            val viewportPx = with(density) { viewport.toPx() }
            val contentPx = with(density) { content.toPx() }
            LaunchedEffect(contentPx) { scroll.scrollTo(initialScrollPx(strip.nowX, contentPx, viewportPx)) }
            val fade = Modifier.edgeFade(scroll, viewportPx, c.card)
            Column(Modifier.testTag("energyTimeline").horizontalScroll(scroll).width(content)) {
                EnergyStripPlot(strip, compact = false, modifier = fade, maxTicks = ticks)
                // pinned: shifted by the scroll offset so it stays in the viewport
                Column(Modifier.width(viewport).offset { IntOffset(scroll.value, 0) }) {
                    caffeineHeader()
                    if (!hasCaffeine) Text(stringResource(R.string.no_caffeine_logged_today), style = EbType.body, color = c.text2, modifier = Modifier.padding(vertical = 8.dp))
                }
                CaffeineBand(
                    caffeine, lateX, tooLateX, modifier = fade,
                    startMin = strip.startMin, spanMin = strip.spanMin, maxTicks = ticks, emptyText = false,
                )
            }
        }
        EnergyStripLegend(strip, "Higher = more alert. Swipe for the rest of the day; tap, or touch and hold then drag, to read a time.")
    }
}

@Preview(showBackground = true, widthDp = 360) @Composable private fun TimelineLight() = ElioTheme(false) {
    val strip = EnergyStripUi(
        "Coffee by 14:00", listOf(0f to .3f, .12f to .8f, .3f to .9f, .4f to .35f, .5f to .5f, .62f to .85f, .8f to .45f, 1f to .2f), .24f,
        emptyList(), listOf(.1f), .44f, .94f, "", startMin = 405, spanMin = 960,
    )
    val pts = listOf(CaffeinePoint(0f, 0f), CaffeinePoint(.1f, 0f), CaffeinePoint(.15f, 95f), CaffeinePoint(.5f, 60f), CaffeinePoint(1f, 20f))
    Box(Modifier.background(ElioTheme.colors.card).padding(16.dp)) {
        EnergyTimeline(strip, pts, .45f, .6f, { Text("Caffeine in body", style = EbType.rowTitle, color = ElioTheme.colors.caffeine.ink) })
    }
}
