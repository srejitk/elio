package io.github.srejitk.elio.ui.screens.body

import io.github.srejitk.elio.engine.Stage
import io.github.srejitk.elio.ui.state.ActivityDayUi
import io.github.srejitk.elio.ui.state.BodyMetricsUi
import io.github.srejitk.elio.ui.state.BodyState
import io.github.srejitk.elio.ui.state.MetricUi
import io.github.srejitk.elio.ui.state.StageUi
import java.time.LocalDate

/** Wed 21 Oct story. */
object BodySamples {
    private fun bar(label: String, day: Int, pts: Int?, workouts: Int = 0, today: Boolean = false) =
        ActivityDayUi(label, LocalDate.of(2026, 10, day), pts, today, workouts)

    private val nan = Float.NaN

    /** Design night line: 30 nights from 9 Oct, NaN = no reading; last reading 2 days ago. */
    private val night = listOf(58f, 60f, 57f, nan, 55f, 59f, 62f, 61f, 58f, 56f, 54f, 57f, 60f, 63f, 66f, 62f, nan, 58f, 55f, 52f,
        56f, 59f, 52f, 49f, nan, 48f, 52f, 64f, nan, nan)

    /** The r5 design's default state. */
    val state = BodyState(
        headline = "Your body wants a lighter day.",
        syncedLine = "synced 06:58",
        hrv = MetricUi("HRV", "64", "ms", "normal"),
        hrvSeries = night,
        hrvDates = (0 until 30).map { LocalDate.of(2026, 10, 9).plusDays(it.toLong()) },
        hrvWeekAvg = 53,
        sleepTotal = "7h 29",
        hrvRange = "your range 55\u201364",
        tiles = listOf(MetricUi("Resting heart", "61", "bpm", "normal")),
        stages = listOf(StageUi(Stage.LIGHT, 252), StageUi(Stage.DEEP, 80), StageUi(Stage.REM, 117)),
        stagesLine = "last night \u00b7 7h 29",
        bedVariance = "",
        activityBars = emptyList(),
        activityLine = "",
        hrvVerdict = "Your last reading, 64 ms, is back in your range. This week's average, 53 ms, still sits below it, so today's budget is 30 lower.",
        metrics = BodyMetricsUi("90.5 kg", "BMI 25.1", null, null, false, false),
    )
}
