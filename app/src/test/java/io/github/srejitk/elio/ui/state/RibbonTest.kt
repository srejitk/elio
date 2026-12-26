package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.ZoneRun
import io.github.srejitk.elio.engine.HrParams
import io.github.srejitk.elio.engine.HrSample
import io.github.srejitk.elio.engine.LoadEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RibbonTest {
    private fun total(s: List<RibbonSlice>) = s.sumOf { it.pts.toDouble() }.toFloat()

    @Test fun slicesShareSpentPtsByLoad() {
        val s = Ribbon.slices(listOf(ZoneRun(1, 0.0, 300.0, 10.0), ZoneRun(3, 300.0, 300.0, 30.0)), 80, 200)
        assertEquals(listOf(1, 3), s.map { it.zone })
        assertEquals(20f, s[0].pts, 0.01f)
        assertEquals(60f, s[1].pts, 0.01f)
    }

    @Test fun narrowFlickersJoinTheSliceBefore() {
        // a 3 s blip into zone 3 is under 1.2% of a 200 pt plan: it widens the zone 2 slice instead of drawing a sliver
        val runs = listOf(ZoneRun(2, 0.0, 300.0, 40.0), ZoneRun(3, 300.0, 3.0, 0.5), ZoneRun(2, 303.0, 300.0, 40.0))
        val s = Ribbon.slices(runs, 81, 200)
        assertEquals(listOf(2), s.map { it.zone })
        assertEquals(81f, total(s), 0.01f)
    }

    @Test fun narrowStartCarriesIntoTheFirstWideSlice() {
        val runs = listOf(ZoneRun(1, 0.0, 5.0, 0.1), ZoneRun(2, 5.0, 600.0, 50.0))
        val s = Ribbon.slices(runs, 100, 200)
        assertEquals(listOf(2), s.map { it.zone })
        assertEquals(100f, total(s), 0.01f)
    }

    @Test fun allNarrowStillDrawsOneSlice() {
        val s = Ribbon.slices(listOf(ZoneRun(1, 0.0, 7.0, 0.2), ZoneRun(2, 7.0, 3.0, 0.3)), 1, 290)
        assertEquals(listOf(RibbonSlice(2, 1f)), s)
    }

    @Test fun noLoadOrNoPtsDrawsNothing() {
        assertTrue(Ribbon.slices(emptyList(), 40, 200).isEmpty())
        assertTrue(Ribbon.slices(listOf(ZoneRun(1, 0.0, 60.0, 5.0)), 0, 200).isEmpty())
    }

    @Test fun forecastReadsTheRecentPace() {
        // 10 min easy, then 2 min hard: the hard 2 min set the pace, not the session's average
        val runs = listOf(ZoneRun(1, 0.0, 600.0, 20.0), ZoneRun(4, 600.0, 120.0, 20.0))
        // 40 spent, half of the load in the last 2 min: 20 pts in 2 min = 10 pts/min, 50 pts to go
        assertEquals(5, Ribbon.minutesToEaseOff(runs, 40, 90, 720.0))
    }

    @Test fun forecastNeedsAMinuteOfData() {
        assertNull(Ribbon.minutesToEaseOff(listOf(ZoneRun(1, 0.0, 40.0, 1.0)), 2, 30, 40.0))
    }

    @Test fun forecastIsZeroPastTheLineAndNullWhenFarOff() {
        assertEquals(0, Ribbon.minutesToEaseOff(emptyList(), 31, 31, 300.0))
        // 1 pt per minute with 500 to go
        assertNull(Ribbon.minutesToEaseOff(listOf(ZoneRun(1, 0.0, 600.0, 1.0)), 10, 510, 600.0))
    }

    @Test fun forecastNeverSaysZeroBeforeTheLine() {
        val runs = listOf(ZoneRun(5, 0.0, 600.0, 100.0))
        assertEquals(1, Ribbon.minutesToEaseOff(runs, 99, 100, 600.0))
    }

    private val p = HrParams(55.0, 190.0, true)
    private val t0 = Instant.parse("2026-11-13T15:29:00Z")
    private fun at(sec: Long, bpm: Int) = HrSample(t0.plusSeconds(sec), bpm)

    @Test fun zoneRangesMatchLoadEngineAtEveryBpm() {
        val r = Ribbon.zoneRanges(p)!!
        for (bpm in 40..220) {
            val z = r.indexOfFirst { bpm in it } + 1
            assertEquals("bpm $bpm", LoadEngine.zone(bpm, p), z)
        }
        assertNull(Ribbon.zoneRanges(HrParams(190.0, 190.0, true)))
    }

    @Test fun runsFromHrHoldEachSampleAtMostAMinute() {
        // 110 (zone 1) for a minute, then a 5 minute silence, then 140 (zone 3)
        val hr = (0L until 60L step 5).map { at(it, 110) } + listOf(at(60, 110), at(360, 140), at(365, 140))
        val runs = Ribbon.runsFrom(hr, p, t0, t0.plusSeconds(370))
        assertEquals(listOf(1, 3), runs.map { it.zone })
        assertEquals(120.0, runs[0].sec, 0.01) // 60 s of samples, then the last one counts for its capped minute
        assertEquals(360.0, runs[1].startSec, 0.01)
    }

    @Test fun traceAveragesWindowsAndMarksGaps() {
        val hr = (0L until 120L).map { at(it, 100 + (it % 2).toInt() * 10) } + (300L until 400L).map { at(it, 130) }
        val tr = Ribbon.trace(hr, t0, t0.plusSeconds(400))
        assertEquals(20, tr.size) // 400 s in 20 s windows
        assertEquals(105, tr[0].bpm) // 100 and 110 alternating, averaged
        assertEquals(110, tr[8].bpm) // 160..180: nothing new, but the last sample (119 s, 110 bpm) is under a minute old
        assertNull(tr[10].bpm) // 200..220: over a minute with nothing
        assertEquals(130, tr.last().bpm)
    }

    @Test fun traceStaysUnderItsPointCap() {
        val hr = (0L until 3 * 3600L step 5).map { at(it, 120) }
        assertTrue(Ribbon.trace(hr, t0, t0.plusSeconds(3 * 3600L)).size <= Ribbon.TRACE_MAX_POINTS)
        assertTrue(Ribbon.trace(emptyList(), t0, t0.plusSeconds(600)).isEmpty())
        assertTrue(Ribbon.trace(hr, t0, t0).isEmpty())
    }
}
