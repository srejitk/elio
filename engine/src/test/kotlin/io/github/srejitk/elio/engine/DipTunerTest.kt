package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class DipTunerTest {
    private val utc = ZoneOffset.UTC
    private val first = LocalDate.of(2026, 9, 1)
    private fun wakeOf(d: LocalDate, h: Int = 7, zone: ZoneId = utc): Instant = d.atTime(h, 0).atZone(zone).toInstant()
    private fun day(d: LocalDate, wake: Instant?) =
        SleepDay(d, wake?.let { SleepRecord(it.minus(Duration.ofHours(8)), it, 480) }, emptyList(), 480, 3.0)
    private fun ci(wake: Instant, afterMin: Long, rating: Int) = EnergyCheckIn(wake.plus(Duration.ofMinutes(afterMin)), rating)
    private val end = Instant.parse("2027-01-01T00:00:00Z")

    /** [n] days, each waking at 07:00 with a 4 at +3 h, [dipRating] at +6 h and a 4 at +8 h. */
    private fun history(n: Int, dipRating: Int = 1): Pair<List<EnergyCheckIn>, List<SleepDay>> {
        val dates = (0 until n).map { first.plusDays(it.toLong()) }
        val days = dates.map { day(it, wakeOf(it)) }
        val cis = dates.flatMap { d -> val w = wakeOf(d); listOf(ci(w, 180, 4), ci(w, 360, dipRating), ci(w, 480, 4)) }
        return cis to days
    }

    @Test fun elevenSamplesTuneNothing() {
        val (c, d) = history(4)
        val t = DipTuner.tune(c.dropLast(1), d, end)
        assertEquals(11, t.samples)
        assertNull(t.feltDipH)
    }

    @Test fun learnsTheLowRatedHalfHour() {
        val (c, d) = history(10)
        val t = DipTuner.tune(c, d, end)
        assertEquals(30, t.samples)
        assertEquals(6.25, t.feltDipH!!, 1e-9)
        assertEquals(FeltBucket(6.0, 1.0, 10), t.buckets.first { it.fromH == 6.0 })
    }

    @Test fun flatRatingsGiveNoDip() {
        val (c, d) = history(10, dipRating = 4)
        val t = DipTuner.tune(c, d, end)
        assertEquals(30, t.samples)
        assertNull(t.feltDipH)
    }

    @Test fun tapsTenMinutesApartMergeAndThirtyOneDoNot() {
        val w = wakeOf(first)
        val merged = DipTuner.distinct(listOf(ci(w, 300, 2), ci(w, 310, 5)))
        assertEquals(listOf(5), merged.map { it.rating })
        assertEquals(2, DipTuner.distinct(listOf(ci(w, 300, 2), ci(w, 331, 5))).size)
        assertEquals(listOf(1, 3), DipTuner.distinct(listOf(ci(w, 500, 3), ci(w, 300, 2), ci(w, 310, 1))).map { it.rating })
    }

    @Test fun differentWakeTimesShareABucket() {
        val d1 = first; val d2 = first.plusDays(1)
        val w1 = wakeOf(d1, 6); val w2 = wakeOf(d2, 8)
        val t = DipTuner.tune(listOf(ci(w1, 310, 2), ci(w2, 320, 4)), listOf(day(d1, w1), day(d2, w2)), end)
        assertEquals(listOf(FeltBucket(5.0, 3.0, 2)), t.buckets)
    }

    @Test fun noMainSleepOrMoreThan18HoursAfterWakeIsDropped() {
        val d1 = first; val d2 = first.plusDays(1)
        val w1 = wakeOf(d1)
        val napOnly = day(d2, null)
        val t = DipTuner.tune(listOf(ci(w1, 19 * 60, 3), EnergyCheckIn(wakeOf(d2).plusSeconds(3600), 3)), listOf(day(d1, w1), napOnly), end)
        assertTrue(t.buckets.toString(), t.buckets.isEmpty())
        // the day before's wake still covers the second one, 25 h on, so it is dropped as well
        assertEquals(0, t.samples)
    }

    @Test fun halfPastMidnightBelongsToThePreviousWake() {
        val w = wakeOf(first)
        val half = EnergyCheckIn(first.plusDays(1).atTime(0, 30).atZone(utc).toInstant(), 2)
        val t = DipTuner.tune(listOf(half), listOf(day(first, w), day(first.plusDays(1), wakeOf(first.plusDays(1)))), end)
        assertEquals(listOf(FeltBucket(17.5, 2.0, 1)), t.buckets)
    }

    @Test fun daylightSavingChangeDoesNotShiftTheBucket() {
        val london = ZoneId.of("Europe/London")
        val d = LocalDate.of(2026, 3, 29) // clocks go forward at 01:00 UTC
        val w = d.atTime(7, 0).atZone(london).toInstant()
        val noon = d.atTime(13, 0).atZone(london).toInstant()
        assertEquals(6, Duration.between(w, noon).toHours())
        val t = DipTuner.tune(listOf(EnergyCheckIn(noon, 2)), listOf(day(d, w)), end)
        assertEquals(listOf(FeltBucket(6.0, 2.0, 1)), t.buckets)
    }

    @Test fun checkInsAtOrAfterBeforeAreIgnored() {
        val (c, d) = history(10)
        val cutoff = c[3 * 4].at // the 13th check-in
        val t = DipTuner.tune(c, d, cutoff)
        assertEquals(12, t.samples)
        assertNotNull(t.feltDipH)
        assertEquals(12, t.buckets.sumOf { it.n })
    }
}
