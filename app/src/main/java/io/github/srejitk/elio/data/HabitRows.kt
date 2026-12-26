package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitDay
import java.time.LocalDate

/**
 * The habit log as one row of the `sync_state` table: one answered day a line, as date@HABIT,HABIT ("none of these" has
 * nothing after the @). A table of its own would need a database migration, and builds without it could no longer open the
 * database.
 */
internal object HabitRows {
    const val KEY = "habits"

    /** [days] with [habits] as the answer for [date], oldest first; null takes the answer away. */
    fun with(days: List<HabitDay>, date: LocalDate, habits: Set<Habit>?): List<HabitDay> =
        (days.filter { it.date != date } + listOfNotNull(habits?.let { HabitDay(date, it) })).sortedBy { it.date }

    fun text(days: List<HabitDay>): String = days.joinToString("\n") { d -> "${d.date}@${d.habits.sorted().joinToString(",") { it.name }}" }

    fun parse(text: String?): List<HabitDay> = text.orEmpty().lines().mapNotNull { line ->
        val (date, names) = line.split('@').takeIf { it.size == 2 } ?: return@mapNotNull null
        day(date, names.split(',').filter { it.isNotEmpty() })
    }

    /** Null for a bad date, or a name this version does not know: dropping only the name would turn the day into a "none". */
    fun day(date: String, names: List<String>): HabitDay? =
        runCatching { HabitDay(LocalDate.parse(date), names.map(Habit::valueOf).toSet()) }.getOrNull()
}
