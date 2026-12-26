package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.today.TodaySamples
import io.github.srejitk.elio.ui.screens.today.TodayScreen
import io.github.srejitk.elio.ui.state.TodayState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Readiness 4.1: Today while the baseline is learned, at no nights, night 3 and night 10. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LearningShotTest {
    private fun go(state: String, s: TodayState) = shoot("learning", state, height = 1100) {
        TodayScreen(s, {}, {}, {}, {}, {}, {}, {}, null, {})
    }

    @Test fun nights0() = go("0", TodaySamples.learning0)

    @Test fun nights3() = go("3", TodaySamples.learning3)

    @Test fun nights10() = go("10", TodaySamples.learning10)
}
