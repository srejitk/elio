package io.github.srejitk.elio.engine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random
import kotlin.random.asJavaRandom

class HabitEffectTest {
    private val monday = LocalDate.of(2026, 11, 2)
    private fun night(i: Int, with: Boolean, sleep: Int? = 420, hrv: Double? = 55.0, rhr: Double? = 55.0) =
        HabitNight(monday.plusDays(i.toLong()), if (with) setOf(Habit.ALCOHOL) else emptySet(), sleep, hrv, rhr)

    /** [n] nights after alcohol around [with] and 20 others around [without], swinging by [swing] either way. */
    private fun hrv(with: Double, without: Double, swing: Double, n: Int = 6) = (0 until n + 20).map { i ->
        night(i, i < n, hrv = (if (i < n) with else without) + if (i % 2 == 0) swing else -swing)
    }

    private fun change(nights: List<HabitNight>, o: HabitOutcome) = HabitEffect.read(nights, Habit.ALCOHOL).gaps.first { it.outcome == o }.change

    @Test fun aWideSteadyGapIsClearAndASmallOrNoisyOneIsNot() {
        assertEquals(HabitChange.WORSE, change(hrv(45.0, 55.0, 4.0), HabitOutcome.HRV))
        assertEquals(HabitChange.BETTER, change(hrv(65.0, 55.0, 4.0), HabitOutcome.HRV))
        assertEquals("noise", HabitChange.UNCLEAR, change(hrv(45.0, 55.0, 12.0), HabitOutcome.HRV))
        assertEquals("too small to matter", HabitChange.UNCLEAR, change(hrv(53.5, 55.0, 0.0), HabitOutcome.HRV))
    }

    @Test fun aHigherRestingHeartRateIsWorse() =
        assertEquals(HabitChange.WORSE, change((0 until 20).map { night(it, it < 8, rhr = if (it < 8) 60.0 else 55.0) }, HabitOutcome.RHR))

    @Test fun nothingIsComparedUnderFiveNightsASide() {
        val four = HabitEffect.read((0 until 30).map { night(it, it < 4, hrv = if (it < 4) 20.0 else 55.0) }, Habit.ALCOHOL)
        assertEquals(4, four.withNights); assertEquals(26, four.withoutNights); assertFalse(four.enough)
        assertFalse(HabitEffect.read((0 until 30).map { night(it, it >= 4) }, Habit.ALCOHOL).enough)
        // enough nights, but too few of them with a reading
        val few = HabitEffect.read((0 until 20).map { night(it, it < 6, hrv = if (it < 2) null else 55.0) }, Habit.ALCOHOL)
        assertEquals(listOf(HabitOutcome.SLEEP, HabitOutcome.RHR), few.gaps.map { it.outcome })
    }

    @Test fun nightsWithNoReadingAreNotCounted() {
        val r = HabitEffect.read(listOf(night(0, true, null, null, null), night(1, true), night(2, false)), Habit.ALCOHOL)
        assertEquals(1, r.withNights); assertEquals(1, r.withoutNights)
    }

    @Test fun aWeekendHabitSaysSo() {
        // Friday and Saturday are days 4 and 5 of each week
        assertTrue(HabitEffect.read((0 until 28).map { night(it, it % 7 in 4..5) }, Habit.ALCOHOL).weekendHeavy)
        assertFalse(HabitEffect.read((0 until 28).map { night(it, it % 2 == 0) }, Habit.ALCOHOL).weekendHeavy)
    }

    @Test fun habitsThatComeTogetherAreNamed() {
        fun nights(meal: (Int) -> Boolean) = (0 until 30).map { i -> night(i, i % 3 == 0).let { if (meal(i)) it.copy(habits = it.habits + Habit.LATE_MEAL) else it } }
        assertEquals(Habit.LATE_MEAL, HabitEffect.read(nights { it % 6 == 0 }, Habit.ALCOHOL).oftenWith)
        assertNull(HabitEffect.read(nights { it % 2 == 0 }, Habit.ALCOHOL).oftenWith)
    }

    @Test fun fewerNightsNeedAWiderGap() {
        // Student's t at 1 - 0.05 / 24, from tables: 3.95 for 8 degrees of freedom and 3.00 for 50
        assertEquals(3.95, HabitEffect.needed(8), 0.1)
        assertEquals(3.00, HabitEffect.needed(50), 0.05)
    }

    /** With habits that do nothing, chance alone must rarely look like an effect, over every habit and outcome at once. */
    @Test fun chanceRarelyLooksLikeAnEffect() {
        val r = Random(11).asJavaRandom()
        val runs = 3000
        val often = mapOf(Habit.ALCOHOL to 0.15, Habit.LATE_MEAL to 0.3, Habit.STRESS to 0.2, Habit.SCREENS to 0.6)
        for (days in listOf(21, 56)) {
            val wrong = (0 until runs).count {
                val nights = (0 until days).map { i ->
                    HabitNight(monday.plusDays(i.toLong()), often.filter { r.nextDouble() < it.value }.keys,
                        (430 + 45 * r.nextGaussian()).toInt(), 55 + 7 * r.nextGaussian(), 55 + 2.5 * r.nextGaussian())
                }
                Habit.entries.any { h -> HabitEffect.read(nights, h).gaps.any { it.change != HabitChange.UNCLEAR } }
            }
            println("false alarms over $days days: ${100.0 * wrong / runs}%")
            assertTrue("$wrong of $runs over $days days", wrong < runs * 0.06)
        }
    }

    /** What it can and cannot see in eight weeks, so the wording can stay honest: weekly drinks, HRV swinging by 7 ms. */
    @Test fun aLargeEffectIsUsuallyFoundInEightWeeks() {
        val r = Random(5).asJavaRandom()
        fun found(drop: Double) = (0 until 1000).count {
            val nights = (0 until 56).map { i -> night(i, i % 7 == 4, hrv = 55 - (if (i % 7 == 4) drop else 0.0) + 7 * r.nextGaussian()) }
            change(nights, HabitOutcome.HRV) == HabitChange.WORSE
        } / 10.0
        println("found: 12 ms ${found(12.0)}%, 8 ms ${found(8.0)}%, 5 ms ${found(5.0)}%")
        assertTrue(found(12.0) > 85)
    }
}
