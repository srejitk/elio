package io.github.srejitk.elio.engine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random
import kotlin.random.asJavaRandom

class PlanEffectTest {
    private val start = LocalDate.of(2026, 11, 1)
    private fun day(i: Int, kept: Boolean?, sleep: Int? = 420, hrv: Double? = 55.0, rhr: Double? = 55.0, part: PlanPart = PlanPart.BED) =
        PlanDay(start.plusDays(i.toLong()), if (kept == null) emptyMap() else mapOf(part to kept), sleep, hrv, rhr)

    /** [n] days on plan around the first value and [n] others around the second, swinging by [swing] either way. */
    private fun hrv(kept: Double, other: Double, swing: Double, n: Int = 10) = (0 until 2 * n).map { i ->
        day(i, i < n, hrv = (if (i < n) kept else other) + if (i % 2 == 0) swing else -swing)
    }

    private fun effect(days: List<PlanDay>, o: Outcome, part: PlanPart = PlanPart.BED) = PlanEffect.read(days, part).compared.first { it.outcome == o }.effect

    @Test fun aWideSteadyGapIsClearAndASmallOrNoisyOneIsNot() {
        assertEquals(Effect.BETTER, effect(hrv(60.0, 52.0, 3.0), Outcome.HRV))
        assertEquals(Effect.WORSE, effect(hrv(52.0, 60.0, 3.0), Outcome.HRV))
        assertEquals("noise", Effect.UNCLEAR, effect(hrv(60.0, 52.0, 12.0), Outcome.HRV))
        assertEquals("too small to matter", Effect.UNCLEAR, effect(hrv(56.0, 54.5, 0.0), Outcome.HRV))
    }

    @Test fun aLowerRestingHeartRateIsBetter() {
        val days = (0 until 20).map { day(it, it < 10, rhr = if (it < 10) 52.0 else 56.0) }
        assertEquals(Effect.BETTER, effect(days, Outcome.RHR))
    }

    @Test fun nothingIsComparedWithoutEnoughOfBoth() {
        val r = PlanEffect.read((0 until 24).map { day(it, it >= 4) }, PlanPart.BED)
        assertEquals(20, r.keptDays); assertEquals(4, r.otherDays); assertFalse(r.enough)
        // enough days, but too few of them with a reading
        val few = PlanEffect.read((0 until 20).map { day(it, it < 10, hrv = if (it < 14) 55.0 else null) }, PlanPart.BED)
        assertEquals(listOf(Outcome.SLEEP, Outcome.RHR), few.compared.map { it.outcome })
    }

    @Test fun daysWithNothingToJudgeAreLeftOut() {
        val r = PlanEffect.read(listOf(day(0, null), day(1, true), day(2, false)), PlanPart.BED)
        assertEquals(1, r.keptDays); assertEquals(1, r.otherDays)
    }

    @Test fun theBudgetIsNotJudgedByThatNightsLength() {
        val days = (0 until 20).map { day(it, it < 10, sleep = if (it < 10) 480 else 300, part = PlanPart.BUDGET) }
        assertEquals(listOf(Outcome.HRV, Outcome.RHR), PlanEffect.read(days, PlanPart.BUDGET).compared.map { it.outcome })
    }

    /** With a plan that does nothing, chance alone must rarely look like an effect, over every part and outcome at once. */
    @Test fun chanceRarelyLooksLikeAnEffect() {
        val r = Random(7).asJavaRandom()
        val weeks = 2000
        val wrong = (0 until weeks).count {
            val days = (0 until 42).map { i ->
                PlanDay(start.plusDays(i.toLong()), PlanPart.entries.associateWith { r.nextBoolean() },
                    (430 + 45 * r.nextGaussian()).toInt(), 55 + 7 * r.nextGaussian(), 55 + 2.5 * r.nextGaussian())
            }
            PlanPart.entries.any { p -> PlanEffect.read(days, p).compared.any { it.effect != Effect.UNCLEAR } }
        }
        println("false alarms: ${100.0 * wrong / weeks}%")
        assertTrue("$wrong of $weeks", wrong < weeks * 0.06)
    }
}
