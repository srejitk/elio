package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.engine.SleepRecord
import io.github.srejitk.elio.engine.ZoneHistory
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class OverviewInputsTest {
    private val date = LocalDate.of(2026, 12, 14)
    private val india = ZoneId.of("Asia/Kolkata")

    private fun input(vararg doses: Pair<String, Double>, zone: ZoneId = india, profile: Profile = Profile(40, true, 70.0), landed: ZoneId = zone): OverviewInput {
        val sleep = (0L until 20).map { i ->
            val d = date.minusDays(i)
            SleepRecord(d.minusDays(1).atTime(23, 20).atZone(zone).toInstant(), d.atTime(6, 40).atZone(zone).toInstant(), 420)
        }
        val list = doses.map { (at, mg) -> CaffeineDose(java.time.LocalDateTime.parse(at).atZone(zone).toInstant(), mg) }
        val m = DayModelFactory.build(DaySnapshot(date, landed, date.atTime(15, 0).atZone(landed).toInstant(), profile,
            sleep.map { it.copy(zone = zone) }, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, null, null,
            zones = ZoneHistory.NONE.moved(Instant.EPOCH, zone).moved(date.atTime(10, 0).atZone(landed).toInstant(), landed)))
        val days = (0L..6).map(date::minusDays)
        return overviewInput(m, days.associateWith { 420 }, days.associateWith { 500 }, list)
    }

    @Test fun sevenDaysEndToday() {
        val i = input()
        assertEquals("Tue 8 – Mon 14 Dec", i.range)
        assertEquals(listOf("Tu", "We", "Th", "Fr", "Sa", "Su", "Mo"), i.days.map { it.label })
        assertEquals("Thursday 10 December", i.days[2].name)
        assertEquals("Wed", i.days[2].coffeeDay)
        assertEquals(listOf(6), i.days.indices.filter { i.days[it].today })
    }

    @Test fun coffeeSitsOverTheNightItCameBefore() {
        val i = input("2026-12-09T08:30" to 95.0, "2026-12-09T18:30" to 95.0, "2026-12-14T09:00" to 95.0)
        assertEquals(18 * 60 + 30, i.days[2].coffeeMin)
        assertTrue(i.days[2].lateCoffee)
        assertNull("today's own cup is about tonight, not the night shown", i.days[6].coffeeMin)
        assertEquals(1, i.days.count { it.coffeeMin != null })
    }

    @Test fun aMorningCupIsNotLateAndNeitherIsAWeakTea() {
        val i = input("2026-12-09T09:00" to 95.0, "2026-12-11T18:00" to 20.0)
        assertFalse(i.days[2].lateCoffee)
        assertEquals(18 * 60, i.days[4].coffeeMin)
        assertFalse(i.days[4].lateCoffee)
    }

    @Test fun aCupAfterMidnightBelongsToTheEveningBefore() {
        val i = input("2026-12-10T00:40" to 95.0)
        assertEquals(24 * 60 + 40, i.days[2].coffeeMin)
        assertTrue(i.days[2].lateCoffee)
        assertNull(i.days[3].coffeeMin)
    }

    @Test fun todaysCoffeeDoesNotMoveTheWeeksLastCall() =
        assertEquals(input().lastCallMin, input("2026-12-14T09:00" to 190.0, "2026-12-14T11:00" to 190.0).lastCallMin)

    @Test fun timesAreTheZonesOwn() {
        val a = input("2026-12-09T18:30" to 95.0)
        val b = input("2026-12-09T18:30" to 95.0, zone = ZoneId.of("America/New_York"))
        assertEquals(a, b)
    }

    @Test fun aCupFromBeforeAFlightKeepsItsTime() {
        for (there in listOf("Europe/London", "America/New_York", "Australia/Sydney")) {
            val i = input("2026-12-09T18:30" to 95.0, "2026-12-11T09:00" to 95.0, landed = ZoneId.of(there))
            assertEquals(there, listOf(null, null, 18 * 60 + 30, null, 9 * 60, null, null), i.days.map { it.coffeeMin })
            assertEquals(there, listOf(2), i.days.indices.filter { i.days[it].lateCoffee })
        }
    }

    @Test fun windDownTimeOnlyWithTheReminderOn() {
        assertNotNull(input().windDownAt)
        assertNull(input(profile = Profile(40, true, 70.0, windDownReminder = false)).windDownAt)
        assertNull(input(profile = Profile(40, true, 70.0, nudgesOff = setOf("WIND_DOWN"))).windDownAt)
        assertFalse(input(profile = Profile(40, true, 70.0, nudgesOff = setOf("LAST_CALL"))).lastCallNudge)
    }
}
