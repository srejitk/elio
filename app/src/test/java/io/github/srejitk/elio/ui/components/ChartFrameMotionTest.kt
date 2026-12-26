package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ChartFrameMotionTest {
    @get:Rule val rule = createComposeRule()

    private fun content(bar: Modifier, off: Boolean) = rule.setContent {
        CompositionLocalProvider(LocalAnimationsOff provides off) {
            Box(Modifier.testTag("stage").size(60.dp).background(Color.White), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp).then(bar).background(Color.Red))
            }
        }
    }

    @Test fun reduced_motion_bar_is_full_height_on_first_frame() {
        rule.mainClock.autoAdvance = false
        content(Modifier.growFromBaseline(index = 3), off = true)
        val px = rule.onNodeWithTag("stage").captureToImage().toPixelMap()
        // top row of the 40dp bar (stage y = 10) is already painted
        assertEquals(Color.Red, px[30, 11])
    }

    @Test fun animated_bar_starts_collapsed() {
        rule.mainClock.autoAdvance = false
        content(Modifier.growFromBaseline(index = 3), off = false)
        val px = rule.onNodeWithTag("stage").captureToImage().toPixelMap()
        assertEquals(Color.White, px[30, 11])
    }

    @Test fun ring_off_draws_nothing_and_on_draws_outside_bounds() {
        content(Modifier.selectedRing(on = false, color = Color.Blue), off = true)
        assertEquals(Color.White, rule.onNodeWithTag("stage").captureToImage().toPixelMap()[7, 30])
    }

    @Test fun ring_on_draws_outside_bounds() {
        content(Modifier.selectedRing(on = true, color = Color.Blue), off = true)
        assertEquals(Color.Blue, rule.onNodeWithTag("stage").captureToImage().toPixelMap()[7, 30])
    }
}
