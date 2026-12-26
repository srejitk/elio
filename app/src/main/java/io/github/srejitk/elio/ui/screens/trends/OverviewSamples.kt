package io.github.srejitk.elio.ui.screens.trends

import io.github.srejitk.elio.ui.state.OverviewBuilder
import io.github.srejitk.elio.ui.state.OverviewDay
import io.github.srejitk.elio.ui.state.OverviewInput

/** The approved mockup's weeks (Tue 8 to Mon 14 Dec), as raw numbers: every word on screen comes from [OverviewBuilder]. */
object OverviewSamples {
    private val names = listOf("Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday", "Monday")
    private val before = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val shortNights = listOf(414, 205, 232, 402, 399, 434, 449)
    private val goodNights = listOf(440, 446, 438, 451, 444, 436, 447)
    private val early = listOf(550, 510, 735, 690, 540, 615, 530)
    private val storyPts = listOf(820, 640, 910, 700, 1020, 560, 285)

    fun input(
        sleep: List<Int?> = shortNights, hrv: List<Int?> = listOf(58, 51, 49, 56, 57, 58, 56), pts: List<Int?> = storyPts,
        coffee: List<Int?> = early, late: Set<Int> = emptySet(), nights: Int = 60, todayBudget: Int = 900,
    ) = OverviewInput(
        range = "Tue 8 – Mon 14 Dec",
        days = names.mapIndexed { i, n -> OverviewDay("$n ${8 + i} December", n.take(2), before[i], coffee[i], i in late, sleep[i], hrv[i], pts[i], i == 6) },
        needMin = 442, hrvLow = 55, hrvHigh = 64, usualBudget = 900, todayBudget = todayBudget, budgetEstimated = false,
        lastCallMin = 860, nightsLearned = nights, targetBed = "23:30", tonightBed = "23:30", targetAsleepMin = 425, windDownAt = "22:45",
    )

    val shortSleep = input()
    val lateCoffee = input(coffee = listOf(550, 1060, 1090, 690, 540, 615, 530), late = setOf(1, 2))
    val overBudget = input(goodNights, listOf(59, 58, 60, 57, 58, 50, 49), listOf(620, 700, 680, 760, 1180, 1240, 210), todayBudget = 810)
    val lowForNoReason = input(goodNights, listOf(59, 58, 60, 57, 58, 50, 49), listOf(620, 700, 680, 760, 540, 640, 210), todayBudget = 810)
    val steady = input(goodNights, listOf(59, 58, 60, 57, 61, 58, 60), listOf(620, 700, 680, 860, 540, 840, 285))
    val firstWeek = input(
        listOf(null, null, null, 402, 399, 434, 449), listOf(null, null, null, 56, 57, 58, 56), listOf(null, null, null, 700, 820, 560, 285),
        listOf(null, null, null, null, 540, null, 530), nights = 4,
    ).copy(needMin = 470, hrvLow = null, hrvHigh = null, budgetEstimated = true)
    val twoNights = input(listOf(null, null, null, null, null, 434, 449), listOf(null, null, null, null, null, 58, 56))
    val nothing = input(List(7) { null }, List(7) { null }, List(7) { null }, List(7) { null })
}
