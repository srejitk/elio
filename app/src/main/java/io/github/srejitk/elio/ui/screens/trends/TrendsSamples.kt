package io.github.srejitk.elio.ui.screens.trends

import io.github.srejitk.elio.ui.state.BedDotUi
import io.github.srejitk.elio.ui.state.NightBarUi
import io.github.srejitk.elio.ui.state.PointsDayUi
import io.github.srejitk.elio.ui.state.TrendsUi
import java.time.LocalDate

/** Sample data for previews and shots: one made-up week, Tue 8 to Mon 14 Dec. */
object TrendsSamples {
    private const val NEED = 442
    private val labels = listOf("Tu", "We", "Th", "Fr", "Sa", "Su", "Mo")
    private val mins = listOf(414, 205, 232, 402, 399, 434, 449)
    private val bed = listOf(84, 174, 156, 96, 108, 78, 100)
    private val pts = listOf(820, 640, 910, 700, 1020, 560, 285)

    val story = TrendsUi(
        range = "Last 7 days · 8–14 Dec",
        reviewEyebrow = "Your week is ready · Mon 7 – Sun 13 Dec",
        reviewTitle = "Sleep ran 1h 20 under your need. One focus for this week.",
        nights = labels.mapIndexed { i, l -> NightBarUi(l, mins[i], mins[i] >= NEED, i == 6) },
        needMin = NEED, sleepRight = "avg 6h02 · need 7h 22",
        sleepLine = "Two nights ran far short: Wednesday and Thursday. The other five sat near your need.",
        bedtimes = labels.mapIndexed { i, l -> BedDotUi(l, bed[i], kotlin.math.abs(bed[i] - 90) <= 15) },
        focusTitle = "Lights out by 23:30 on 5 of 7 nights",
        bedLine = "Within 15 minutes of 23:30 on 4 nights. Wednesday and Thursday ran past midnight.",
        days = labels.mapIndexed { i, l -> PointsDayUi(l, LocalDate.of(2026, 12, 8 + i), pts[i], pts[i] > 900 && i < 6, i == 6) },
        budget = 900, pointsLine = "Over budget on 2 days, Thursday most. Today is still open.",
        bigDay = LocalDate.of(2026, 12, 10), bigDayLabel = "Thursday, the big day",
        hrv = listOf(58, 51, 49, 56, 57, 58, 56), hrvLow = 55, hrvHigh = 64,
        activeMin = 186, activeGoal = 150,
    )

    /** Only the last two nights are known. */
    val twoNights = story.copy(
        reviewEyebrow = null, reviewTitle = null,
        nights = story.nights.mapIndexed { i, n -> if (i < 5) n.copy(min = null, met = false) else n },
        sleepRight = "avg 7h21 · need 7h 22",
        sleepLine = "Only two nights recorded so far. Wear your strap to bed for the rest.",
        bedtimes = story.bedtimes.mapIndexed { i, b -> if (i < 5) b.copy(minAfter22 = null, onTarget = false) else b },
        focusTitle = null, bedLine = "Two bedtimes so far, both near 23:30.",
        hrv = listOf(null, null, null, null, null, 58, 56),
    )
}
