package io.github.srejitk.elio.engine

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

/** The three things a day's plan asks for: bed by its time, coffee before last call, points inside the budget. */
enum class PlanPart { BED, COFFEE, BUDGET }

/** What a plan can move by the next morning. */
enum class Outcome { SLEEP, HRV, RHR }

/** How an outcome differs on days the plan was kept. [UNCLEAR] is a gap that ordinary night-to-night swings can explain. */
enum class Effect { BETTER, WORSE, UNCLEAR }

/**
 * One past day: which parts of its plan were [kept] (a part with nothing recorded to judge it by is absent), and the night
 * and morning that followed it.
 */
data class PlanDay(val date: LocalDate, val kept: Map<PlanPart, Boolean>, val sleepMin: Int?, val hrvMs: Double?, val rhrBpm: Double?)

/** The average of [outcome] after days a part was [kept], and after [other] days. */
data class Compared(val outcome: Outcome, val kept: Double, val other: Double, val effect: Effect)

/** [keptDays] and [otherDays] count every judged day; [compared] holds only the outcomes with enough days on both sides. */
data class PartEffect(val part: PlanPart, val keptDays: Int, val otherDays: Int, val compared: List<Compared>) {
    val enough: Boolean get() = compared.isNotEmpty()
    fun has(e: Effect): Boolean = compared.any { it.effect == e }
}

/**
 * Compares the user's own days with and without each part of the plan kept. It describes what went together, not what
 * caused what, so it only calls a gap when it is large against the usual swings.
 */
object PlanEffect {
    /** Days needed on each side before anything is compared. */
    const val MIN_DAYS = 5

    /** A gap counts when it is at least this many standard errors wide. Strict, because several gaps are looked at together. */
    private const val CLEAR_SE = 3.0

    /** Gaps under these do not matter, however steady they are. */
    private val SMALLEST = mapOf(Outcome.SLEEP to 10.0, Outcome.HRV to 2.0, Outcome.RHR to 1.0)

    /** Sleep is left out for the budget: a day's points are not a plan for that night's length. */
    private val OUTCOMES = mapOf(
        PlanPart.BED to listOf(Outcome.SLEEP, Outcome.HRV, Outcome.RHR),
        PlanPart.COFFEE to listOf(Outcome.SLEEP, Outcome.HRV, Outcome.RHR),
        PlanPart.BUDGET to listOf(Outcome.HRV, Outcome.RHR),
    )

    fun read(days: List<PlanDay>, part: PlanPart): PartEffect {
        val (kept, other) = days.filter { part in it.kept }.partition { it.kept.getValue(part) }
        return PartEffect(part, kept.size, other.size, OUTCOMES.getValue(part).mapNotNull { compare(it, kept, other) })
    }

    private fun value(o: Outcome, d: PlanDay): Double? = when (o) {
        Outcome.SLEEP -> d.sleepMin?.toDouble()
        Outcome.HRV -> d.hrvMs
        Outcome.RHR -> d.rhrBpm
    }

    private fun compare(o: Outcome, kept: List<PlanDay>, other: List<PlanDay>): Compared? {
        val a = kept.mapNotNull { value(o, it) }
        val b = other.mapNotNull { value(o, it) }
        if (a.size < MIN_DAYS || b.size < MIN_DAYS) return null
        val gap = a.average() - b.average()
        val se = sqrt(variance(a) / a.size + variance(b) / b.size)
        val effect = when {
            abs(gap) < SMALLEST.getValue(o) || abs(gap) < CLEAR_SE * se -> Effect.UNCLEAR
            // a lower resting heart rate is the good direction
            (gap > 0) != (o == Outcome.RHR) -> Effect.BETTER
            else -> Effect.WORSE
        }
        return Compared(o, a.average(), b.average(), effect)
    }

    private fun variance(v: List<Double>): Double {
        val m = v.average()
        return v.sumOf { (it - m) * (it - m) } / (v.size - 1)
    }
}
