package io.github.srejitk.elio.shots

import androidx.compose.runtime.Composable
import io.github.srejitk.elio.ui.screens.trends.TrendsContent
import io.github.srejitk.elio.ui.screens.trends.TrendsSamples
import io.github.srejitk.elio.ui.state.TrendsUi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TrendsShotTest {
    @Composable private fun Screen(s: TrendsUi, sleep: Int? = null, bed: Int? = null, pts: Int? = null) =
        TrendsContent(s, sleep, {}, bed, {}, pts, {}, {}, {}, {}, {})

    @Test fun story() = shoot("trends", "story", height = 1750) { Screen(TrendsSamples.story, sleep = 1, bed = 1, pts = 2) }

    @Test fun twoNights() = shoot("trends", "two-nights", height = 1750) { Screen(TrendsSamples.twoNights, sleep = 6) }

    @Test fun noBedtimes() = shoot("trends", "no-bedtimes", height = 1450) { Screen(TrendsSamples.story.copy(bedtimes = emptyList(), focusTitle = null, bedLine = "")) }

    @Test fun font130() = shoot("trends", "font130", fontScale = 1.3f, height = 2100) { Screen(TrendsSamples.story, sleep = 3) }
}
