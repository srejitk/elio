package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import io.github.srejitk.elio.engine.Stage
import io.github.srejitk.elio.ui.screens.detail.RegularityContent
import io.github.srejitk.elio.ui.screens.detail.RegularityScreen
import io.github.srejitk.elio.ui.screens.detail.StagesScreen
import io.github.srejitk.elio.ui.state.RegularityState
import io.github.srejitk.elio.ui.state.StageSpanUi
import io.github.srejitk.elio.ui.state.StageUi
import io.github.srejitk.elio.ui.state.StagesState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StagesShotTest {
    private val stages: StagesState = run {
        val seg = listOf('L' to 10, 'D' to 28, 'L' to 32, 'D' to 22, 'L' to 18, 'R' to 10, 'L' to 16, 'D' to 14, 'L' to 20, 'R' to 14, 'L' to 22,
            'D' to 10, 'L' to 14, 'R' to 22, 'L' to 42, 'R' to 20, 'L' to 24, 'R' to 25, 'L' to 14, 'R' to 20, 'L' to 52)
        var t = 0
        val spans = seg.map { (k, d) ->
            val s = StageSpanUi(t / 449f, (t + d) / 449f, when (k) { 'L' -> Stage.LIGHT; 'D' -> Stage.DEEP; else -> Stage.REM }); t += d; s
        } + listOf(108, 262, 420).map { StageSpanUi(it / 449f, (it + 3) / 449f, Stage.AWAKE) }
        StagesState(
            title = "Deep sleep came early, as it should.",
            stages = listOf(StageUi(Stage.LIGHT, 252), StageUi(Stage.DEEP, 80), StageUi(Stage.REM, 117), StageUi(Stage.AWAKE, 10)),
            spans = spans, line = "Most of it before 05:00, with REM building toward morning.", startLabel = "02:40", endLabel = "10:09",
        )
    }

    private val reg: RegularityState = run {
        val n = listOf("Sun 25" to (1.83f to 9.17f), "Mon 26" to (2.5f to 10f), "Tue 27" to (3.83f to 11.08f), "Wed 28" to null,
            "Thu 29" to (0.67f to 8.33f), "Fri 30" to (2.17f to 9.67f), "Sat 31" to (4.33f to 11.5f), "Sun 1" to (3.33f to 10.23f),
            "Mon 2" to (3.08f to 10.32f), "Tue 3" to (5.17f to 8.58f), "Wed 4" to (4.83f to 8.7f), "Thu 5" to (3.67f to 10.37f),
            "Fri 6" to (3.58f to 10.23f), "Sat 7" to (2.67f to 10.15f))
        RegularityState(
            directive = "Bedtime moves by 1h 50. Pick one and keep it.",
            bedHours = n.map { (d, v) -> "$d Nov" to v?.first?.plus(24f) },
            wakeHours = n.map { (d, v) -> "$d Nov" to v?.second },
            varianceLine = "", summary = "Waking at the same time each day steadies it fastest.",
            usualBed = 26.33f to 28f, usualWake = 9f to 11.5f, usualBedHour = 27.15f, targetBed = 26.42f, targetIdealBed = 22.43f,
        )
    }

    @Test fun stagesDefault() = shoot("stages", "default", height = 871) { StagesScreen(stages) {} }

    @Test fun regularityDefault() = shoot("regularity", "default", height = 844) { RegularityScreen(reg) {} }

    @Test fun regularitySelected() = shoot("regularity", "selected", height = 844) { RegularityContent(reg, 9) {} }
}
