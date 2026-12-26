package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class NightBuilderTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 10, 21)
    private fun at(h: Int, m: Int = 0): Instant = date.atTime(h, m).atZone(zone).toInstant()

    /** 22:51 now, bed 23:30, resting 61, table tennis 20:00 to 20:45 at 150 bpm (zone 3+), 12 mg left at bed. */
    private fun model(mg: Double = 12.0, bpm: Int? = 68, ttEnd: Instant = at(20, 45), hardHr: Int = 150): DayModel {
        val tt = ActivitySession("tt", Activity.TABLE_TENNIS, at(20), ttEnd, Source.ELIO, 200)
        val hr = buildList {
            var t = tt.start
            while (t < ttEnd) { add(HrSample(t, hardHr)); t = t.plusSeconds(20) }
            if (bpm != null) add(HrSample(at(22, 50), bpm))
        }
        val snap = DaySnapshot(date, zone, at(22, 51), Profile(30, true, 75.0), emptyList(),
            listOf(NightSignals(date, 58.0, 61.0, 14.0, 96.0, 440)), hr, listOf(tt), emptyList(), emptyList(),
            emptyList(), null, null, at(6, 58))
        return DayModel(snap, emptyList(), null, 7.75, 0.0, RecoveryRead(emptySet(), Level.NORMAL, 1.0, null),
            HrParams(54.0, 190.0, true), 900, false, listOf(tt), 200, at(6, 40), at(23, 30), emptyList(), emptyList(),
            null, mg, DayPlan(Directive.PUSH, 700, emptyList(), emptyList()), 20)
    }

    @Test fun windDownChecksStory() {
        val w = TodayBuilder.windDown(model())
        assertEquals(22 * 60 + 51, w.clockMin)
        assertEquals(listOf(
            ReadyCheckUi("Caffeine at bedtime", "~12 mg · sleep-safe is under 40", "Clear", true),
            ReadyCheckUi("Heart rate", "68 bpm · 7 above resting. Breathing brings it down", "Settling", false),
            ReadyCheckUi("Last hard effort", "Table tennis ended 20:45, 2h 45 before bed", "Clear", true),
        ), w.checks)
    }

    @Test fun thresholds() {
        val c = TodayBuilder.readyChecks(model(mg = 40.0, bpm = 67))
        assertEquals("High", c[0].state); assertEquals("~40 mg at 23:30 · above the 40 mg sleep-safe line", c[0].detail)
        assertEquals("Settled", c[1].state); assertEquals("67 bpm now · resting is 61", c[1].detail)
        assertEquals("Clear", TodayBuilder.readyChecks(model(mg = 39.0))[0].state)
        // ended 1h 59 before bed is not clear yet; exactly 2h is
        assertFalse(TodayBuilder.readyChecks(model(ttEnd = at(21, 31)))[2].ok)
        assertTrue(TodayBuilder.readyChecks(model(ttEnd = at(21, 30)))[2].ok)
        // no reading, no heart rate check
        assertEquals(2, TodayBuilder.readyChecks(model(bpm = null)).size)
    }

    @Test fun meditationBars() {
        val start = at(10)
        val hr = (0 until 600 step 5).map { HrSample(start.plusSeconds(it.toLong()), 72 - it / 60) }
        assertEquals(30, WeekBuilder.meditationBars(hr, start, 600).size)
        assertEquals(15, WeekBuilder.meditationBars(hr, start, 300).size)
        assertTrue(WeekBuilder.meditationBars(emptyList(), start, 600).isEmpty())
        val s = WeekBuilder.meditation(600, 0, 72, 63, hrBars = WeekBuilder.meditationBars(hr, start, 600), restingBpm = 61)
        assertEquals(30, s.hrBars.size); assertEquals(61, s.restingBpm)
    }

    @Test fun afterOutcome() {
        assertEquals(AfterOutcome.ON_PLAN, WeekBuilder.afterOutcome(true, 264, 280))
        assertEquals(AfterOutcome.OVER_PLAN, WeekBuilder.afterOutcome(true, 310, 280))
        assertEquals(AfterOutcome.NO_HR, WeekBuilder.afterOutcome(false, 264, 280))
        assertEquals(AfterOutcome.EASY, WeekBuilder.afterOutcome(true, 100, 280))
    }

    @Test fun afterHelpers() {
        val trace = listOf(TracePoint(10, 100), TracePoint(30, null), TracePoint(50, null), TracePoint(70, 110))
        assertEquals("Strap gap \u00b7 40 s", WeekBuilder.gapLabel(trace))
        assertEquals("Strap gap \u00b7 2 min", WeekBuilder.gapLabel(listOf(TracePoint(10, 1), TracePoint(40, null), TracePoint(70, null), TracePoint(100, null), TracePoint(130, null), TracePoint(160, 1))))
        assertNull(WeekBuilder.gapLabel(listOf(TracePoint(10, 100), TracePoint(30, null))))
        assertEquals(2..4, WeekBuilder.targetZones(Activity.TABLE_TENNIS)); assertEquals(2..2, WeekBuilder.targetZones(Activity.RUN))
        assertEquals(1..2, WeekBuilder.targetZones(Activity.WALK)); assertNull(WeekBuilder.targetZones(Activity.BADMINTON))
        assertEquals(listOf("under 110", "110 to 125", "170+"),
            WeekBuilder.zoneRangeLabels(listOf(0..109, 110..125, 170..230)).let { listOf(it[0], it[1], it[2]) }.let { it })
        val m = WeekBuilder.meaning(listOf("a", "b", "c"))
        assertEquals(listOf(MeaningIcon.HEART, MeaningIcon.MOON, MeaningIcon.SUN), m.map { it.icon })
    }
}
