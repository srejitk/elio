package io.github.srejitk.elio.ble

import org.junit.Assert.assertEquals
import org.junit.Test

class MinuteBucketerTest {
    private val m = MinuteBucketer.MINUTE_MS

    @Test fun `a minute is written once, when the next one starts, as the rounded average`() {
        val b = MinuteBucketer()
        assertEquals(emptyList<MinuteHr>(), b.add(70, 10_000))
        assertEquals(emptyList<MinuteHr>(), b.add(75, 20_000))
        assertEquals(listOf(MinuteHr(0, 73, 2)), b.add(80, m + 1_000))
    }

    @Test fun `flush closes a finished minute but not the one still filling`() {
        val b = MinuteBucketer()
        b.add(60, 5_000)
        assertEquals(emptyList<MinuteHr>(), b.flush(30_000))
        assertEquals(listOf(MinuteHr(0, 60, 1)), b.flush(m + 1))
        assertEquals(emptyList<MinuteHr>(), b.flush(2 * m))
    }

    @Test fun `a gap leaves no rows for the minutes with no readings`() {
        val b = MinuteBucketer()
        b.add(65, 1_000)
        assertEquals(listOf(MinuteHr(0, 65, 1)), b.add(90, 5 * m))
    }
}
