package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class RecoveryEngineTest {
    private val start = LocalDate.of(2026, 8, 1)
    private val need = 450

    private fun night(i: Int, hrv: Double? = 58.0 + (if (i % 2 == 0) 4 else -4), rhr: Double? = 55.0, rr: Double? = 14.0, asleep: Int? = 450) =
        NightSignals(start.plusDays(i.toLong()), hrv, rhr, rr, null, asleep)

    /** Reads the last of [n]'s mornings, with each night's sleep taken from its [NightSignals.asleepMin]. */
    private fun read(n: List<NightSignals>, need: Int, edit: (List<SleepDay>) -> List<SleepDay> = { it }): RecoveryRead {
        val sleep = n.mapNotNull { s -> s.asleepMin?.let { SleepDay(s.date, rec(s.date, it), emptyList(), it, 3.0) } }
        return RecoveryEngine.read(n, need, edit(sleep), n.last().date)
    }

    private fun rec(date: LocalDate, min: Int, hour: Int = 0): SleepRecord {
        val at = date.atTime(hour, 0).toInstant(ZoneOffset.UTC)
        return SleepRecord(at, at.plusSeconds(min * 60L), min)
    }

    private fun base(n: Int) = List(n) { night(it) }

    private fun withLast(n: List<NightSignals>, vararg edits: (NightSignals) -> NightSignals): List<NightSignals> {
        val head = n.dropLast(edits.size)
        val tail = n.takeLast(edits.size).mapIndexed { i, x -> edits[i](x) }
        return head + tail
    }

    @Test fun learningUnder14() {
        val r = read(base(10), need)
        assertEquals(emptySet<Flag>(), r.flags)
        assertEquals(Level.NORMAL, r.level)
        assertEquals(1.0, r.multiplier, 1e-9)
        assertNull(r.hrvRange)
    }

    @Test fun missingNewestHrvAloneNeverLowersTheBudget() {
        // newest night has no HRV, no breathing and no resting heart; earlier nights are in range
        val n = withLast(base(30), { it }, { it }, { it }, { it }, { it }, { it },
            { it.copy(hrvMs = null, respRate = null, rhrBpm = null) })
        val r = read(n, need)
        assertEquals(emptySet<Flag>(), r.flags)
        assertEquals(Level.NORMAL, r.level)
        assertEquals(1.0, r.multiplier, 1e-9)
    }

    @Test fun lowWeekStillFlagsHrvLowWhenNewestNightHasNoReading() {
        // the only way HRV_LOW fires with tonight's reading missing: the week's mean sits under the range
        val low = { x: NightSignals -> x.copy(hrvMs = 50.0) }
        val n = withLast(base(30), low, low, low, low, low, low, { it.copy(hrvMs = null) })
        val r = read(n, need)
        assertEquals(setOf(Flag.HRV_LOW), r.flags)
    }

    @Test fun hrvLowFlagsLighter() {
        val n = withLast(base(30), { it.copy(hrvMs = 45.0) }, { it.copy(hrvMs = 45.0) }, { it.copy(hrvMs = 45.0) })
        val r = read(n, need)
        assertEquals(setOf(Flag.HRV_LOW), r.flags)
        assertEquals(Level.LIGHTER, r.level)
        assertEquals(0.9, r.multiplier, 1e-9)
        assertNotNull(r.hrvRange)
    }

    @Test fun normalNightNoFlags() {
        val r = read(base(30), need)
        assertTrue(r.flags.isEmpty())
        assertEquals(1.0, r.multiplier, 1e-9)
        assertEquals(Level.NORMAL, r.level)
    }

    @Test fun hrvRangeNeeds14Nights() {
        assertNotNull(read(base(14), need).hrvRange)
        assertNull(read(base(13), need).hrvRange)
        val r = read(base(30), need)
        val range = r.hrvRange!!
        assertTrue(range.start < 58.0 && range.endInclusive > 58.0)
    }

    @Test fun rhrTwoNightsPlus5() {
        val n = withLast(base(30), { it.copy(rhrBpm = 60.0) }, { it.copy(rhrBpm = 60.0) })
        assertEquals(setOf(Flag.RHR_HIGH), read(n, need).flags)
        val one = withLast(base(30), { it }, { it.copy(rhrBpm = 60.0) })
        assertFalse(Flag.RHR_HIGH in read(one, need).flags)
        val four = withLast(base(30), { it }, { it.copy(rhrBpm = 59.0) }, { it.copy(rhrBpm = 59.0) })
        assertFalse(Flag.RHR_HIGH in read(four, need).flags)
        val threeNights = withLast(base(30), { it.copy(rhrBpm = 58.0) }, { it.copy(rhrBpm = 58.0) }, { it.copy(rhrBpm = 58.0) })
        assertTrue(Flag.RHR_HIGH in read(threeNights, need).flags)
    }

    @Test fun rrFlag() {
        val n = withLast(base(30), { it.copy(respRate = 15.0) }, { it.copy(respRate = 15.2) })
        assertEquals(setOf(Flag.RR_HIGH), read(n, need).flags)
        val one = withLast(base(30), { it }, { it.copy(respRate = 15.5) })
        assertTrue(read(one, need).flags.isEmpty())
        // not counted in the 14-27 night tier
        val short = withLast(base(20), { it.copy(respRate = 15.0) }, { it.copy(respRate = 15.2) })
        assertTrue(read(short, need).flags.isEmpty())
    }

    @Test fun shortSleepFlag() {
        val at = withLast(base(30), { it.copy(asleepMin = 390) })
        assertTrue(read(at, need).flags.isEmpty())
        val under = withLast(base(30), { it.copy(asleepMin = 389) })
        val r = read(under, need)
        assertEquals(setOf(Flag.SHORT_SLEEP), r.flags)
    }

    @Test fun floor07() {
        val n = withLast(
            base(30),
            { it.copy(hrvMs = 40.0, rhrBpm = 61.0, respRate = 15.5) },
            { it.copy(hrvMs = 40.0, rhrBpm = 61.0, respRate = 15.5, asleepMin = 300) },
        )
        val r = read(n, need)
        assertEquals(setOf(Flag.HRV_LOW, Flag.RHR_HIGH, Flag.RR_HIGH, Flag.SHORT_SLEEP), r.flags)
        assertEquals(0.7, r.multiplier, 1e-9)
        assertEquals(Level.LIGHTER_PLUS, r.level)
    }

    @Test fun midTierFloorsAt09() {
        val n = withLast(base(20), { it.copy(hrvMs = 40.0, rhrBpm = 61.0) }, { it.copy(hrvMs = 40.0, rhrBpm = 61.0) }, { it.copy(hrvMs = 40.0, rhrBpm = 61.0) })
        val r = read(n, need)
        assertEquals(setOf(Flag.HRV_LOW, Flag.RHR_HIGH), r.flags)
        assertEquals(0.9, r.multiplier, 1e-9)
        assertEquals(Level.LIGHTER_PLUS, r.level)
    }

    @Test fun nullSignalsIgnored() {
        val n = base(30).map { it.copy(hrvMs = null, rhrBpm = null, respRate = null) }
        val r = read(n, need)
        assertTrue(r.flags.isEmpty())
        assertEquals(1.0, r.multiplier, 1e-9)
        assertNull(r.hrvRange)
        val nullSleep = withLast(base(30), { it.copy(asleepMin = null) })
        assertTrue(read(nullSleep, need).flags.isEmpty())
    }

    /** [n] nights with the last ones sleeping [asleep] minutes, oldest first. */
    private fun ending(vararg asleep: Int?, n: Int = 30) =
        withLast(base(n), *asleep.map { a -> { x: NightSignals -> x.copy(asleepMin = a) } }.toTypedArray())

    @Test fun shortNightsNeedsThreeOfTheLastFour() {
        fun flags(vararg asleep: Int?) = read(ending(*asleep), need).flags
        assertEquals(setOf(Flag.SHORT_SLEEP), flags(300, 450, 450, 300))
        assertEquals(setOf(Flag.SHORT_SLEEP, Flag.SHORT_NIGHTS), flags(450, 300, 300, 300))
        // one good night after three short ones is not enough, two are
        assertEquals(setOf(Flag.SHORT_NIGHTS), flags(300, 300, 300, 450))
        assertTrue(flags(300, 300, 300, 450, 450).isEmpty())
        // exactly an hour under is not short
        assertTrue(flags(390, 390, 390, 390).isEmpty())
        // three short nights before one that has not synced yet
        assertEquals(setOf(Flag.SHORT_NIGHTS), flags(300, 300, 300, null))
    }

    @Test fun shortNightsCutMoreThanOneShortNight() {
        val one = read(ending(300), need)
        val run = read(ending(300, 300, 300, 300), need)
        assertEquals(0.9, one.multiplier, 1e-9)
        assertEquals(0, one.shortNights)
        assertEquals(0.8, run.multiplier, 1e-9)
        assertEquals(Level.LIGHTER_PLUS, run.level)
        assertEquals(4, run.shortNights)
    }

    @Test fun sleepFlagsStartAtTwoWeeks() {
        val r = read(ending(300, 300, 300, n = 14), need)
        assertEquals(setOf(Flag.SHORT_SLEEP, Flag.SHORT_NIGHTS), r.flags)
        assertEquals(0.9, r.multiplier, 1e-9)
        assertTrue(read(ending(300, 300, 300, n = 13), need).flags.isEmpty())
    }

    @Test fun napsPayBackAndAwakeNightsCount() {
        val n = ending(330, 330, 330)
        val napped = read(n, need) { days -> days.map { it.copy(naps = listOf(rec(it.date, 90, hour = 14))) } }
        assertFalse(Flag.SHORT_NIGHTS in napped.flags)
        // awake last night after two short ones: no recorded sleep, but three short nights
        val awake = read(ending(300, 300, null), need) { it + SleepDay(start.plusDays(29), null, emptyList(), 0, 3.0, missed = true) }
        assertEquals(setOf(Flag.SHORT_SLEEP, Flag.SHORT_NIGHTS), awake.flags)
    }
}
