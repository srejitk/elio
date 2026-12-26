package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class LoadEngineTest {
    private val p = HrParams(55.0, 190.0, true)
    private val t0 = Instant.parse("2026-10-22T10:00:00Z")

    private fun samples(minutes: Int, bpm: Int) =
        (0 until minutes).flatMap { m ->
            listOf(HrSample(t0.plusSeconds(m * 60L + 5), bpm), HrSample(t0.plusSeconds(m * 60L + 35), bpm))
        }

    @Test fun hrParamsExample() {
        assertEquals(HrParams(55.0, 190.0, true), LoadEngine.hrParams(listOf(50.0, 52.0, 54.0), 190, 35, true))
    }

    @Test fun hrParamsFallbacks() {
        val r = LoadEngine.hrParams(emptyList(), null, 40, false)
        assertEquals(208 - 0.7 * 40, r.max, 1e-9)
        assertFalse(r.male)
        // observed clamped to prior + 10
        assertEquals(208 - 0.7 * 35 + 10, LoadEngine.hrParams(emptyList(), 230, 35, true).max, 1e-9)
    }

    @Test fun zoneSecondsFromSamples() {
        val end = t0.plusSeconds(600)
        // 10 min sampled every 30 s at 130 bpm: zone of 130 for the whole window
        val z = LoadEngine.zoneSeconds(samples(10, 130), p, t0, end)
        assertEquals(5, z.size)
        assertEquals(600 - 5, z.sum()) // first sample at +5 s
        assertEquals(z.sum(), z[LoadEngine.zone(130, p) - 1])
        // samples outside the window are ignored; long gaps are capped
        val gappy = listOf(HrSample(t0.minusSeconds(30), 180), HrSample(t0, 100), HrSample(t0.plusSeconds(300), 170))
        val g = LoadEngine.zoneSeconds(gappy, p, t0, end)
        assertEquals(60, g[LoadEngine.zone(100, p) - 1])
        assertEquals(60, g[LoadEngine.zone(170, p) - 1])
        assertEquals(listOf(0, 0, 0, 0, 0), LoadEngine.zoneSeconds(emptyList(), p, t0, end))
    }

    @Test fun zoneExample() {
        assertEquals(4, LoadEngine.zone(156, p))
        assertEquals(1, LoadEngine.zone(60, p))
        assertEquals(5, LoadEngine.zone(185, p))
    }

    @Test fun meditationZero() {
        assertEquals(0, LoadEngine.sessionPts(samples(20, 150), p, Activity.MEDITATION, 20))
        assertEquals(0, LoadEngine.sessionPts(emptyList(), p, Activity.MEDITATION, 20))
    }

    @Test fun tableTennisFloor() {
        // HR at rest -> x = 0 -> floor of x 0.35 applies: 60 * 0.35*0.64*exp(1.92*0.35) * 4
        val floor = Math.round(60 * 0.35 * 0.64 * Math.exp(1.92 * 0.35) * 4).toInt()
        assertEquals(floor, LoadEngine.sessionPts(samples(60, 55), p, Activity.TABLE_TENNIS, 60))
        // run is not floored
        assertEquals(0, LoadEngine.sessionPts(samples(60, 55), p, Activity.RUN, 60))
    }

    @Test fun strengthMinPerMinute() {
        assertTrue(LoadEngine.sessionPts(samples(30, 60), p, Activity.STRENGTH, 30) >= 150)
    }

    @Test fun trimpValue() {
        // x = 0.5 for 10 min: 10*0.5*0.64*exp(0.96)*4
        val bpm = 55 + (135 / 2.0).toInt() // 122 -> x ~0.496
        val x = (bpm - 55) / 135.0
        val exp = Math.round(10 * x * 0.64 * Math.exp(1.92 * x) * 4).toInt()
        assertEquals(exp, LoadEngine.sessionPts(samples(10, bpm), p, Activity.RUN, 10))
    }

    @Test fun budgetClamp() {
        assertEquals(2000, LoadEngine.dailyBudget(List(28) { 5000 }, 1.0, 900).first)
        assertEquals(300, LoadEngine.dailyBudget(List(28) { 10 }, 1.0, 900).first)
        assertFalse(LoadEngine.dailyBudget(List(28) { 5000 }, 1.0, 900).second)
    }

    @Test fun budgetEstimated() {
        assertEquals(900 to true, LoadEngine.dailyBudget(listOf(500, 500, 500), 1.0, 900))
        assertEquals(810 to true, LoadEngine.dailyBudget(emptyList(), 0.9, 900))
        assertEquals(690 to false, LoadEngine.dailyBudget(List(10) { 600 }, 1.0, 900))
        // the starting points only matter until a week of days is in
        assertEquals(400 to true, LoadEngine.dailyBudget(emptyList(), 1.0, Defaults.GENERAL.startPts))
        assertEquals(690 to false, LoadEngine.dailyBudget(List(10) { 600 }, 1.0, Defaults.GENERAL.startPts))
    }

    @Test fun emptyHrZero() {
        assertEquals(0, LoadEngine.sessionPts(emptyList(), p, Activity.RUN, 0))
        assertEquals(450, LoadEngine.sessionPts(emptyList(), p, Activity.TABLE_TENNIS, 60))
        assertEquals(480, LoadEngine.sessionPts(emptyList(), p, Activity.BADMINTON, 60))
        assertEquals(30, LoadEngine.sessionPts(emptyList(), p, Activity.WALK, 30))
    }

    @Test fun hrParamsRestNeverReachesMax() {
        val hp = LoadEngine.hrParams(listOf(400.0), null, 40, true)
        assertTrue(hp.rest < hp.max - 30)
        assertTrue(LoadEngine.zone(150, hp) in 1..5)
    }

    private val day = LocalDate.of(2026, 12, 24)

    /** [perDay] on each of the 40 days before [day], with [last] on the most recent ones, oldest first. */
    private fun past(vararg last: Int, perDay: Int = 800): Map<LocalDate, Int> =
        (1..40).associate { day.minusDays(it.toLong()) to (last.getOrNull(last.size - it) ?: perDay) }

    private fun budget(pts: Map<LocalDate, Int>, mult: (LocalDate) -> Double = { 1.0 }) =
        LoadEngine.budgetOn(day, LoadEngine.baseline(day, pts), pts, 900, mult)

    @Test fun aHardDayLowersTheNextMorning() {
        val usual = budget(past())
        assertEquals(DayBudget(920, false), usual)
        // the average alone would have raised it
        assertTrue(LoadEngine.dailyBudget(LoadEngine.baseline(day, past(1600)), 1.0, 900).first > usual.pts)
        val after = budget(past(1600))
        assertEquals(830, after.pts) // 10% under 920, the most one hard day takes
        assertTrue(after.easePts > 0)
        assertEquals(870, budget(past(930)).pts) // barely over: 5%
        assertEquals(0, budget(past(920)).easePts) // exactly on budget is not over
    }

    @Test fun theDayAfterAnEasyDayIsBackToUsual() {
        val b = budget(past(1600, 400))
        assertEquals(0, b.easePts)
        assertTrue(b.pts >= 920)
    }

    @Test fun overIsJudgedAgainstTheBudgetThatDayHad() {
        // yesterday's 850 is under a usual day's 920, but the day before was hard and left yesterday 830
        assertTrue(budget(past(1600, 850)).easePts > 0)
        assertEquals(0, budget(past(850)).easePts)
        // and a low recovery yesterday made its budget smaller too
        assertTrue(budget(past(850)) { if (it == day.minusDays(1)) 0.9 else 1.0 }.easePts > 0)
    }

    @Test fun aGapOrThinHistoryEasesNothingItShouldNot() {
        // the hard day was two days ago and yesterday has no record
        assertEquals(0, budget(past(1600, 0) - day.minusDays(1)).easePts)
        // first week: the 900 estimate still eases, from 900
        val few = (1..3).associate { day.minusDays(it.toLong()) to 500 } + (day.minusDays(1) to 2000)
        assertEquals(DayBudget(810, true, 90), budget(few))
        // seven days with the hard one, six without: the average is not swapped for the estimate
        val week = (1..7).associate { day.minusDays(it.toLong()) to 2000 }
        assertEquals(LoadEngine.eased(2000, 2000, 900), budget(week).pts)
    }

    @Test fun easingHoldsAtTheEdges() {
        assertEquals(270, LoadEngine.eased(300, 900, 300)) // the lowest budget still eases
        assertEquals(700, LoadEngine.eased(700, 2000, 900, 0.7)) // three recovery flags already took the most
        assertEquals(700, LoadEngine.eased(750, 2000, 900, 0.75)) // the two together stop at 70% of usual
    }
}
