package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitChange
import io.github.srejitk.elio.engine.HabitDay
import io.github.srejitk.elio.engine.HabitEffect
import io.github.srejitk.elio.engine.HabitGap
import io.github.srejitk.elio.engine.HabitNight
import io.github.srejitk.elio.engine.HabitOutcome
import io.github.srejitk.elio.engine.HabitRead
import io.github.srejitk.elio.ui.theme.Format
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val EN = Locale.ENGLISH

/** Days before today that are compared: the nights the app keeps at hand, and long enough for a weekly habit to reach five. */
const val HABIT_DAYS = 56L

val Habit.label: String
    get() = when (this) {
        Habit.ALCOHOL -> "Alcohol"
        Habit.LATE_MEAL -> "Late meal"
        Habit.STRESS -> "Stressful day"
        Habit.SCREENS -> "Screens in bed"
    }

/** Each answered day of the last [HABIT_DAYS] with the night that followed it. Today's night is still to come, so today is left out. */
fun habitsInput(m: DayModel, answers: List<HabitDay>): HabitsInput {
    val today = m.snapshot.date
    val sleep = m.sleepDays.filter { it.main != null }.associateBy { it.date }
    val signals = m.snapshot.nights.associateBy { it.date }
    val nights = answers.filter { it.date.isBefore(today) && !it.date.isBefore(today.minusDays(HABIT_DAYS)) }.map { d ->
        // a night is dated by the morning it ends on
        val morning = d.date.plusDays(1)
        HabitNight(d.date, d.habits, sleep[morning]?.tstMin?.takeIf { it > 0 }, signals[morning]?.hrvMs, signals[morning]?.rhrBpm)
    }
    return HabitsInput(today, answers, nights)
}

/** Says what the user's own nights show about the habits they logged, and says so when they do not show it yet. */
object HabitsBuilder {
    private const val NEED = HabitEffect.MIN_NIGHTS

    fun build(i: HabitsInput): HabitsUi {
        val reads = Habit.entries.map { HabitEffect.read(i.nights, it) }.filter { r -> i.nights.any { r.habit in it.habits } }
        val worse = reads.filter { it.has(HabitChange.WORSE) }
        val better = reads.filter { it.has(HabitChange.BETTER) }
        // the habit the summary speaks about: the first with something to say, or the one nearest to it
        val lead = worse.firstOrNull() ?: better.firstOrNull() ?: reads.firstOrNull { it.enough }
            ?: reads.maxByOrNull { minOf(it.withNights, NEED) + minOf(it.withoutNights, NEED) }
        val kind = when {
            i.answers.isEmpty() -> HabitsKind.EMPTY
            lead == null -> HabitsKind.EARLY
            lead.has(HabitChange.WORSE) && lead.has(HabitChange.BETTER) -> HabitsKind.MIXED
            lead.has(HabitChange.WORSE) -> HabitsKind.WORSE
            lead.has(HabitChange.BETTER) -> HabitsKind.BETTER
            lead.enough -> HabitsKind.UNCLEAR
            else -> HabitsKind.EARLY
        }
        return HabitsUi(
            kind = kind,
            title = when (kind) {
                HabitsKind.WORSE -> "Your nights look worse ${after(lead!!.habit)}"
                HabitsKind.BETTER -> "Your nights look better ${after(lead!!.habit)}"
                HabitsKind.MIXED -> "Your nights look different ${after(lead!!.habit)}"
                HabitsKind.UNCLEAR -> "No clear effect so far"
                HabitsKind.EARLY -> "Too early to say"
                HabitsKind.EMPTY -> "See what your habits do"
            },
            line = when (kind) {
                HabitsKind.EMPTY -> "Say each day which of these you had. After $NEED nights with a habit and $NEED without, Elio compares them. That takes a few weeks."
                HabitsKind.EARLY -> if (lead == null) "No habits logged yet that Elio can compare. It needs $NEED nights with one and $NEED without."
                else "${lead.habit.label}: ${verdict(lead)}"
                HabitsKind.UNCLEAR -> "Nights after a habit looked much like your other nights."
                else -> verdict(lead!!) + (worse.firstOrNull { it != lead }?.let { " ${it.habit.label} shows up too." } ?: "")
            },
            next = lead?.takeIf { kind == HabitsKind.WORSE }?.let { tryThis(it.habit) },
            days = (6L downTo 0L).map { back -> answer(i, i.today.minusDays(back), back) },
            reads = reads.map { r ->
                HabitReadUi(r.habit, r.habit.label, count(r), verdict(r), r.gaps.map(::row),
                    aside(r))
            },
            notes = listOfNotNull(
                "A late meal is one within 3 hours of bed. If you pick a habit for a day, the others count as no.",
                "This compares your own nights over ${HABIT_DAYS / 7} weeks. It shows what went together, not proof of the cause.".takeIf { reads.isNotEmpty() },
                "A gap is called clear only when it is well outside your usual swings, so a small effect can stay hidden here.".takeIf { reads.any { it.enough } },
                "There’s no need to add a habit to fill the count.".takeIf { reads.isNotEmpty() && reads.any { !it.enough } },
            ),
        )
    }

    /** What else sets this habit's nights apart, said only beside a gap it could explain. */
    private fun aside(r: HabitRead): String? {
        if (r.gaps.all { it.change == HabitChange.UNCLEAR }) return null
        val other = r.oftenWith?.let { "Often on the same day as ${noun(it)}, so the gap may belong to either." }
        val weekend = "More of these were Friday or Saturday nights, so part of the gap may be the weekend.".takeIf { r.weekendHeavy }
        return listOfNotNull(other, weekend).joinToString(" ").ifEmpty { null }
    }

    private fun answer(i: HabitsInput, date: LocalDate, back: Long): HabitAnswerUi {
        val name = when (back) {
            0L -> "Today"
            1L -> "Yesterday"
            else -> "${date.dayOfWeek.getDisplayName(TextStyle.FULL, EN)} ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, EN)}"
        }
        val habits = i.answers.firstOrNull { it.date == date }?.habits
        val said = when {
            habits == null -> "not logged"
            habits.isEmpty() -> "none of these"
            else -> habits.sorted().joinToString(", ") { it.label.lowercase(EN) }
        }
        return HabitAnswerUi(date, name, date.dayOfWeek.getDisplayName(TextStyle.SHORT, EN).take(2), habits, back > 0, "$name: $said")
    }

    private fun noun(h: Habit) = when (h) {
        Habit.ALCOHOL -> "alcohol"
        Habit.LATE_MEAL -> "a late meal"
        Habit.STRESS -> "feeling stressed"
        Habit.SCREENS -> "screens in bed"
    }

    private fun after(h: Habit) = if (h == Habit.STRESS) "after a stressful day" else (if (h == Habit.SCREENS) "with " else "after ") + noun(h)

    private fun tryThis(h: Habit) = when (h) {
        Habit.ALCOHOL -> "Worth a try: an alcohol-free evening."
        Habit.LATE_MEAL -> "Worth a try: finish eating 3 hours before bed."
        Habit.STRESS -> "Worth a try: a longer wind-down after a stressful day."
        Habit.SCREENS -> "Worth a try: charge your phone outside the bedroom."
    }

    private fun nights(n: Int) = "$n ${if (n == 1) "night" else "nights"}"

    private fun count(r: HabitRead) = "${nights(r.withNights)} with it, ${r.withoutNights} without"

    private fun verdict(r: HabitRead): String {
        val clear = r.gaps.filter { it.change != HabitChange.UNCLEAR }
        return when {
            clear.isNotEmpty() -> {
                val bad = clear.filter { it.change == HabitChange.WORSE }.map(::said)
                val good = clear.filter { it.change == HabitChange.BETTER }.map(::said)
                "On nights ${after(r.habit)}, " + listOf(join(bad), join(good)).filter { it.isNotEmpty() }.joinToString(", but ") + "."
            }
            r.enough -> "No clear difference. The gap is within your usual swings."
            r.withNights < NEED || r.withoutNights < NEED -> "${count(r)} so far. Elio compares them at $NEED of each."
            else -> "Not enough of these nights have a reading to compare."
        }
    }

    /** "you slept 48 min less", "HRV was 9 ms lower". */
    private fun said(g: HabitGap): String {
        val more = g.with > g.without
        val gap = abs(g.with.roundToInt() - g.without.roundToInt()).coerceAtLeast(1)
        return when (g.outcome) {
            HabitOutcome.SLEEP -> "you slept ${Format.duration(gap)} ${if (more) "longer" else "less"}"
            HabitOutcome.HRV -> "HRV was $gap ms ${if (more) "higher" else "lower"}"
            HabitOutcome.RHR -> "resting heart rate was $gap bpm ${if (more) "higher" else "lower"}"
        }
    }

    private fun join(v: List<String>) = if (v.size < 2) v.joinToString() else v.dropLast(1).joinToString(", ") + " and " + v.last()

    private fun row(g: HabitGap): HabitRowUi {
        fun text(v: Double) = when (g.outcome) {
            HabitOutcome.SLEEP -> Format.duration(v.roundToInt())
            HabitOutcome.HRV -> "${v.roundToInt()} ms"
            HabitOutcome.RHR -> "${v.roundToInt()} bpm"
        }
        val label = when (g.outcome) { HabitOutcome.SLEEP -> "Sleep"; HabitOutcome.HRV -> "HRV"; HabitOutcome.RHR -> "Resting heart rate" }
        return HabitRowUi(label, text(g.with), text(g.without), g.change)
    }
}
