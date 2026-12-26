package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitChange
import io.github.srejitk.elio.engine.HabitDay
import io.github.srejitk.elio.engine.HabitNight
import java.time.LocalDate

/** What the user's nights say about their habits, over all of them. [EMPTY] is before the first answer. */
enum class HabitsKind { WORSE, BETTER, MIXED, UNCLEAR, EARLY, EMPTY }

/** [nights] are the answered days the app can compare, oldest first; [answers] every answered day. */
data class HabitsInput(val today: LocalDate, val answers: List<HabitDay>, val nights: List<HabitNight>)

/** One day's answer. [habits] is null when it was never answered and empty for "none of these". */
data class HabitAnswerUi(
    val date: LocalDate,
    /** "Yesterday", "Today" or "Tuesday 20 October". */
    val name: String,
    /** "Tu". */
    val label: String,
    val habits: Set<Habit>?,
    /** "None of these" is only offered once the day is over. */
    val canBeNone: Boolean,
    /** "Yesterday: alcohol, late meal". */
    val line: String,
)

/** One line of the comparison, "HRV 46 ms / 55 ms"; [change] marks the clear ones. */
data class HabitRowUi(val label: String, val with: String, val without: String, val change: HabitChange)

/** [rows] is empty until there is enough to compare. [aside] is a caution about this habit's nights, when there is one. */
data class HabitReadUi(val habit: Habit, val name: String, val count: String, val verdict: String, val rows: List<HabitRowUi>, val aside: String?)

data class HabitsUi(
    val kind: HabitsKind, val title: String, val line: String,
    /** What to try about it; null when the nights ask for nothing. */
    val next: String?,
    /** The last seven days up to today, oldest first. */
    val days: List<HabitAnswerUi>,
    /** The habits logged at least once in the window. */
    val reads: List<HabitReadUi>, val notes: List<String>,
) {
    val yesterday: HabitAnswerUi get() = days[days.size - 2]
}
