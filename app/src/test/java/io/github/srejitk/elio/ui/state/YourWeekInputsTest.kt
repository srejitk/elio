package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

/** Your week input from the model: the last complete Mon-Sun, the sample story (nights Tue 1 - Mon 14 Dec). */
class YourWeekInputsTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 14)
    private val now = Instant.parse("2026-12-14T10:00:00Z")
    private val lightsOut = Instant.parse("2026-12-14T23:30:00Z")

    private fun model(nights: List<SleepDay>, budget: Int = 900): DayModel {
        val snap = DaySnapshot(today, zone, now, Profile(35, true, 70.0), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), null, null, null)
        return DayModel(snap, nights, null, 442 / 60.0, 0.0,
            RecoveryRead(emptySet(), Level.NORMAL, 1.0, null), HrParams(60.0, 180.0, true), budget, false, emptyList(), 0,
            null, lightsOut, emptyList(), emptyList(), null, 0.0,
            DayPlan(Directive.PUSH, 292, emptyList(), emptyList()), 14)
    }

    private fun night(d: LocalDate, bedH: Int, bedM: Int, asleep: Int): SleepDay {
        val bed = d.minusDays(1).atTime(bedH, bedM).toInstant(ZoneOffset.UTC)
        return SleepDay(d, SleepRecord(bed, bed.plusSeconds(asleep * 60L + 1800), asleep), emptyList(), asleep, 3.0)
    }

    // Mon 7 .. Sun 13: all recorded except Wed 9; bed 23:30, 23:40, (none), 23:50, 00:30, 23:25, 23:35
    private val nights = listOf(
        night(LocalDate.of(2026, 12, 7), 23, 30, 400), night(LocalDate.of(2026, 12, 8), 23, 40, 380),
        night(LocalDate.of(2026, 12, 10), 23, 50, 395), night(LocalDate.of(2026, 12, 11), 0, 30, 381),
        night(LocalDate.of(2026, 12, 12), 23, 25, 449), night(LocalDate.of(2026, 12, 13), 23, 35, 414),
        night(LocalDate.of(2026, 12, 3), 23, 0, 360), night(LocalDate.of(2026, 12, 4), 23, 0, 360), night(LocalDate.of(2026, 12, 5), 23, 0, 370),
    )

    private fun input(budget: Int = 900) = yourWeekInput(model(nights, budget), emptyMap(), today, emptyMap(), emptyMap())

    @Test fun lastCompleteWeek() {
        val i = input()
        assertEquals("Mon 7 – Sun 13 Dec", i.range)
        assertEquals(7, i.nightsMin.size)
        assertEquals(400, i.nightsMin[0])
        assertEquals(414, i.nightsMin[6])
        // a mid-week weekOf still summarises the week before its Monday
        assertEquals(i.range, yourWeekInput(model(nights), emptyMap(), LocalDate.of(2026, 12, 16), emptyMap(), emptyMap()).range)
        assertEquals("Mon 30 Nov – Sun 6 Dec", yourWeekInput(model(nights), emptyMap(), LocalDate.of(2026, 12, 7), emptyMap(), emptyMap()).range)
        assertEquals(442, i.needMin)
        assertEquals("23:30", i.targetBed)
    }

    @Test fun unrecordedNightIsNull() {
        val i = input()
        assertNull(i.nightsMin[2])
        assertNull(i.rhrDelta)
        assertNull(i.usualWeekPts)
        assertTrue(i.dayPts.all { it == null })
        // 3 nights the week before: 363 average; with fewer there is no comparison
        assertEquals(363, i.lastWeekAvgMin)
        assertNull(yourWeekInput(model(nights.take(6)), emptyMap(), today, emptyMap(), emptyMap()).lastWeekAvgMin)
        assertFalse(i.numbers.any { it.first == "Resting heart" })
    }

    @Test fun onTargetCount() {
        // 23:30, 23:40, 23:50, 00:30, 23:25, 23:35 against 23:30: 4 within 15 min
        assertEquals(4, input().onTargetNights)
        assertEquals("4 of 6 within 15 min of your 23:30 target", input().numbers.first { it.first == "Bedtime" }.second)
    }

    @Test fun usesBudget() {
        assertEquals(900, input().budget)
        assertEquals(1200, input(1200).budget)
    }
}
