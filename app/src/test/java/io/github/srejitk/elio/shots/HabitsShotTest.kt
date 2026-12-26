package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.habits.HabitSamples
import io.github.srejitk.elio.ui.screens.habits.HabitsScreen
import io.github.srejitk.elio.ui.screens.today.TodayDesignSamples
import io.github.srejitk.elio.ui.screens.today.TodayScreen
import io.github.srejitk.elio.ui.screens.trends.OverviewContent
import io.github.srejitk.elio.ui.screens.trends.OverviewSamples
import io.github.srejitk.elio.ui.state.HabitAnswerUi
import io.github.srejitk.elio.ui.state.HabitsUi
import io.github.srejitk.elio.ui.state.OverviewBuilder
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HabitsShotTest {
    private fun screen(name: String, s: HabitsUi, height: Int, fontScale: Float = 1f) =
        shoot("habits", name, fontScale, height) { HabitsScreen(s, { _, _ -> }, {}) }

    private fun now(name: String, day: HabitAnswerUi) = shoot("habits", name, height = 1250) {
        TodayScreen(TodayDesignSamples.s1625, {}, {}, {}, {}, {}, {}, {}, onLogCoffee = {}, onAddWater = {}, habits = day)
    }

    @Test fun worse() = screen("worse", HabitSamples.worse, 1250)

    @Test fun weekend() = screen("weekend", HabitSamples.weekend, 1250)

    @Test fun unclear() = screen("unclear", HabitSamples.unclear, 1250)

    @Test fun early() = screen("early", HabitSamples.early, 950)

    @Test fun noneYet() = screen("none-yet", HabitSamples.noneYet, 700)

    @Test fun empty() = screen("empty", HabitSamples.empty, 700)

    @Test fun font200() = screen("font200", HabitSamples.worse, 2500, 2f)

    @Test fun nowAsks() = now("now-asks", HabitSamples.empty.yesterday)

    @Test fun nowAnswered() = now("now-answered", HabitSamples.worse.yesterday)

    @Test fun trends() = shoot("habits", "trends", height = 1000) {
        OverviewContent(OverviewBuilder.build(OverviewSamples.shortSleep), null, {}, null, {}, {}, {}, {}, {}, habits = HabitSamples.worse)
    }
}
