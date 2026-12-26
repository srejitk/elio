package io.github.srejitk.elio.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.ChartFrame
import io.github.srejitk.elio.ui.components.growFromBaseline
import io.github.srejitk.elio.ui.components.selectedRing
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ChartFrameShotTest {
    private val heights = listOf(40, 60, 80, 100, 70, 50, 90)

    @Composable private fun Bars() {
        val c = ElioTheme.colors
        Row(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            heights.forEachIndexed { i, h ->
                Box(
                    Modifier.weight(1f).height(h.dp)
                        .selectedRing(i == 3, c.sleep.ink)
                        .clip(RoundedCornerShape(6.dp)).background(c.sleep.fill)
                        .growFromBaseline(i, play = false),
                )
            }
        }
    }

    @Test fun sevenBarsSelected() = shoot("chartframe", "seven-bars-selected", height = 320) {
        ChartFrame("Last 7 nights", "Bars show hours asleep.", Modifier.padding(16.dp)) { Bars() }
    }

    @Test fun withHint() = shoot("chartframe", "with-hint", height = 320) {
        ChartFrame("Last 14 nights", "Taller bars mean longer sleep.", Modifier.padding(16.dp), hint = "Tap a night") { Bars() }
    }

    @Test fun longCaption() = shoot("chartframe", "long-caption", height = 360) {
        ChartFrame(
            "Last 14 nights", "Each bar is one night of sleep; the ringed bar is the night you picked, and the dashed line is your usual bedtime across the whole fortnight.",
            Modifier.padding(16.dp), hint = "Tap a night",
        ) { Bars() }
    }

    @Test fun font130() = shoot("chartframe", "font130", fontScale = 1.3f, height = 380) {
        ChartFrame("Last 14 nights", "Taller bars mean longer sleep.", Modifier.padding(16.dp), hint = "Tap a night") { Bars() }
    }

    @Test fun ringOffNoDraw() = runComposeUiTest {
        val bg = Color(0xFF123456)
        setContent {
            ElioTheme(dark = false) {
                Box(Modifier.testTag("box").size(60.dp).background(bg).padding(20.dp)) {
                    Box(Modifier.size(20.dp).selectedRing(false, Color.Red).background(bg))
                }
            }
        }
        val px = onNodeWithTag("box").captureToImage().toPixelMap()
        for (x in 0 until px.width) for (y in 0 until px.height) assertEquals(bg, px[x, y])
    }

    @Test fun ringOnDraws() = runComposeUiTest {
        val bg = Color(0xFF123456)
        setContent {
            ElioTheme(dark = false) {
                Box(Modifier.testTag("box").size(60.dp).background(bg).padding(20.dp)) {
                    Box(Modifier.size(20.dp).selectedRing(true, Color.Red).background(bg))
                }
            }
        }
        val px = onNodeWithTag("box").captureToImage().toPixelMap()
        var red = false
        for (x in 0 until px.width) for (y in 0 until px.height) if (px[x, y] != bg) red = true
        assertTrue(red)
    }

    @Test fun reducedMotionFullHeight() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalAnimationsOff provides true) {
                Box(Modifier.testTag("bar").size(20.dp).growFromBaseline(index = 5).background(Color.Red))
            }
        }
        mainClock.advanceTimeByFrame()
        val px = onNodeWithTag("bar").captureToImage().toPixelMap()
        assertEquals(Color.Red, px[px.width / 2, 0])
    }
}
