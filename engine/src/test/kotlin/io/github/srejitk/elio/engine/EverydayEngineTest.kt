package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class EverydayEngineTest {
    private val p = HrParams(60.0, 180.0, true) // zone 2 from 120 bpm
    private val t0 = Instant.parse("2026-10-22T08:00:00Z")
    private fun t(min: Int, sec: Int = 0) = t0.plusSeconds(min * 60L + sec)

    /** One sample per [stepSec] from minute [fromMin] for [minutes] minutes. */
    private fun hr(fromMin: Int, minutes: Int, bpm: Int, stepSec: Int = 60) =
        (0 until minutes * 60 / stepSec).map { HrSample(t(fromMin, it * stepSec), bpm) }

    @Test fun sustainedZone2WalkCounts() {
        val b = EverydayEngine.bouts(hr(0, 30, 130), p, emptyList()).single()
        assertEquals(t(0), b.start)
        assertEquals(t(30), b.end) // last sample at 29:00 holds 60 s
        assertEquals(30 * 60, b.activeSec)
        assertEquals(2, LoadEngine.zone(130, p))
        // scored with the same per-minute rule as a session
        assertEquals(LoadEngine.sessionPts(hr(0, 30, 130), p, Activity.EVERYDAY, 30), b.pts)
        assertTrue(b.pts > 0)
    }

    @Test fun briefSpikeAndStairsIgnored() {
        val rest = hr(0, 10, 70)
        val stairs = hr(10, 2, 150) // 2 min only
        val after = hr(12, 10, 75)
        assertTrue(EverydayEngine.bouts(rest + stairs + after, p, emptyList()).isEmpty())
        assertTrue(EverydayEngine.bouts(listOf(HrSample(t(5), 170)), p, emptyList()).isEmpty())
    }

    @Test fun shortDipsAndGapsTolerated() {
        // 4 min walking, one 60 s dip below zone 2, 4 more min: one bout
        val walk = hr(0, 4, 125) + listOf(HrSample(t(4), 100)) + hr(5, 4, 125)
        val b = EverydayEngine.bouts(walk, p, emptyList()).single()
        assertEquals(t(0), b.start)
        assertEquals(t(9), b.end)
        assertEquals(8 * 60, b.activeSec) // the dip is in zone 1
        // a 5-minute hole splits it; each half still lasts 4 min, so both count
        val holed = hr(0, 4, 125) + hr(9, 4, 125)
        assertEquals(2, EverydayEngine.bouts(holed, p, emptyList()).size)
    }

    @Test fun timeInsideSessionsIsExcludedAndBoutsDoNotSpanThem() {
        val day = hr(0, 60, 130)
        val run = t(20) to t(40)
        val bouts = EverydayEngine.bouts(day, p, listOf(run))
        assertEquals(2, bouts.size)
        assertEquals(t(20), bouts[0].end) // hold capped at the session start
        assertEquals(t(40, 60), bouts[1].start)
        assertEquals((20 + 19) * 60, bouts.sumOf { it.activeSec })
        // a whole-hour session covers everything
        assertTrue(EverydayEngine.bouts(day, p, listOf(t(0) to t(60))).isEmpty())
    }

    @Test fun denseSamplesScoredPerMinute() {
        val dense = hr(0, 10, 140, stepSec = 5)
        val b = EverydayEngine.bouts(dense, p, emptyList()).single()
        assertEquals(10 * 60, b.activeSec)
        assertEquals(LoadEngine.sessionPts(dense, p, Activity.EVERYDAY, 10), b.pts)
    }

    @Test fun sessionSumsBoutsAndSkipsRecordedSessions() {
        val date = LocalDate.of(2026, 10, 22)
        val hr = hr(0, 10, 130) + hr(30, 30, 160) + hr(120, 10, 130)
        val workout = ActivitySession("z", Activity.RUN, t(30), t(60), Source.ZEPP)
        val s = EverydayEngine.session(date, hr, p, listOf(workout), t(200))!!
        assertEquals("everyday-2026-10-22", s.id)
        assertEquals(Activity.EVERYDAY, s.activity)
        assertTrue(s.isEveryday)
        assertEquals(t(0), s.start)
        assertEquals(t(130), s.end)
        assertEquals(20 * 60, s.activeSec)
        val expected = EverydayEngine.bouts(hr, p, listOf(t(30) to t(60))).sumOf { it.pts }
        assertEquals(expected, s.pts)
        // an open session runs to now
        val open = workout.copy(end = null)
        assertEquals(10 * 60, EverydayEngine.session(date, hr, p, listOf(open), t(200))!!.activeSec)
        // no HR: nothing (steps alone never count)
        assertNull(EverydayEngine.session(date, emptyList(), p, emptyList(), t(200)))
    }
}
