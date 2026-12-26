package io.github.srejitk.elio.engine

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ZoneHistoryTest {
    private val home = ZoneId.of("Asia/Kolkata")
    private val london = ZoneId.of("Europe/London")
    private val d = LocalDate.of(2026, 12, 20)
    private val landed = Instant.parse("2026-12-20T12:00:00Z")
    private val trip = ZoneHistory.NONE.moved(Instant.parse("2026-12-01T00:00:00Z"), home).moved(landed, london)
    private fun night(date: LocalDate, zone: ZoneId, bed: LocalTime = LocalTime.of(23, 0), wake: LocalTime = LocalTime.of(7, 0)) =
        SleepRecord(date.minusDays(1).atTime(bed).atZone(zone).toInstant(), date.atTime(wake).atZone(zone).toInstant(), 450)

    @Test fun sameZoneIsNotAMove() = assertSame(trip, trip.moved(landed.plusSeconds(60), london))

    @Test fun readsEachMomentInItsOwnZone() {
        assertEquals(home, trip.zoneAt(landed.minusSeconds(1), london))
        assertEquals(london, trip.zoneAt(landed, home))
        assertEquals(home, trip.zoneAt(Instant.EPOCH, london)) // before the history: its first zone
        assertEquals(london, ZoneHistory.NONE.zoneAt(landed, london))
    }

    @Test fun homeNightKeepsHomeClock() {
        val r = trip.stamp(night(d, home), london)
        assertEquals(LocalTime.of(7, 0), r.endIn(london).toLocalTime())
        assertEquals(d, SleepProcessor.days(listOf(r), london).single().date)
    }

    @Test fun recordedZoneWinsOverTheRecordsOwn() =
        assertEquals(home, trip.stamp(night(d, home).copy(zone = london), london).zone)

    @Test fun recordsOwnZoneStandsInBeforeTheHistory() {
        val abroad = ZoneHistory.NONE.moved(landed, london)
        assertEquals(home, abroad.stamp(night(d, home).copy(zone = home), london).zone)
        assertEquals(london, abroad.stamp(night(d, home), london).zone)
    }

    @Test fun redEyeCountsAsTheNightWhereItLanded() {
        // New York to London: asleep 21:30 to 01:30 New York, which is 06:30 in London, an hour before landing
        val ny = ZoneId.of("America/New_York")
        val z = ZoneHistory.NONE.moved(Instant.parse("2026-12-01T00:00:00Z"), ny).moved(Instant.parse("2026-12-20T07:30:00Z"), london)
        val r = z.stamp(SleepRecord(Instant.parse("2026-12-20T02:30:00Z"), Instant.parse("2026-12-20T06:30:00Z"), 220), london)
        assertEquals(london, r.zone)
        assertNotNull(SleepProcessor.days(listOf(r), london).single().main)
    }

    @Test fun rangeCoversBothClocksOnlyNearAMove() {
        val (from, to) = trip.range(d, d, london)
        assertEquals(d.atStartOfDay(home).toInstant(), from)
        assertEquals(d.plusDays(1).atStartOfDay(london).toInstant(), to)
        val old = d.minusDays(10)
        assertEquals(old.atStartOfDay(home).toInstant() to old.plusDays(1).atStartOfDay(home).toInstant(), trip.range(old, old, london))
        assertTrue(trip.changedNear(d.plusDays(1), london))
        assertFalse(trip.changedNear(d.minusDays(5), london))
    }

    @Test fun habitsAndRegularitySurviveAFlight() {
        for (id in listOf("Asia/Dubai", "Europe/London", "America/New_York", "Asia/Singapore", "Australia/Sydney", "Pacific/Auckland")) {
            val there = ZoneId.of(id)
            val z = ZoneHistory.NONE.moved(Instant.parse("2026-11-01T00:00:00Z"), home).moved(landed, there)
            val raw = (0L..20L).map { night(d.minusDays(it), home) } + (1L..3L).map { night(d.plusDays(it), there) }
            val days = SleepProcessor.days(raw.map { z.stamp(it, there) }, there)
            assertEquals(id, 24, days.count { it.main != null })
            assertEquals(id, LocalTime.of(7, 0), SleepProcessor.wakeTarget(days, there, LocalTime.of(7, 30)))
            assertEquals(id, 0, SleepProcessor.bedVarianceMin(days))
        }
    }
}
