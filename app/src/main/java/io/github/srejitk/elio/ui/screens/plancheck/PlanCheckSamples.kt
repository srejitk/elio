package io.github.srejitk.elio.ui.screens.plancheck

import io.github.srejitk.elio.engine.PlanDay
import io.github.srejitk.elio.engine.PlanPart
import io.github.srejitk.elio.ui.state.PLAN_CHECK_DAYS
import io.github.srejitk.elio.ui.state.PlanCheckBuilder
import io.github.srejitk.elio.ui.state.PlanCheckInput
import java.time.LocalDate

/** Made-up six weeks as raw numbers: every word on screen comes from [PlanCheckBuilder]. */
object PlanCheckSamples {
    private val first = LocalDate.of(2026, 11, 2)
    private val swing = listOf(0, 3, -2, 1, -3, 2, -1, 4, -4, 1, -1)
    private val latest = mapOf(
        PlanPart.BED to "Last night: in bed 23:40, plan 22:45.", PlanPart.COFFEE to "Yesterday: last cup 17:10, last call 14:20.",
        PlanPart.BUDGET to "Yesterday: 820 of 900 pts.",
    )
    private val next = mapOf(
        PlanPart.BED to "Bed by 22:45 tonight.", PlanPart.COFFEE to "Last call is 14:20 today.", PlanPart.BUDGET to "640 pts left in today’s budget.",
    )

    /** What a kept part adds to that night's sleep and the morning's HRV and resting heart rate. */
    private class Adds(val sleep: Int, val hrv: Int, val rhr: Int)

    private fun input(days: Int = PLAN_CHECK_DAYS.toInt(), bed: Adds = Adds(0, 0, 0), coffee: Adds = Adds(0, 0, 0), budget: Adds = Adds(0, 0, 0), workedOut: Int = 30) =
        PlanCheckInput(
            (0 until PLAN_CHECK_DAYS.toInt()).map { i ->
                val date = first.plusDays(i.toLong())
                if (i < PLAN_CHECK_DAYS - days) return@map PlanDay(date, emptyMap(), null, null, null)
                val inBed = i % 5 !in setOf(1, 3)
                val early = i % 7 !in setOf(2, 6)
                val inside = i % 4 != 0
                val adds = listOfNotNull(bed.takeIf { inBed }, coffee.takeIf { early }, budget.takeIf { inside })
                val kept = buildMap {
                    if (i % 13 != 5) put(PlanPart.BED, inBed)
                    if (i % 6 != 4) put(PlanPart.COFFEE, early)
                    put(PlanPart.BUDGET, inside)
                }
                PlanDay(date, kept, 392 + swing[i % 11] * 9 + adds.sumOf { it.sleep }, 52.0 + swing[(i + 2) % 11] + adds.sumOf { it.hrv }, 57.0 + swing[(i + 4) % 11] * 0.5 + adds.sumOf { it.rhr })
            },
            latest, next, workedOut,
        )

    val helps = PlanCheckBuilder.build(input(bed = Adds(48, 5, -2)))
    val mixed = PlanCheckBuilder.build(input(bed = Adds(40, 5, 0), budget = Adds(0, -6, 2)))
    val worse = PlanCheckBuilder.build(input(budget = Adds(0, -6, 2), workedOut = 0))
    val unclear = PlanCheckBuilder.build(input())
    val early = PlanCheckBuilder.build(input(days = 6, workedOut = 0))
    val nothing = PlanCheckBuilder.build(PlanCheckInput(input(days = 0).days, emptyMap(), next, 0))
}
