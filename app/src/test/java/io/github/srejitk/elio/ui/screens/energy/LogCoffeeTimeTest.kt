package io.github.srejitk.elio.ui.screens.energy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class LogCoffeeTimeTest {
    private val zone = ZoneOffset.UTC
    private fun i(s: String) = Instant.parse(s)

    /** 01:00 on the 22nd, day not rolled: the logical day is still the 21st. */
    private val atOne = i("2026-10-22T01:00:00Z")
    private val dayStart21 = i("2026-10-21T00:00:00Z")

    @Test fun yesterdayEveningCanBePickedAt0100() {
        val p = resolvePick(23, 30, atOne, zone, windowStart(dayStart21.toEpochMilli(), atOne))
        assertEquals(Pick.Ok(i("2026-10-21T23:30:00Z")), p)
        assertEquals(90, minutesBetween((p as Pick.Ok).at, atOne))
        assertEquals("Yesterday 23:30, 1h 30 ago.", pickNote(p, atOne, zone, dayStart21))
    }

    @Test fun earlyMorningTimeSinceMidnightIsToday() {
        val p = resolvePick(0, 30, atOne, zone, dayStart21)
        assertEquals(Pick.Ok(i("2026-10-22T00:30:00Z")), p)
        assertEquals("Today 00:30, 30 min ago.", pickNote(p, atOne, zone, dayStart21))
    }

    @Test fun nowItselfIsAllowed() {
        assertEquals(Pick.Ok(atOne), resolvePick(1, 0, atOne, zone, dayStart21))
        assertEquals("Today 01:00, just now.", pickNote(Pick.Ok(atOne), atOne, zone, dayStart21))
    }

    @Test fun futureIsRejectedOnceTheDayHasRolled() {
        val now = i("2026-10-22T14:00:00Z")
        val midnight = i("2026-10-22T00:00:00Z")
        assertEquals(Pick.Ok(i("2026-10-22T13:59:00Z")), resolvePick(13, 59, now, zone, midnight))
        assertEquals(Pick.Future, resolvePick(14, 1, now, zone, midnight))
        assertEquals(Pick.Future, resolvePick(23, 30, now, zone, midnight))
        assertEquals("That is ahead of now, 14:00. Pick a time up to now.", pickNote(Pick.Future, now, zone, midnight))
    }

    @Test fun beforeTheWindowIsTooOld() {
        val now = i("2026-10-22T14:00:00Z")
        val start = i("2026-10-22T13:30:00Z")
        assertEquals(Pick.TooOld, resolvePick(13, 0, now, zone, start))
        assertTrue(pickNote(Pick.TooOld, now, zone, start).startsWith("That is too long ago."))
    }

    @Test fun windowNeverReachesBackMoreThan24h() {
        val now = i("2026-10-22T14:00:00Z")
        // the logical day began two days ago (late wake target): still only 24 h back
        assertEquals(i("2026-10-21T14:00:00Z"), windowStart(i("2026-10-20T00:00:00Z").toEpochMilli(), now))
        // 01:00 on the 22nd: 24 h back is 01:00 on the 21st, later than the day's own 00:00 start
        assertEquals(i("2026-10-21T01:00:00Z"), windowStart(dayStart21.toEpochMilli(), atOne))
        assertEquals(dayStart21, windowStart(dayStart21.toEpochMilli(), i("2026-10-21T10:40:00Z")))
    }

    @Test fun labels() {
        assertEquals("Now", agoLabel(0))
        assertEquals("30 min ago", agoLabel(30))
        assertEquals("2 h ago", agoLabel(120))
        assertEquals("1h 15 ago", agoLabel(75))
        assertEquals("09:05", clockText(545))
        assertEquals("00:00", clockText(0))
        assertEquals("23:30 yesterday", momentText(i("2026-10-21T23:30:00Z"), atOne, zone))
        assertEquals("00:30", momentText(i("2026-10-22T00:30:00Z"), atOne, zone))
    }
}
