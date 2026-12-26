package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class WeeklyCoachTest {
    private val utc = ZoneOffset.UTC
    private val end = LocalDate.of(2026, 10, 21)

    private fun day(date: LocalDate, bed: String, asleep: Int): SleepDay {
        val bt = LocalTime.parse(bed)
        val wake = date.atTime(7, 0).toInstant(utc)
        val bedDate = if (bt.isAfter(LocalTime.of(7, 0))) date.minusDays(1) else date
        return SleepDay(date, SleepRecord(bedDate.atTime(bt).toInstant(utc), wake, asleep), emptyList(), asleep, 3.0)
    }

    private fun nights(n: Int, bed: String, wakeT: String, asleep: Int) =
        (0 until n).map { day(end.minusDays(it.toLong()), bed, asleep) }

    private fun alt(a: String, b: String) = (0 until 7).map { day(end.minusDays(it.toLong()), if (it % 2 == 0) a else b, 480) }

    private fun run(d: List<SleepDay>, ideal: LocalTime? = LocalTime.of(23, 0), w: Int = 3, n: List<NightSignals> = emptyList()) =
        WeeklyCoach.review(d, n, 8.0, ideal, w, end, utc)

    @Test fun keepGoing() {
        assertEquals(WeekReview(480, 480, 7, 7, 0, null, null, 3, Focus.KEEP_GOING, null, 1380, 420, 0), run(nights(7, "23:00", "07:00", 480)))
    }

    @Test fun sleepMore() = assertEquals(Focus.SLEEP_MORE, run(nights(7, "23:00", "07:00", 400)).focus)

    @Test fun hitBedtime() {
        val r = run(nights(7, "00:30", "07:00", 480))
        assertEquals(0, r.bedOnTarget)
        assertEquals(Focus.HIT_BEDTIME, r.focus)
    }

    @Test fun noTargetSkipsHits() {
        val r = run(nights(7, "00:30", "07:00", 480), ideal = null)
        assertNull(r.bedOnTarget)
        assertEquals(Focus.KEEP_GOING, r.focus)
    }

    @Test fun steadyBedtime() {
        val r = run(alt("22:30", "01:30"), ideal = null)
        assertTrue(r.bedSdMin!! > 30)
        assertEquals(Focus.STEADY_BEDTIME, r.focus)
    }

    @Test fun moveMore() = assertEquals(Focus.MOVE_MORE, run(nights(7, "23:00", "07:00", 480), w = 1).focus)

    private fun sig(d: LocalDate, rhr: Double?) = NightSignals(d, null, rhr, null, null, null)

    @Test fun rhrDelta() {
        val n = (7..13).map { sig(end.minusDays(it.toLong()), 60.0) } + (0..6).map { sig(end.minusDays(it.toLong()), 57.0) }
        assertEquals(-3.0, run(nights(7, "23:00", "07:00", 480), n = n).rhrDelta!!, 1e-9)
        val few = (7..13).map { sig(end.minusDays(it.toLong()), 60.0) } + (0..1).map { sig(end.minusDays(it.toLong()), 57.0) }
        assertNull(run(nights(7, "23:00", "07:00", 480), n = few).rhrDelta)
    }

    @Test fun midnightWrap() {
        assertEquals(7, run(nights(7, "23:50", "07:00", 480), ideal = LocalTime.of(0, 5)).bedOnTarget)
    }

    @Test fun fewNights() {
        val r = run(nights(2, "23:00", "07:00", 480))
        assertNull(r.bedSdMin)
        assertEquals(2, r.nightsCounted)
        assertNull(run(emptyList()).avgSleepMin)
    }

    @Test fun typicalIsMedianNotRange() {
        // one outlier at 03:00 does not drag the usual bedtime off 23:00
        val t = WeeklyCoach.typical(listOf(1380.0, 1385.0, 1375.0, 1380.0, 180.0))!!
        assertEquals(1380, t.medianMin)
        assertTrue(t.spreadMin!! > 0)
    }

    @Test fun typicalWrapsMidnight() {
        assertEquals(0, WeeklyCoach.typical(listOf(1430.0, 10.0, 0.0))!!.medianMin)
    }

    @Test fun typicalOneNightHasNoSpread() {
        val t = WeeklyCoach.typical(listOf(1390.0))!!
        assertEquals(1390, t.medianMin)
        assertNull(t.spreadMin)
        assertNull(WeeklyCoach.typical(emptyList()))
    }

    @Test fun avgDeltaVersusPreviousWeek() {
        val d = nights(7, "23:00", "07:00", 480) + (7..13).map { day(end.minusDays(it.toLong()), "23:00", 450) }
        assertEquals(30, run(d).avgDeltaMin)
        // under 3 nights the week before: no delta
        val few = nights(7, "23:00", "07:00", 480) + (7..8).map { day(end.minusDays(it.toLong()), "23:00", 450) }
        assertNull(run(few).avgDeltaMin)
        assertNull(run(nights(7, "23:00", "07:00", 480)).avgDeltaMin)
    }

    @Test fun oneNightHasMedianButNoSpreadOrDelta() {
        val r = run(nights(1, "23:20", "07:00", 450))
        assertEquals(1400, r.bedMedianMin)
        assertEquals(420, r.wakeMedianMin)
        assertNull(r.bedSdMin)
        assertNull(r.wakeSdMin)
        assertNull(r.avgDeltaMin)
    }
}
