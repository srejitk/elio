package io.github.srejitk.elio.ui.screens.habits

import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitDay
import io.github.srejitk.elio.engine.HabitNight
import io.github.srejitk.elio.ui.state.HABIT_DAYS
import io.github.srejitk.elio.ui.state.HabitsBuilder
import io.github.srejitk.elio.ui.state.HabitsInput
import java.time.LocalDate

/** Made-up weeks as raw numbers: every word on screen comes from [HabitsBuilder]. */
object HabitSamples {
    private val today = LocalDate.of(2026, 12, 14) // a Monday
    private val swing = listOf(0, 3, -2, 1, -3, 2, -1, 4, -4, 1, -1)

    /** [days] answered days before today; [drink] is what alcohol adds to that night's sleep, HRV and resting heart rate. */
    private fun input(days: Int, drink: Triple<Int, Int, Int> = Triple(0, 0, 0), weekend: Boolean = false, habits: Boolean = true): HabitsInput {
        val nights = (days downTo 1).filter { it % 9 != 4 }.map { back ->
            val date = today.minusDays(back.toLong())
            val had = if (!habits) emptySet() else buildSet {
                if (if (weekend) date.dayOfWeek.value in 5..6 else back % 5 == 1) add(Habit.ALCOHOL)
                if (back % 7 == 3) add(Habit.LATE_MEAL)
            }
            val add = if (Habit.ALCOHOL in had) drink else Triple(0, 0, 0)
            HabitNight(date, had, 432 + swing[back % 11] * 9 + add.first, 54.0 + swing[(back + 2) % 11] + add.second, 56.0 + swing[(back + 4) % 11] * 0.5 + add.third)
        }
        return HabitsInput(today, nights.map { HabitDay(it.date, it.habits) }, nights)
    }

    val worse = HabitsBuilder.build(input(HABIT_DAYS.toInt(), Triple(-38, -9, 4)))
    val weekend = HabitsBuilder.build(input(HABIT_DAYS.toInt(), Triple(-38, -9, 4), weekend = true))
    val unclear = HabitsBuilder.build(input(HABIT_DAYS.toInt()))
    val early = HabitsBuilder.build(input(12))
    val noneYet = HabitsBuilder.build(input(3, habits = false))
    val empty = HabitsBuilder.build(input(0))
}
