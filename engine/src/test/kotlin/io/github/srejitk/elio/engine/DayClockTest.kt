package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class DayClockTest {
    private fun d(now: String, target: LocalTime, woke: Boolean, zone: ZoneId = ZoneOffset.UTC) =
        DayClock.logicalDate(Instant.parse(now), zone, target, woke)

    @Test fun rolloverAt0400For0700() {
        val t = LocalTime.of(7, 0)
        assertEquals(LocalDate.of(2026, 10, 22), d("2026-10-23T03:59:00Z", t, false))
        assertEquals(LocalDate.of(2026, 10, 23), d("2026-10-23T04:00:00Z", t, false))
        assertEquals(LocalDate.of(2026, 10, 22), d("2026-10-23T00:18:00Z", t, false))
    }

    @Test fun earlyTargetClampsToMidnight() {
        assertEquals(LocalDate.of(2026, 10, 23), d("2026-10-23T00:30:00Z", LocalTime.of(2, 0), false))
    }

    @Test fun wokeTodayWins() {
        assertEquals(LocalDate.of(2026, 10, 23), d("2026-10-23T01:00:00Z", LocalTime.of(7, 0), true))
        assertEquals(LocalDate.of(2026, 10, 23), d("2026-10-23T02:00:00Z", LocalTime.of(7, 0), true))
    }

    @Test fun zoneOffset() {
        assertEquals(LocalDate.of(2026, 10, 22), d("2026-10-22T19:00:00Z", LocalTime.of(7, 0), false, ZoneId.of("Asia/Kolkata")))
    }

    private val london = ZoneId.of("Europe/London")

    /** Spring forward (29 Mar 2026, 01:00 GMT becomes 02:00 BST): the 04:00 rollover is on the wall clock, an hour sooner in UTC. */
    @Test fun springForwardRollsOverAtLocalFour() {
        val t = LocalTime.of(7, 0)
        assertEquals(LocalDate.of(2026, 3, 28), d("2026-03-29T02:59:00Z", t, false, london)) // 03:59 BST
        assertEquals(LocalDate.of(2026, 3, 29), d("2026-03-29T03:00:00Z", t, false, london)) // 04:00 BST
    }

    /** A rollover inside the skipped hour (target 04:30, rollover 01:30) happens at the first instant after the gap. */
    @Test fun springForwardRolloverInTheGap() {
        val t = LocalTime.of(4, 30)
        assertEquals(LocalDate.of(2026, 3, 28), d("2026-03-29T00:59:00Z", t, false, london)) // 00:59 GMT
        assertEquals(LocalDate.of(2026, 3, 29), d("2026-03-29T01:00:00Z", t, false, london)) // 02:00 BST
    }

    /** Fall back (25 Oct 2026, 02:00 BST becomes 01:00 GMT): the repeated 01:xx hour stays the evening before. */
    @Test fun fallBackRollsOverAtLocalFour() {
        val t = LocalTime.of(7, 0)
        assertEquals(LocalDate.of(2026, 10, 24), d("2026-10-25T00:30:00Z", t, false, london)) // 01:30 BST
        assertEquals(LocalDate.of(2026, 10, 24), d("2026-10-25T01:30:00Z", t, false, london)) // 01:30 GMT, again
        assertEquals(LocalDate.of(2026, 10, 24), d("2026-10-25T03:59:00Z", t, false, london)) // 03:59 GMT
        assertEquals(LocalDate.of(2026, 10, 25), d("2026-10-25T04:00:00Z", t, false, london)) // 04:00 GMT
    }

    /**
     * A rollover inside the repeated hour (target 04:30, rollover 01:30): the first 01:30 (BST) turns the day, and the
     * second pass through 01:xx (GMT) must not take it back to the evening before.
     */
    @Test fun fallBackRolloverInTheRepeatedHourNeverStepsBack() {
        val t = LocalTime.of(4, 30)
        assertEquals(LocalDate.of(2026, 10, 24), d("2026-10-25T00:29:00Z", t, false, london)) // 01:29 BST
        assertEquals(LocalDate.of(2026, 10, 25), d("2026-10-25T00:30:00Z", t, false, london)) // 01:30 BST
        assertEquals(LocalDate.of(2026, 10, 25), d("2026-10-25T01:00:00Z", t, false, london)) // 01:00 GMT, again
        assertEquals(LocalDate.of(2026, 10, 25), d("2026-10-25T01:15:00Z", t, false, london)) // 01:15 GMT
        assertEquals(LocalDate.of(2026, 10, 25), d("2026-10-25T02:00:00Z", t, false, london)) // 02:00 GMT
    }

    /** Every minute across both transitions: the logical day only ever moves forward. */
    @Test fun neverStepsBackAcrossTransitions() {
        for (target in listOf(LocalTime.of(2, 0), LocalTime.of(4, 30), LocalTime.of(5, 0), LocalTime.of(7, 0))) {
            for (start in listOf("2026-03-28T12:00:00Z", "2026-10-24T12:00:00Z")) {
                var prev: LocalDate? = null
                var t = Instant.parse(start)
                repeat(24 * 60) {
                    val day = DayClock.logicalDate(t, london, target, false)
                    prev?.let { p -> assertTrue("$target at $t: $day after $p", !day.isBefore(p)) }
                    prev = day
                    t = t.plusSeconds(60)
                }
            }
        }
    }

    /** Once the wake is logged the day is the local calendar date, on either side of a transition. */
    @Test fun wokeTodayAcrossTransitions() {
        val t = LocalTime.of(7, 0)
        assertEquals(LocalDate.of(2026, 3, 29), d("2026-03-29T01:30:00Z", t, true, london))
        assertEquals(LocalDate.of(2026, 10, 25), d("2026-10-25T01:30:00Z", t, true, london))
    }
}
