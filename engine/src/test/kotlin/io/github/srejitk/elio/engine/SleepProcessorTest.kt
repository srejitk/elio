package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class SleepProcessorTest {
    private val utc: ZoneId = ZoneOffset.UTC

    private fun at(s: String) = Instant.parse(s)
    private fun rec(start: String, end: String, asleep: Int) = SleepRecord(at(start), at(end), asleep)

    /** A night ending on [wake] date at hh:mm, [asleepMin] asleep, bed [bedH]h before wake span. */
    private fun night(wake: LocalDate, bed: String, wakeT: String, asleep: Int): SleepRecord {
        val bt = LocalTime.parse(bed)
        val wt = LocalTime.parse(wakeT)
        val wakeI = wake.atTime(wt).toInstant(ZoneOffset.UTC)
        val bedDate = if (bt.isAfter(wt)) wake.minusDays(1) else wake
        return SleepRecord(bedDate.atTime(bt).toInstant(ZoneOffset.UTC), wakeI, asleep)
    }

    private fun nights(n: Int, bed: String, wakeT: String, asleep: Int, last: LocalDate = LocalDate.of(2026, 10, 21)) =
        SleepProcessor.days((0 until n).map { night(last.minusDays(it.toLong()), bed, wakeT, asleep) }, utc)

    @Test fun mainAcrossMidnight() {
        val main = rec("2026-10-20T23:20:00Z", "2026-10-21T06:40:00Z", 420)
        val nap = rec("2026-10-21T13:30:00Z", "2026-10-21T13:55:00Z", 20)
        val d = SleepProcessor.days(listOf(main, nap), utc)
        assertEquals(listOf(SleepDay(LocalDate.of(2026, 10, 21), main, listOf(nap), 420, 3.0)), d)
    }

    @Test fun napUnder3hDaytime() {
        val nap = rec("2026-10-21T14:00:00Z", "2026-10-21T15:30:00Z", 80)
        val d = SleepProcessor.days(listOf(nap), utc)
        assertEquals(1, d.size)
        assertNull(d[0].main)
        assertEquals(listOf(nap), d[0].naps)
        assertEquals(0, d[0].tstMin)
        assertTrue(!d[0].midsleepHour.isNaN())
    }

    @Test fun emptyAndNoiseIgnored() {
        assertEquals(emptyList<SleepDay>(), SleepProcessor.days(emptyList(), utc))
        assertEquals(emptyList<SleepDay>(), SleepProcessor.days(listOf(rec("2026-10-21T13:00:00Z", "2026-10-21T13:08:00Z", 5)), utc))
    }

    @Test fun needEmptyIsPrior() = assertEquals(8.0, SleepProcessor.needHours(emptyList()), 1e-9)

    @Test fun needClamped() {
        assertEquals(9.0, SleepProcessor.needHours(nights(14, "22:00", "08:00", 600)), 1e-9)
        assertEquals(7.0, SleepProcessor.needHours(nights(14, "01:00", "06:00", 240)), 1e-9)
        assertEquals(7.75, SleepProcessor.needHours(nights(14, "23:00", "06:40", 450)), 1e-9)
    }

    @Test fun debtZeroWhenAtNeed() {
        val d = nights(14, "23:00", "06:40", 450)
        assertEquals(0.0, SleepProcessor.debtHours(d, 7.5), 1e-9)
        assertEquals(0.0, SleepProcessor.debtHours(emptyList(), 7.5), 1e-9)
    }

    @Test fun debtShortNights() {
        val d = nights(14, "23:00", "06:40", 450 - 25)
        val debt = SleepProcessor.debtHours(d, 7.5)
        assertTrue("debt=$debt", debt > 0.0 && debt < 5.84)
    }

    @Test fun debtAsOfEarlierDayUsesOnlyNightsUpToIt() {
        val last = LocalDate.of(2026, 10, 21)
        // 7 short nights a week ago, then 7 nights of plenty: debt has fallen since
        val d = nights(7, "22:00", "06:40", 540, last) + nights(7, "23:00", "06:40", 360, last.minusDays(7))
        val now = SleepProcessor.debtHours(d, 7.5)
        val weekAgo = SleepProcessor.debtHours(d.filter { !it.date.isAfter(last.minusDays(7)) }, 7.5)
        assertTrue("now=$now weekAgo=$weekAgo", now < weekAgo)
        // order of the list does not matter: the latest night in it is the reference day
        assertEquals(weekAgo, SleepProcessor.debtHours(d.filter { !it.date.isAfter(last.minusDays(7)) }.reversed(), 7.5), 1e-9)
    }

    @Test fun debtCapped() {
        assertEquals(10.0, SleepProcessor.debtHours(nights(14, "01:00", "06:00", 240), 9.0), 1e-9)
    }

    @Test fun bedVarianceCircular() {
        val recs = (0 until 14).map {
            night(LocalDate.of(2026, 10, 21).minusDays(it.toLong()), if (it % 2 == 0) "23:30" else "00:30", "07:30", 400)
        }
        assertEquals(30, SleepProcessor.bedVarianceMin(SleepProcessor.days(recs, utc)))
    }

    @Test fun bedVarianceTooFew() {
        assertNull(SleepProcessor.bedVarianceMin(nights(2, "23:30", "07:00", 400)))
        assertNull(SleepProcessor.bedVarianceMin(emptyList()))
    }

    @Test fun wakeTargetDefaultAndCircular() {
        assertEquals(LocalTime.of(7, 30), SleepProcessor.wakeTarget(emptyList(), utc, LocalTime.of(7, 30)))
        assertEquals(LocalTime.of(6, 40), SleepProcessor.wakeTarget(nights(14, "23:00", "06:40", 420), utc, LocalTime.of(7, 30)))
    }

    @Test fun lightsOutBasic() {
        val d = nights(14, "23:20", "06:40", 420)
        assertEquals(at("2026-10-20T22:40:00Z"), SleepProcessor.lightsOut(d, LocalDate.of(2026, 10, 21), utc, 7.75, 0.0, LocalTime.of(6, 40)))
    }

    @Test fun lightsOutClampedToHabitPlus45() {
        val d = nights(14, "23:00", "06:40", 420)
        // raw = 06:40 - (9 + 1) h - 15 min = 20:25 ; habitual 23:00 - 45 min = 22:15
        assertEquals(at("2026-10-20T22:15:00Z"), SleepProcessor.lightsOut(d, LocalDate.of(2026, 10, 21), utc, 9.0, 8.0, LocalTime.of(6, 40)))
    }

    @Test fun lightsOutFloorHoldsWhenUsualBedIsAfterMidnight() {
        // usual bed 03:09 is on the wake date, 45 min before it is 02:24 that morning, not the evening before
        val d = nights(14, "03:09", "07:03", 400)
        val date = LocalDate.of(2026, 10, 21)
        assertEquals(at("2026-10-21T02:24:00Z"), SleepProcessor.lightsOut(d, date, utc, 8.0, 8.0, LocalTime.of(7, 3)))
        // the target (22:48 the evening before) is untouched by the floor
        assertEquals(at("2026-10-20T22:48:00Z"), SleepProcessor.idealLightsOut(date, utc, 8.0, 0.0, LocalTime.of(7, 3)))
        // a usual bed before midnight keeps the floor on the evening before
        val eve = nights(14, "23:30", "07:03", 400)
        assertEquals(at("2026-10-20T22:45:00Z"), SleepProcessor.lightsOut(eve, date, utc, 8.0, 8.0, LocalTime.of(7, 3)))
    }

    @Test fun lightsOutNoHistory() {
        // 06:45 - 8h - 15min = 22:30
        assertEquals(at("2026-10-20T22:30:00Z"), SleepProcessor.lightsOut(emptyList(), LocalDate.of(2026, 10, 21), utc, 8.0, 0.0, LocalTime.of(6, 45)))
    }

    @Test fun targetStepsFromHabit() {
        val d = nights(14, "00:30", "08:00", 420)
        val date = LocalDate.of(2026, 10, 21)
        assertEquals(at("2026-10-20T23:45:00Z"), SleepProcessor.lightsOut(d, date, utc, 8.0, 0.0, LocalTime.of(7, 0)))
        assertEquals(at("2026-10-20T22:45:00Z"), SleepProcessor.idealLightsOut(date, utc, 8.0, 0.0, LocalTime.of(7, 0)))
    }

    @Test fun wakeAtNoHistory() {
        assertEquals(at("2026-10-20T22:45:00Z"), SleepProcessor.lightsOut(emptyList(), LocalDate.of(2026, 10, 21), utc, 8.0, 0.0, LocalTime.of(7, 0)))
    }

    // ---- nights with no recorded sleep ----

    private val oct21 = LocalDate.of(2026, 10, 21)

    @Test fun withMissedAddsADayKeepingNaps() {
        val nap = rec("2026-10-21T14:00:00Z", "2026-10-21T14:30:00Z", 25)
        val base = SleepProcessor.days(listOf(nap), utc)
        val d = SleepProcessor.withMissed(base, listOf(MissedNightInput(oct21, 0))).single()
        assertEquals(SleepDay(oct21, null, listOf(nap), 0, 3.0, missed = true), d)
    }

    @Test fun withMissedAddsDateWithNoDayAtAll() {
        val base = nights(3, "23:00", "06:40", 420)
        val out = SleepProcessor.withMissed(base, listOf(MissedNightInput(oct21.plusDays(1), 90)))
        assertEquals(4, out.size)
        assertEquals(oct21.plusDays(1), out.last().date)
        assertEquals(90, out.last().tstMin)
        assertTrue(out.last().missed)
        assertEquals(out, out.sortedBy { it.date })
    }

    @Test fun realMainNightWinsOverTheOverride() {
        val base = nights(3, "23:00", "06:40", 420)
        val out = SleepProcessor.withMissed(base, listOf(MissedNightInput(oct21, 0)))
        assertEquals(base, out)
        assertTrue(out.none { it.missed })
    }

    @Test fun withMissedWithNothingMissedIsTheSameList() {
        val base = nights(3, "23:00", "06:40", 420)
        assertEquals(base, SleepProcessor.withMissed(base, emptyList()))
    }

    @Test fun debtCountsAMissedNight() {
        val base = nights(7, "23:00", "06:40", 480, last = oct21.minusDays(1))
        val need = SleepProcessor.needHours(base)
        val before = SleepProcessor.debtHours(base, need)
        val after = SleepProcessor.debtHours(SleepProcessor.withMissed(base, listOf(MissedNightInput(oct21, 0))), need)
        // a night with no sleep owes the whole need, at full weight
        assertTrue("$before -> $after", after - before > need - 1.0)
    }

    @Test fun debtOfAMissedNightUsesNapCreditAndEnteredHours() {
        val nap = rec("2026-10-21T14:00:00Z", "2026-10-21T15:00:00Z", 60)
        val base = SleepProcessor.days(listOf(nap), utc)
        val none = SleepProcessor.debtHours(SleepProcessor.withMissed(base, listOf(MissedNightInput(oct21, 0))), 8.0)
        // 8 h need, no sleep, 45 min of nap credit
        assertEquals(8.0 - 0.75, none, 1e-9)
        val entered = SleepProcessor.debtHours(SleepProcessor.withMissed(base, listOf(MissedNightInput(oct21, 300))), 8.0)
        assertEquals(8.0 - 5.0 - 0.75, entered, 1e-9)
    }

    @Test fun needAndTimingIgnoreAMissedNight() {
        val base = nights(14, "23:00", "06:40", 400)
        val withMissed = SleepProcessor.withMissed(base, listOf(MissedNightInput(oct21.plusDays(1), 0)))
        assertEquals(SleepProcessor.needHours(base), SleepProcessor.needHours(withMissed), 1e-12)
        assertEquals(SleepProcessor.wakeTarget(base, utc, LocalTime.of(7, 30)), SleepProcessor.wakeTarget(withMissed, utc, LocalTime.of(7, 30)))
        assertEquals(SleepProcessor.bedVarianceMin(base), SleepProcessor.bedVarianceMin(withMissed))
        val d = oct21.plusDays(2)
        assertEquals(
            SleepProcessor.lightsOut(base, d, utc, 8.0, 0.0, LocalTime.of(7, 0)),
            SleepProcessor.lightsOut(withMissed, d, utc, 8.0, 0.0, LocalTime.of(7, 0)),
        )
    }

    // ---- isSleepless ----

    private val wakeTarget = LocalTime.of(6, 30)
    private val afterWake = at("2026-10-21T08:00:00Z")

    /** A sample every [everyMin] minutes from midnight until [until]. */
    private fun worn(everyMin: Int, until: String = "2026-10-21T06:30:00Z"): List<HrSample> =
        generateSequence(at("2026-10-21T00:00:00Z")) { it.plusSeconds(everyMin * 60L) }
            .takeWhile { it.isBefore(at(until)) }.map { HrSample(it, 60) }.toList()

    private fun sleepless(
        hr: List<HrSample> = worn(5), days: List<SleepDay> = emptyList(), lastHrAt: Instant? = at("2026-10-21T07:30:00Z"),
        now: Instant = afterWake,
    ) = SleepProcessor.isSleepless(oct21, utc, hr, days, wakeTarget, lastHrAt, now)

    @Test fun sleeplessWhenWornSyncedAndNoNight() = assertTrue(sleepless())

    @Test fun notSleeplessWhenTheWatchWasNotWorn() {
        assertFalse(sleepless(hr = emptyList()))
        // only the evening before the night: 3 of 26 bins
        assertFalse(sleepless(hr = worn(5, until = "2026-10-21T00:45:00Z")))
    }

    @Test fun sleeplessNeedsSixtyPercentOfTheNightWorn() {
        // 26 bins from 00:00 to 06:30: every other bin is 13 = 50%, every bin but a few is over 60%
        val half = worn(15).filterIndexed { i, _ -> i % 2 == 0 }
        assertFalse(sleepless(hr = half))
        val most = worn(15).filterIndexed { i, _ -> i % 5 != 0 }
        assertTrue(sleepless(hr = most))
    }

    @Test fun notSleeplessBeforeTheSleepCouldHaveSynced() {
        assertFalse(sleepless(lastHrAt = null))
        assertFalse(sleepless(lastHrAt = at("2026-10-21T03:00:00Z")))
        assertTrue(sleepless(lastHrAt = at("2026-10-21T06:30:00Z")))
    }

    @Test fun notSleeplessBeforeTheWakeTarget() = assertFalse(sleepless(now = at("2026-10-21T05:00:00Z"), lastHrAt = at("2026-10-21T05:00:00Z")))

    @Test fun notSleeplessWhenThereIsAMainNight() {
        val days = nights(1, "23:00", "06:40", 420)
        assertEquals(oct21, days.single().date)
        assertFalse(sleepless(days = days))
        // a nap alone is not a night
        assertTrue(sleepless(days = SleepProcessor.days(listOf(rec("2026-10-21T14:00:00Z", "2026-10-21T14:30:00Z", 25)), utc)))
    }

    @Test fun sleeplessCountsOnlyTheNight() {
        // samples after the wake target do not make up for an unworn night
        val day = worn(5, until = "2026-10-21T08:00:00Z").filter { it.at >= at("2026-10-21T06:30:00Z") }
        assertFalse(sleepless(hr = day))
    }

    @Test fun goalLightsOutIsTheEveningBeforeWhenBedIsLaterThanWake() {
        val d = LocalDate.of(2026, 10, 22)
        assertEquals(at("2026-10-21T23:30:00Z"), SleepProcessor.goalLightsOut(d, utc, LocalTime.of(23, 30), LocalTime.of(7, 30)))
    }

    @Test fun goalLightsOutIsOnTheWakeDateWhenBedIsEarlierThanWake() {
        val d = LocalDate.of(2026, 10, 22)
        assertEquals(at("2026-10-22T00:30:00Z"), SleepProcessor.goalLightsOut(d, utc, LocalTime.of(0, 30), LocalTime.of(8, 0)))
    }
}
