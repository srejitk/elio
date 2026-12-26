package io.github.srejitk.elio.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HrCsvTest {
    private val cols = HrCsv.HEADER.split(",").size

    @Test fun rowWithNullsHasEmptyFieldsAndSameColumnCount() {
        val line = HrCsv.row(MinuteRow("2026-11-21T14:05:00+05:30", null, 0, null, 80, null, "lost", 12))
        assertEquals("2026-11-21T14:05:00+05:30,row,,0,,80,,lost,12,,", line)
        assertEquals(cols, line.split(",").size)
    }

    @Test fun rowWithValues() {
        assertEquals("t,row,71,58,40,79,63,connected,3600,,", HrCsv.row(MinuteRow("t", 71, 58, 40, 79, 63, "connected", 3600)))
    }

    @Test fun escapeQuotesCommasAndQuotes() {
        assertEquals("plain", HrCsv.escape("plain"))
        assertEquals("\"a,b\"", HrCsv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", HrCsv.escape("say \"hi\""))
    }

    @Test fun eventLine() {
        val line = HrCsv.event("t", 5, "ble_lost", "x,y", "lost")
        assertEquals("t,event,,,,,,lost,5,ble_lost,\"x,y\"", line)
    }
}

class MinuteAggregatorTest {
    private val m = 60_000L

    @Test fun latestHrAndSampleCountPerMinute() {
        val a = MinuteAggregator(0)
        a.onBpm(60, 1_000); a.onBpm(65, 30_000); a.onBpm(70, m + 5)
        val out = a.flush(2 * m)
        assertEquals(listOf(Bucket(0, 65, 2, null), Bucket(m, 70, 1, null)), out)
    }

    @Test fun emptyMinutesAreFilled() {
        val a = MinuteAggregator(0)
        a.onBpm(60, 1_000)
        val out = a.flush(4 * m)
        assertEquals(4, out.size)
        assertEquals(listOf(0, 0, 0), out.drop(1).map { it.hrSamples })
        assertNull(out[1].hrLatest)
    }

    @Test fun gapOver180IsNotFilled() {
        val a = MinuteAggregator(0)
        a.onBpm(60, 1_000)
        assertEquals(1, a.flush(500 * m).size)
        assertEquals(179, MinuteAggregator(0).flush(179 * m).size)
    }

    @Test fun currentMinuteNotEmittedAndNoReEmit() {
        val a = MinuteAggregator(0)
        a.onBpm(60, 1_000)
        assertTrue(a.flush(30_000).isEmpty())
        assertEquals(1, a.flush(m + 1).size)
        assertTrue(a.flush(m + 2).isEmpty())
    }

    @Test fun stepsBaselineIsZeroThenDeltas() {
        val a = MinuteAggregator(0)
        a.onStepCounter(1000, 1_000)
        a.onStepCounter(1010, 20_000)
        a.onStepCounter(1030, m + 1)
        val out = a.flush(3 * m)
        assertEquals(listOf<Long?>(10, 20, 0), out.map { it.stepsDelta })
    }

    @Test fun counterResetUsesNewValueAsIncrement() {
        val a = MinuteAggregator(0)
        a.onStepCounter(5000, 1_000)
        a.onStepCounter(30, 2_000)
        assertEquals(30L, a.flush(m)[0].stepsDelta)
    }

    @Test fun stepsNullUntilSensorSeen() {
        val a = MinuteAggregator(0)
        a.onStepCounter(10, m + 1)
        val out = a.flush(3 * m)
        assertEquals(listOf<Long?>(null, 0, 0), out.map { it.stepsDelta })
    }
}

class BackoffTest {
    @Test fun doublesCapsAndResets() {
        val b = Backoff(5_000, 20_000)
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 20_000L), List(4) { b.next() })
        b.reset()
        assertEquals(5_000L, b.next())
    }
}

class HrSummaryTest {
    @Test fun emptyAndHeaderOnly() {
        assertEquals("no data", HrSummary.summarize(emptyList()))
        assertEquals("no data", HrSummary.summarize(listOf(HrCsv.HEADER)))
    }

    @Test fun summarizesRowsEventsAndStrapDrain() {
        val lines = listOf(
            HrCsv.HEADER,
            HrCsv.event("2026-11-21T00:00:00+05:30", 0, "service_start", "restart=false gap_s=na", "searching"),
            HrCsv.row(MinuteRow("2026-11-21T00:01:00+05:30", 70, 5, 0, 90, 80, "connected", 60)),
            HrCsv.row(MinuteRow("2026-11-21T00:02:00+05:30", null, 0, 3, 90, 80, "lost", 120)),
            HrCsv.row(MinuteRow("2026-11-21T12:01:00+05:30", 72, 4, 3, 85, 79, "connected", 43200)),
            HrCsv.event("2026-11-21T12:01:30+05:30", 43230, "battery_exempt", "false", "connected"),
            HrCsv.event("2026-11-21T12:02:00+05:30", 43260, "ble_lost", "a,b", "lost"),
        )
        val s = HrSummary.summarize(lines)
        assertTrue(s, "rows=3 events=3" in s)
        assertTrue(s, "minutes_with_hr=2 (66%)" in s)
        assertTrue(s, "minutes_connected=2 (66%)" in s)
        assertTrue(s, "event ble_lost=1" in s)
        assertTrue(s, "service_start 2026-11-21T00:00:00+05:30 restart=false gap_s=na" in s)
        assertTrue(s, "largest_gap_min=719" in s)
        assertTrue(s, "phone_batt 90 -> 85" in s)
        assertTrue(s, "strap_batt 80 -> 79 drop=1 per_24h=2.0" in s)
        assertTrue(s, "battery_exempt false" in s)
    }
}
