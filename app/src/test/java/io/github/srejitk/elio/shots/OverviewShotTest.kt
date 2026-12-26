package io.github.srejitk.elio.shots

import androidx.compose.runtime.Composable
import io.github.srejitk.elio.data.FocusTopic
import io.github.srejitk.elio.ui.screens.trends.OverviewContent
import io.github.srejitk.elio.ui.screens.trends.OverviewSamples
import io.github.srejitk.elio.ui.screens.trends.TrendsSamples
import io.github.srejitk.elio.ui.screens.trends.TrendsScreen
import io.github.srejitk.elio.ui.state.OverviewBuilder
import io.github.srejitk.elio.ui.state.OverviewInput
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class OverviewShotTest {
    @Composable private fun Screen(i: OverviewInput, day: Int? = null, focus: FocusTopic? = null) =
        OverviewContent(OverviewBuilder.build(i), day, {}, focus, {}, {}, {}, {}, {})

    @Test fun shortSleep() = shoot("overview", "short-sleep", height = 860) { Screen(OverviewSamples.shortSleep) }

    @Test fun dayTapped() = shoot("overview", "day-tapped", height = 860) { Screen(OverviewSamples.shortSleep, 2, FocusTopic.SLEEP) }

    // the last column: its outline passes behind the rows' verdicts
    @Test fun todayTapped() = shoot("overview", "today-tapped", height = 860) { Screen(OverviewSamples.overBudget, 6) }

    @Test fun lateCoffee() = shoot("overview", "late-coffee", height = 860) { Screen(OverviewSamples.lateCoffee) }

    @Test fun overBudget() = shoot("overview", "over-budget", height = 860) { Screen(OverviewSamples.overBudget) }

    @Test fun lowForNoReason() = shoot("overview", "low-recovery", height = 860) { Screen(OverviewSamples.lowForNoReason) }

    @Test fun steady() = shoot("overview", "steady", height = 860) { Screen(OverviewSamples.steady) }

    @Test fun firstWeek() = shoot("overview", "first-week", height = 860) { Screen(OverviewSamples.firstWeek) }

    @Test fun nothing() = shoot("overview", "nothing", height = 860) { Screen(OverviewSamples.nothing) }

    @Test fun font130() = shoot("overview", "font130", fontScale = 1.3f, height = 1150) { Screen(OverviewSamples.shortSleep, 2) }

    @Test fun font200() = shoot("overview", "font200", fontScale = 2f, height = 1700) { Screen(OverviewSamples.lateCoffee) }

    @Test fun allCharts() = shoot("overview", "all-charts", height = 860) { TrendsScreen(TrendsSamples.story, {}, {}, {}, {}, {}) }
}
