package io.github.srejitk.elio.engine

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

/** The habits a day can be tagged with. A short closed list: each one added makes a chance finding more likely. */
enum class Habit { ALCOHOL, LATE_MEAL, STRESS, SCREENS }

/** What the user said about [date]. An empty [habits] is an answer, "none of these"; a day never answered has no HabitDay. */
data class HabitDay(val date: LocalDate, val habits: Set<Habit>)

/** An answered day and what followed it: that night's sleep, and the next morning's HRV and resting heart rate. */
data class HabitNight(val date: LocalDate, val habits: Set<Habit>, val sleepMin: Int?, val hrvMs: Double?, val rhrBpm: Double?) {
    val hasReading: Boolean get() = sleepMin != null || hrvMs != null || rhrBpm != null
}

enum class HabitOutcome { SLEEP, HRV, RHR }

/** How an outcome differs after a habit. [UNCLEAR] is a gap that ordinary night-to-night swings can explain. */
enum class HabitChange { BETTER, WORSE, UNCLEAR }

/** The average of [outcome] after days [with] the habit and after days [without] it. */
data class HabitGap(val outcome: HabitOutcome, val with: Double, val without: Double, val change: HabitChange)

/**
 * [withNights] and [withoutNights] count the nights with any reading; [gaps] holds only the outcomes with enough nights
 * on both sides. [weekendHeavy] is true when the habit falls on Fridays and Saturdays far more than the other days do;
 * [oftenWith] is another habit that comes along with this one far more than without it, so a gap may belong to either.
 */
data class HabitRead(val habit: Habit, val withNights: Int, val withoutNights: Int, val gaps: List<HabitGap>, val weekendHeavy: Boolean, val oftenWith: Habit? = null) {
    val enough: Boolean get() = gaps.isNotEmpty()
    fun has(c: HabitChange): Boolean = gaps.any { it.change == c }
}

/**
 * Compares the user's own nights after a habit with their other answered nights. It describes what went together, not what
 * caused what, so a gap is only called when chance would rarely make one that wide.
 */
object HabitEffect {
    /** Nights needed on each side before anything is compared. */
    const val MIN_NIGHTS = 5

    /** Two-sided 5% shared over every habit and outcome looked at together (12 of them), as a normal quantile. */
    private const val Z = 2.865

    /** Gaps under these do not matter, however steady they are. */
    private val SMALLEST = mapOf(HabitOutcome.SLEEP to 10.0, HabitOutcome.HRV to 2.0, HabitOutcome.RHR to 1.0)

    /** How much larger the share of weekend nights, or of another habit, must be on the habit's side to be worth saying. */
    private const val SHARE_GAP = 0.4

    fun read(nights: List<HabitNight>, habit: Habit): HabitRead {
        val (with, without) = nights.filter { it.hasReading }.partition { habit in it.habits }
        fun moreOften(test: (HabitNight) -> Boolean): Double =
            if (with.isEmpty() || without.isEmpty()) 0.0 else with.count(test).toDouble() / with.size - without.count(test).toDouble() / without.size
        val weekend = moreOften { it.date.dayOfWeek == DayOfWeek.FRIDAY || it.date.dayOfWeek == DayOfWeek.SATURDAY } >= SHARE_GAP
        val other = Habit.entries.filter { it != habit }.maxBy { o -> moreOften { o in it.habits } }.takeIf { o -> moreOften { o in it.habits } >= SHARE_GAP }
        return HabitRead(habit, with.size, without.size, HabitOutcome.entries.mapNotNull { compare(it, with, without) }, weekend, other)
    }

    private fun value(o: HabitOutcome, n: HabitNight): Double? = when (o) {
        HabitOutcome.SLEEP -> n.sleepMin?.toDouble()
        HabitOutcome.HRV -> n.hrvMs
        HabitOutcome.RHR -> n.rhrBpm
    }

    private fun compare(o: HabitOutcome, with: List<HabitNight>, without: List<HabitNight>): HabitGap? {
        val a = with.mapNotNull { value(o, it) }
        val b = without.mapNotNull { value(o, it) }
        if (a.size < MIN_NIGHTS || b.size < MIN_NIGHTS) return null
        val gap = a.average() - b.average()
        // one spread for both sides: if the habit did nothing they would be the same nights, and a habit's few nights
        // are too few to judge their own spread by
        val df = a.size + b.size - 2
        val se = sqrt((squares(a) + squares(b)) / df * (1.0 / a.size + 1.0 / b.size))
        val change = when {
            abs(gap) < SMALLEST.getValue(o) || abs(gap) < needed(df) * se -> HabitChange.UNCLEAR
            // a lower resting heart rate is the good direction
            (gap > 0) != (o == HabitOutcome.RHR) -> HabitChange.BETTER
            else -> HabitChange.WORSE
        }
        return HabitGap(o, a.average(), b.average(), change)
    }

    /** Standard errors a gap must span: [Z] widened for [df] degrees of freedom (Student's t, first two Cornish-Fisher terms). */
    internal fun needed(df: Int): Double {
        val z3 = Z * Z * Z
        return Z + (z3 + Z) / (4 * df) + (5 * z3 * Z * Z + 16 * z3 + 3 * Z) / (96.0 * df * df)
    }

    private fun squares(v: List<Double>): Double {
        val m = v.average()
        return v.sumOf { (it - m) * (it - m) }
    }
}
