package io.github.srejitk.elio.ui.screens.detail

import io.github.srejitk.elio.engine.Stage
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.MetricUi
import io.github.srejitk.elio.ui.state.MoverDirection
import io.github.srejitk.elio.ui.state.MoverUi
import io.github.srejitk.elio.ui.state.RegularityState
import io.github.srejitk.elio.ui.state.SeriesDetailState
import io.github.srejitk.elio.ui.state.StageSpanUi
import io.github.srejitk.elio.ui.state.StageUi
import io.github.srejitk.elio.ui.state.StagesState
import java.time.LocalDate

/** Mon 14 Dec 2026 story, used by previews and tests. */
object DetailSamples {
    val stages = StagesState(
        title = "Deep came early. Nothing to change.",
        stages = listOf(StageUi(Stage.LIGHT, 265), StageUi(Stage.DEEP, 80), StageUi(Stage.REM, 95)),
        spans = listOf(
            StageSpanUi(0.02f, 0.06f, Stage.LIGHT), StageSpanUi(0.08f, 0.17f, Stage.DEEP),
            StageSpanUi(0.19f, 0.23f, Stage.LIGHT), StageSpanUi(0.23f, 0.29f, Stage.DEEP),
            StageSpanUi(0.30f, 0.38f, Stage.LIGHT), StageSpanUi(0.34f, 0.36f, Stage.REM),
            StageSpanUi(0.45f, 0.52f, Stage.REM), StageSpanUi(0.55f, 0.75f, Stage.LIGHT),
            StageSpanUi(0.62f, 0.70f, Stage.REM), StageSpanUi(0.80f, 1.0f, Stage.LIGHT),
        ),
        line = "Most deep sleep landed before 01:30, as it usually does. The night was 25 min short, so the time came out of light sleep.",
        startLabel = "23:20", endLabel = "06:55",
    )

    private val dow = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /** Sample story: the week of nights Tue 1 - Mon 14 Dec 2026 (the board's two weeks, labelled by the morning each ended). */
    val today: LocalDate = LocalDate.of(2026, 12, 14)
    private fun dayLabel(d: LocalDate) = "${dow[d.dayOfWeek.value - 1]} ${d.dayOfMonth} Dec"
    private val nightLabels = (0..13).map { dayLabel(LocalDate.of(2026, 12, 1).plusDays(it.toLong())) }

    // clock hours as the engine stores them: past midnight wraps (24.2 is 00:12)
    private val bedClock = listOf(23.55f, 23.75f, 23.45f, 23.9f, 24.2f, 23.8f, 23.25f, 23.4f, 24.9f, 24.6f, 23.6f, 23.8f, 23.3f, 23.67f).map { it % 24f }
    private val wakeClock = listOf(6.85f, 6.9f, 6.8f, 6.95f, 7.6f, 7.5f, 6.92f, 6.83f, 4.67f, 4.83f, 6.75f, 7.5f, 7.75f, 7.33f)

    val regularity = RegularityState(
        directive = "Bed and wake move around.",
        bedHours = nightLabels.mapIndexed { i, l -> l to bedClock[i] },
        wakeHours = nightLabels.mapIndexed { i, l -> l to wakeClock[i] },
        varianceLine = "Night to night your bedtime swings by about \u00B125 min and your wake time by about \u00B145 min. " +
            "On 12 of 14 nights you went to bed within 30 min of your usual 23:43.",
        summary = "Aim for 23:30 \u00B1 30 min tonight, and keep it the same each night.",
        usualBed = 23.4f to 0.2f, usualWake = 6.75f to 7.5f, usualBedHour = 23.71f, targetBed = 23.5f,
        hero = DetailHeroUi("Bedtime swing", "\u00B125 min", null, "Bed and wake move around.", "Pick one bedtime: 23:30."),
    )

    /** Null nights (no data) must leave a gap. */
    val regularityWithGaps = regularity.copy(
        bedHours = regularity.bedHours.mapIndexed { i, p -> if (i == 3) p.first to null else p },
        wakeHours = regularity.wakeHours.mapIndexed { i, p -> if (i == 3) p.first to null else p },
    )

    // Sample story: 30 nights ending Mon 14 Dec 2026; the last seven are 58 51 49 56 57 58 56 and the lowest, 49, is Thu 10 Dec
    private val hrvNights = listOf(60f, 58f, 62f, 57f, 59f, 63f, 61f, 56f, 58f, 60f, 64f, 59f, 57f, 61f, 60f, 58f, 62f, 59f, 55f, 60f, 61f, 58f, 60f, 58f, 51f, 49f, 56f, 57f, 58f, 56f)
    private val hrvDates = hrvNights.indices.map { today.minusDays((hrvNights.size - 1 - it).toLong()) }
    private val hrvTrend = hrvNights.indices.map { i -> hrvNights.subList(maxOf(0, i - 6), i + 1).average().toFloat() }

    val hrv = SeriesDetailState(
        title = "Heart rate variability", headline = "Steady and in your range.",
        value = MetricUi("HRV", "56", "ms", "in your range"),
        series = hrvNights,
        bandLow = 55f, bandHigh = 64f,
        explainer = "",
        dates = hrvDates, trend = hrvTrend,
        rangeLine = "Your usual: 55\u201364 ms, from the 23 nights before this week. One night outside it is normal.",
        stats = listOf("7-night average" to "55 ms", "30-night average" to "58 ms", "Lowest, Thu 10 Dec" to "49 ms"),
        movers = listOf(
            MoverUi("Sleep", "Your lowest lately, 49 ms on Thu 10 Dec, came after a 3h 52 night.", MoverDirection.DOWN),
            MoverUi("Hard sessions", "Your lowest lately, 49 ms on Thu 10 Dec, followed table tennis (264 pts) the day before.", MoverDirection.DOWN),
            MoverUi("Alcohol", "Even one or two drinks lower it that night. Worth noting if a dip has no other cause.", MoverDirection.DOWN),
            MoverUi("Illness", "Low for 3 nights or more with a higher resting heart can be the start of a cold.", MoverDirection.DOWN),
        ),
        today = today,
        hero = DetailHeroUi("Last night", "56", "ms", "Steady and in your range.", "Fine to train hard today."),
    )

    /** A strap that sends no HRV: no series at all. */
    val hrvNoDevice = SeriesDetailState(
        title = "Heart rate variability", headline = "Your device doesn\u2019t record HRV.",
        value = MetricUi("HRV", "\u2014", "ms", ""), series = emptyList(), bandLow = null, bandHigh = null, explainer = "",
        hero = DetailHeroUi("HRV", "", null, "Your device doesn\u2019t record HRV.", "Elio plans from your sleep and resting heart rate."),
    )

    private val vo2Movers = listOf(
        MoverUi("Outdoor runs", "Run outside with the strap and your phone's GPS for at least 10 minutes. Zepp adds an estimate after each one.", MoverDirection.UP),
        MoverUi("Steady effort", "Hold an even pace for part of the run. Stop-start sessions and treadmill runs often give no estimate.", MoverDirection.UP),
        MoverUi("Easy zone 2 runs", "These are what raise it, over weeks. It changes slowly, so look at months, not days.", MoverDirection.UP),
    )

    val vo2 = SeriesDetailState(
        title = "VO2 max", headline = "One reading so far.",
        value = MetricUi("VO2 max", "47", "ml/kg/min", "one reading so far"),
        series = listOf(47f), bandLow = null, bandHigh = null,
        explainer = "",
        dates = listOf(LocalDate.of(2026, 12, 12)), today = today,
        stats = listOf("Latest estimate" to "47 ml/kg/min", "Readings" to "1"),
        moversTitle = "How to get more readings", movers = vo2Movers,
        hero = DetailHeroUi("Latest estimate", "47", "ml/kg/min", "One reading so far.", "Run outdoors to add more."),
    )

    /** No estimate yet (early, or a strap that cannot give one). */
    val vo2Empty = SeriesDetailState(
        title = "VO2 max", headline = "No estimate yet.",
        value = MetricUi("VO2 max", "\u2014", "ml/kg/min", ""), series = emptyList(), bandLow = null, bandHigh = null, explainer = "",
        today = today, moversTitle = "How to get a reading", movers = vo2Movers,
        hero = DetailHeroUi("Estimate", "\u2014", null, "No estimate yet.", "Run outdoors with the strap."),
    )
}
