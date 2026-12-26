package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.graphics.Color
import io.github.srejitk.elio.engine.Activity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class FormatTest {
    @Test fun durationZeroPad() {
        assertEquals("7h 05", Format.duration(425))
        assertEquals("7h 20", Format.duration(440))
        assertEquals("1h 00", Format.duration(60))
        assertEquals("45 min", Format.duration(45))
        assertEquals("0 min", Format.duration(0))
        assertEquals("0 min", Format.duration(-5))
    }

    @Test fun timeAndNames() {
        assertEquals("06:05", Format.time(Instant.parse("2026-10-22T06:05:00Z"), ZoneId.of("UTC")))
        assertEquals("Table tennis", Format.activityName(Activity.TABLE_TENNIS))
        Activity.values().forEach { assert(Format.activityName(it).isNotBlank()) }
    }

    @Test fun tokenCompleteness() {
        for (c in listOf(EbColors.Light, EbColors.Dark)) {
            Activity.values().forEach { a ->
                val ac = c.activity(a)
                assertNotEquals(Color.Unspecified, ac.fill)
                assertNotEquals(Color.Unspecified, ac.tint)
                assertNotEquals(Color.Unspecified, ac.ink)
            }
            assertNotEquals(c.activity(Activity.WALK).fill, c.activity(Activity.RUN).fill)
        }
        assertEquals(Color(0xFFF6F4EE), EbColors.Light.base)
        assertEquals(Color(0xFF17140F), EbColors.Dark.base)
        assertEquals(Color(0x0F1D241F), EbColors.Light.ring)
        assertEquals(Color(0xFFE5735F), EbColors.Dark.activity(Activity.WALK).fill)
        assertEquals(Color(0xFF5C2A42), EbColors.Light.activity(Activity.RUN).heroText)
        assertEquals(Color(0xFFB9B7E0), EbColors.Light.sleepLight)
        assertEquals(Color(0xFFB87A00), EbColors.Light.caffeineLine)
    }
}
