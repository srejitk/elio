package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.plancheck.PlanCheckSamples
import io.github.srejitk.elio.ui.screens.plancheck.PlanCheckScreen
import io.github.srejitk.elio.ui.screens.trends.OverviewContent
import io.github.srejitk.elio.ui.screens.trends.OverviewSamples
import io.github.srejitk.elio.ui.state.OverviewBuilder
import io.github.srejitk.elio.ui.state.PlanCheckUi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PlanCheckShotTest {
    private fun screen(state: String, ui: PlanCheckUi, fontScale: Float = 1f, height: Int = 1240) =
        shoot("plancheck", state, fontScale, height) { PlanCheckScreen(ui, {}) }

    @Test fun helps() = screen("helps", PlanCheckSamples.helps)

    @Test fun mixed() = screen("mixed", PlanCheckSamples.mixed)

    @Test fun worse() = screen("worse", PlanCheckSamples.worse)

    @Test fun unclear() = screen("unclear", PlanCheckSamples.unclear)

    @Test fun early() = screen("early", PlanCheckSamples.early, height = 1000)

    @Test fun nothing() = screen("nothing", PlanCheckSamples.nothing, height = 844)

    @Test fun font200() = screen("font200", PlanCheckSamples.helps, 2f, 2200)

    @Test fun onTrends() = shoot("plancheck", "on-trends", height = 960) {
        OverviewContent(OverviewBuilder.build(OverviewSamples.shortSleep), null, {}, null, {}, {}, {}, {}, {}, PlanCheckSamples.helps)
    }
}
