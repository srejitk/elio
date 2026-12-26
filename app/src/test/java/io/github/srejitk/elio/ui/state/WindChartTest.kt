package io.github.srejitk.elio.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WindChartTest {
    private val day = LocalDate.of(2026, 10, 23)
    private fun ms(h: Int, m: Int = 0) = day.atTime(h, m).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun chart(now: Long, windDown: Long = ms(22, 45), bed: Long = ms(23, 30), curve: List<ChartPoint> = ramp()) =
        WindChartData(curve, now, windDown, bed, "UTC")

    /** Alertness 1.0 at 08:00 falling 0.1 an hour to 0.0 at 18:00 then 2.0 later: values chosen to test the fit. */
    private fun ramp() = (0..40).map { ChartPoint(ms(6) + it * 30 * 60_000L, 1.0 + it * 0.1) }

    @Test fun windowStartsAnHourBeforeNowOrTwoBeforeWindDown() {
        // now 21:00: now - 1h = 20:00, wind-down - 2h = 20:45; the earlier wins
        assertEquals(ms(20), WindChart.frame(chart(ms(21))).startMs)
        // now 22:30: now - 1h = 21:30, wind-down - 2h = 20:45; the earlier wins
        assertEquals(ms(20, 45), WindChart.frame(chart(ms(22, 30))).startMs)
    }

    @Test fun windowEndsHalfAnHourAfterBedAndIsAtLeastThreeHoursWide() {
        assertEquals(ms(23, 59).plus(60_000L), WindChart.frame(chart(ms(22))).endMs)
        // a narrow window widens to three hours
        val f = WindChart.frame(chart(ms(23, 40), windDown = ms(23, 20), bed = ms(23, 30)))
        assertEquals(3 * 3_600_000L, f.endMs - f.startMs)
    }

    @Test fun yFitsTheCurveInsideTheWindowWithEightPercentHeadroom() {
        val c = chart(ms(21))
        val f = WindChart.frame(c)
        val inside = c.curve.filter { it.atMs in f.startMs..f.endMs }.map { it.alertness }
        val lo = inside.min(); val hi = inside.max()
        assertEquals(lo - 0.08 * (hi - lo), f.lo, 1e-9)
        assertEquals(hi + 0.08 * (hi - lo), f.hi, 1e-9)
    }

    @Test fun everythingClampsToThePlot() {
        val f = WindChart.frame(chart(ms(21)))
        assertEquals(0f, f.y(-50.0), 0f)
        assertEquals(1f, f.y(50.0), 0f)
        assertEquals(0f, f.x(f.startMs - 1_000_000), 0f)
        assertEquals(1f, f.x(f.endMs + 1_000_000), 0f)
        assertTrue(f.y(f.lo + 0.5 * (f.hi - f.lo)) in 0.49f..0.51f)
    }

    @Test fun nowIsHiddenWhenOutsideTheWindow() {
        assertNotNull(WindChart.frame(chart(ms(21))).nowFrac)
        assertNull(WindChart.frame(chart(ms(23, 59) + 120_000L)).nowFrac) // past bed + 30 min
        assertNull(WindChart.frame(chart(ms(23, 59), windDown = ms(22, 45), bed = ms(23, 0))).nowFrac) // bed 23:00, end 23:30
    }

    @Test fun nowFractionSitsInsideThePlot() {
        // window 20:00..24:00, now 21:00
        assertEquals(0.25f, WindChart.frame(chart(ms(21))).nowFrac!!, 0.001f)
    }

    @Test fun flatOrEmptyCurveStillGivesARange() {
        val f = WindChart.frame(chart(ms(21), curve = emptyList()))
        assertTrue(f.hi > f.lo)
        val flat = WindChart.frame(chart(ms(21), curve = listOf(ChartPoint(ms(21), 0.5), ChartPoint(ms(22), 0.5))))
        assertTrue(flat.hi > flat.lo)
    }

    @Test fun ticksAreWholeHoursInsideTheWindow() {
        val f = WindChart.frame(chart(ms(21)))
        assertEquals(listOf("20", "21", "22", "23", "00"), f.ticks.map { it.label })
        assertTrue(f.ticks.all { it.frac in 0f..1f })
    }
}
