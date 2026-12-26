package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class DayModelFactoryTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 10, 22)

    private fun fixtureSnapshot(
        nights: Int = 14, sessions: List<ActivitySession> = emptyList(), hr: List<HrSample> = emptyList(), targetWake: LocalTime? = null, goalBed: LocalTime? = null, bedAt: LocalTime = LocalTime.of(23, 20),
    ): DaySnapshot {
        val recs = (0 until nights).map { i ->
            val d = date.minusDays(i.toLong())
            SleepRecord(d.minusDays(1).atTime(bedAt.hour, bedAt.minute).toInstant(zone), d.atTime(6, 40).toInstant(zone), 440)
        }
        return DaySnapshot(date, zone, date.atTime(15, 0).toInstant(zone), Profile(40, true, 70.0, targetWake = targetWake, goalBed = goalBed),
            recs, emptyList(), hr, sessions, emptyList(), emptyList(), emptyList(), null, null, null)
    }

    @Test fun storyDay() {
        val walk = ActivitySession("a", Activity.WALK, date.atTime(8, 0).toInstant(zone),
            date.atTime(9, 0).toInstant(zone), Source.ELIO, 60)
        val m = DayModelFactory.build(fixtureSnapshot(sessions = listOf(walk)))
        assertEquals(60, m.spentPts)
        assertEquals(m.budgetPts - 60, m.plan.leftPts)
        assertNotNull(m.lastNight)
        assertEquals(date.atTime(6, 40).toInstant(zone), m.wake)
        assertEquals(14, m.nightsAvailable)
        assertTrue(m.curve.isNotEmpty())
        assertTrue(m.lightsOut.isAfter(m.wake))
    }

    @Test fun loggedCoffeeAndSensitivityMoveLastCall() {
        val base = fixtureSnapshot()
        val plain = DayModelFactory.build(base)
        val oneCup = DayModelFactory.build(base.copy(doses = listOf(CaffeineDose(date.atTime(9, 0).toInstant(zone), 95.0))))
        assertTrue(oneCup.lastCall!!.isBefore(plain.lastCall!!))
        val sensitive = DayModelFactory.build(base.copy(profile = base.profile.copy(caffeineThresholdMg = 30)))
        val relaxed = DayModelFactory.build(base.copy(profile = base.profile.copy(caffeineThresholdMg = 50)))
        assertTrue(sensitive.lastCall!!.isBefore(plain.lastCall!!)); assertTrue(relaxed.lastCall!!.isAfter(plain.lastCall!!))
    }

    @Test fun noCoffeeCurveIsThereWithADoseAndEmptyWithout() {
        val base = fixtureSnapshot()
        val plain = DayModelFactory.build(base)
        assertTrue(plain.curveNoCaffeine.isEmpty())
        val cup = DayModelFactory.build(base.copy(doses = listOf(CaffeineDose(date.atTime(9, 0).toInstant(zone), 95.0))))
        // the same curve without coffee: it is the curve of a day with no doses, point for point
        assertEquals(plain.curve, cup.curveNoCaffeine)
        // identical before the cup, never above the curve, and lower while it works
        val gaps = cup.curve.zip(cup.curveNoCaffeine).map { (a, b) -> a.alertness - b.alertness }
        assertTrue(gaps.all { it >= 0.0 })
        assertTrue(gaps.max() > 0.2)
        assertEquals(0.0, gaps.first(), 1e-12)
    }

    @Test fun noCoffeeCurveIsEmptyWhenNoDoseReachesTheChart() {
        val base = fixtureSnapshot()
        // a cup from three days ago, and one logged after bed, change nothing on the chart
        val old = DayModelFactory.build(base.copy(doses = listOf(CaffeineDose(date.minusDays(3).atTime(9, 0).toInstant(zone), 200.0))))
        assertTrue(old.curveNoCaffeine.isEmpty())
        val late = DayModelFactory.build(base.copy(doses = listOf(CaffeineDose(old.lightsOut.plusSeconds(3600), 200.0))))
        assertTrue(late.curveNoCaffeine.isEmpty())
    }

    @Test fun noCoffeeCurveRunsPastBedLikeTheMainOne() {
        val base = fixtureSnapshot()
        val bed = DayModelFactory.build(base).lightsOut
        val up = base.copy(now = bed.plusSeconds(3 * 3600), doses = listOf(CaffeineDose(date.atTime(20, 0).toInstant(zone), 95.0)))
        val m = DayModelFactory.build(up)
        assertTrue(m.curve.last().at.isAfter(m.lightsOut))
        assertEquals(m.curve.map { it.at }, m.curveNoCaffeine.map { it.at })
    }

    @Test fun targetWakeDrivesModel() {
        val m = DayModelFactory.build(fixtureSnapshot(targetWake = LocalTime.of(6, 0)))
        assertEquals(LocalTime.of(6, 0), m.wakeTarget)
        assertEquals(date.atTime(22, 35).toInstant(zone), m.lightsOut)
        assertTrue(m.idealLightsOut!!.isBefore(m.lightsOut))
    }

    @Test fun noTargetLearned() {
        val m = DayModelFactory.build(fixtureSnapshot())
        assertEquals(LocalTime.of(6, 40), m.wakeTarget)
        assertNull(m.idealLightsOut)
    }

    @Test fun zeppSessionPtsFromHr() {
        val start = date.atTime(10, 0).toInstant(zone)
        val s = ActivitySession("z", Activity.RUN, start, start.plusSeconds(1800), Source.ZEPP, 0)
        val hr = (0..30).map { HrSample(start.plusSeconds(it * 60L), 150) }
        val m = DayModelFactory.build(fixtureSnapshot(sessions = listOf(s), hr = hr))
        assertTrue(m.sessions.single().pts > 0)
        assertEquals(m.sessions.single().pts, m.spentPts)
    }

    @Test fun noNightsUsesDefaults() {
        val m = DayModelFactory.build(fixtureSnapshot(nights = 0))
        assertNull(m.lastNight)
        assertNull(m.wake)
        assertTrue(m.curvePlanned)
        assertTrue(m.budgetEstimated)
        assertEquals(0, m.nightsAvailable)
        assertTrue(m.lightsOut.isBefore(date.plusDays(1).atTime(6, 45).toInstant(zone)))
        assertTrue(m.lightsOut.isAfter(date.atTime(18, 0).toInstant(zone)))
    }

    @Test fun plannedCurveWhenNoWake() {
        val m = DayModelFactory.build(fixtureSnapshot(nights = 0, targetWake = LocalTime.of(7, 0)))
        assertTrue(m.curve.isNotEmpty())
        assertEquals(date.atTime(7, 0).toInstant(zone), m.curve.first().at)
        assertTrue(m.curvePlanned)
        assertTrue(m.windows.isNotEmpty())
    }

    @Test fun realWakeNotPlanned() {
        assertFalse(DayModelFactory.build(fixtureSnapshot()).curvePlanned)
    }

    @Test fun effectiveWeight() {
        val s = fixtureSnapshot().copy(profile = Profile(40, true, 90.5))
        // the user's own reading beats Health Connect
        assertEquals(90.5, DayModelFactory.build(s.copy(hcWeightKg = 88.0)).weightKg, 1e-9)
        assertEquals(90.5, DayModelFactory.build(s).weightKg, 1e-9)
    }

    @Test fun effectiveHeight() {
        val s = fixtureSnapshot().copy(hcHeightCm = 181.0)
        assertEquals(180.0, DayModelFactory.build(s.copy(profile = Profile(40, true, 70.0, heightCm = 180.0))).heightCm!!, 1e-9)
        assertEquals(181.0, DayModelFactory.build(s).heightCm!!, 1e-9)
    }

    // ---- a night with no recorded sleep ----

    /** [fixtureSnapshot] with the main night of [date] itself removed: 14 nights ending on the days before it. */
    private fun noNightToday(
        missed: List<MissedNight> = listOf(MissedNight(date, 0, false)), extra: List<SleepRecord> = emptyList(), now: Instant = date.atTime(15, 0).toInstant(zone),
    ): DaySnapshot {
        val s = fixtureSnapshot()
        return s.copy(sleepRecords = s.sleepRecords.filter { it.end.atZone(zone).toLocalDate() != date } + extra, missedNights = missed, now = now)
    }

    private fun valueAt(m: DayModel, h: Int, min: Int = 0) =
        m.curve.minByOrNull { Math.abs(Duration.between(it.at, date.atTime(h, min).toInstant(zone)).toMinutes()) }!!.alertness

    @Test fun missedNightPlansFromTheUsualWakeWithPressureCarriedIn() {
        val m = DayModelFactory.build(noNightToday())
        assertTrue(m.sleepless)
        assertNull(m.lastNight); assertNull(m.wake)
        assertFalse(m.curvePlanned)
        assertEquals(0, m.missedNight!!.tstMin)
        // from the usual wake (06:40 here), in 15-minute steps up to bed
        assertEquals(date.atTime(6, 40).toInstant(zone), m.curve.first().at)
        assertFalse(m.curve.last().at.isAfter(m.lightsOut))
        assertTrue(m.windows.isNotEmpty())
        // the night owes its whole need, and none of it teaches the need or the wake
        assertTrue("debt ${m.debtH}", m.debtH > 6.0)
        assertEquals(13, m.nightsAvailable)
        assertEquals(LocalTime.of(6, 40), m.wakeTarget)
        // far less alert through the day than after a normal night's planned curve
        val rested = DayModelFactory.build(noNightToday(missed = emptyList()))
        assertTrue(rested.curvePlanned); assertFalse(rested.sleepless)
        assertTrue(valueAt(m, 11) < valueAt(rested, 11) - 3.0)
    }

    @Test fun missedNightHasNoWakeInertia() {
        val m = DayModelFactory.build(noNightToday())
        val inertia = AlertnessEngine.curve(
            m.curve.first().at, m.lightsOut, AlertnessEngine.sAtWake(m.sleepDays), 3.0, m.debtH, emptyList(), emptyList(), 70.0, zone,
        )
        // the same day with sleep inertia switched on starts lower
        assertTrue(m.curve.first().alertness > inertia.first().alertness + 2.0)
    }

    @Test fun enteredHoursCountAsThatNightsSleepInDebtAndPressure() {
        val awake = DayModelFactory.build(noNightToday())
        val slept = DayModelFactory.build(noNightToday(missed = listOf(MissedNight(date, 360, true))))
        assertTrue(slept.sleepless)
        assertEquals(360, slept.missedNight!!.tstMin)
        assertTrue(slept.debtH < awake.debtH - 3.0)
        assertTrue(valueAt(slept, 11) > valueAt(awake, 11))
    }

    @Test fun aRealMainNightBeatsTheMissedOne() {
        val s = fixtureSnapshot().copy(missedNights = listOf(MissedNight(date, 0, false)))
        val m = DayModelFactory.build(s)
        assertFalse(m.sleepless)
        assertNull(m.missedNight)
        assertNotNull(m.lastNight)
        assertEquals(DayModelFactory.build(fixtureSnapshot()).curve, m.curve)
    }

    @Test fun napsOfTheDayAreInTheCurveWithAndWithoutAMissedNight() {
        val nap = SleepRecord(date.atTime(13, 30).toInstant(zone), date.atTime(13, 50).toInstant(zone), 20)
        // no night recorded at all: the ordinary planned curve
        val plain = DayModelFactory.build(fixtureSnapshot(nights = 0))
        val planned = DayModelFactory.build(fixtureSnapshot(nights = 0).copy(sleepRecords = listOf(nap)))
        assertTrue(planned.curvePlanned)
        assertTrue(valueAt(planned, 14) != valueAt(plain, 14))
        // a missed night: the same
        val without = DayModelFactory.build(noNightToday())
        val with = DayModelFactory.build(noNightToday(extra = listOf(nap)))
        assertTrue(with.sleepless)
        assertEquals(listOf(nap), with.missedNight!!.naps)
        assertTrue(valueAt(with, 14) != valueAt(without, 14))
        // the nap also pays back some of the night's debt, which lifts the whole day a little
        assertTrue(with.debtH < without.debtH)
    }

    @Test fun curveRunsOnPastBedWhileYouStayUp() {
        val day = DayModelFactory.build(fixtureSnapshot())
        val late = DayModelFactory.build(fixtureSnapshot().copy(now = date.atTime(23, 50).toInstant(zone)))
        assertTrue(late.lightsOut.isBefore(date.atTime(23, 50).toInstant(zone)))
        // on to the first 15-minute step at or after now
        assertTrue(late.curve.last().at >= date.atTime(23, 50).toInstant(zone))
        assertTrue(late.curve.last().at < date.atTime(23, 50).plusMinutes(15).toInstant(zone))
        assertEquals(day.curve, late.curve.filter { !it.at.isAfter(late.lightsOut) })
        assertEquals(late.curve.filter { !it.at.isAfter(late.lightsOut) }, late.bedCurve)
        // everything about the day up to bed is as it was
        assertEquals(day.windows, late.windows)
        assertEquals(day.predictedDip, late.predictedDip)
        assertEquals(day.lastCall, late.lastCall)
        assertEquals(day.residualAtBedMg, late.residualAtBedMg, 1e-12)
        assertEquals(day.lightsOut, late.lightsOut)
    }

    @Test fun curveStopsAtBedBeforeBedAndRunsOnFromAPlannedWake() {
        val before = DayModelFactory.build(fixtureSnapshot())
        assertEquals(before.curve, before.bedCurve)
        assertFalse(before.curve.last().at.isAfter(before.lightsOut))
        val awake = DayModelFactory.build(noNightToday(now = date.atTime(23, 50).toInstant(zone)))
        assertTrue(awake.sleepless)
        assertTrue(awake.curve.last().at >= date.atTime(23, 50).toInstant(zone))
        assertFalse(awake.bedCurve.last().at.isAfter(awake.lightsOut))
        assertEquals(DayModelFactory.build(noNightToday()).windows, awake.windows)
    }

    @Test fun curvePastBedIsCappedForAnOldSnapshot() {
        val old = DayModelFactory.build(fixtureSnapshot().copy(now = date.plusDays(3).atTime(12, 0).toInstant(zone)))
        assertTrue(old.curve.last().at <= old.lightsOut.plus(Duration.ofHours(12)).plusSeconds(15 * 60))
    }

    private val params = HrParams(55.0, 185.0, true)
    private val walkStart = date.atTime(8, 0).toInstant(zone)
    private fun elio(activity: Activity = Activity.WALK, strapHr: Boolean? = false, end: Instant? = walkStart.plusSeconds(1800), pts: Int = 30) =
        ActivitySession("h", activity, walkStart, end, Source.ELIO, pts, strapHr = strapHr)
    private fun watchHr(bpm: Int = 110) = (0..30).map { HrSample(walkStart.plusSeconds(it * 60L), bpm) }

    @Test fun strapHrParamsAreTheModelsParams() {
        val snap = fixtureSnapshot(hr = watchHr(170))
        val nights = (0 until 3).map { NightSignals(date.minusDays(it.toLong()), null, 50.0 + it, null, null, 420) }
        assertEquals(DayModelFactory.build(snap.copy(nights = nights)).hr, DayModelFactory.hrParams(nights, snap.hrToday, snap.profile))
    }

    @Test fun straplessIsScoredFromWatchHr() {
        val s = elio()
        val r = DayModelFactory.rescoreStrapless(s, watchHr(), params)
        assertEquals(LoadEngine.sessionPts(watchHr(), params, Activity.WALK, 30), r.pts)
        assertNotEquals(s.pts, r.pts)
        assertEquals(false, r.strapHr)
        assertEquals(s.copy(pts = r.pts), r)
    }

    @Test fun rescoreOnlyUsesHrInsideTheSession() {
        val outside = listOf(HrSample(walkStart.minusSeconds(60), 160), HrSample(walkStart.plusSeconds(1801), 160))
        val s = elio()
        assertEquals(s, DayModelFactory.rescoreStrapless(s, outside, params))
        val mixed = DayModelFactory.rescoreStrapless(s, outside + watchHr(), params)
        assertEquals(DayModelFactory.rescoreStrapless(s, watchHr(), params), mixed)
    }

    @Test fun strapSessionIsNotRescored() {
        val s = elio(strapHr = true)
        assertSame(s, DayModelFactory.rescoreStrapless(s, watchHr(), params))
    }

    @Test fun legacySessionWithoutFlagIsNotRescored() {
        val s = elio(strapHr = null)
        assertSame(s, DayModelFactory.rescoreStrapless(s, watchHr(), params))
    }

    @Test fun meditationIsNotRescored() {
        val s = elio(Activity.MEDITATION, pts = 0)
        assertSame(s, DayModelFactory.rescoreStrapless(s, watchHr(), params))
    }

    @Test fun openSessionIsNotRescored() {
        val s = elio(end = null)
        assertSame(s, DayModelFactory.rescoreStrapless(s, watchHr(), params))
    }

    @Test fun noHrInsideKeepsFallbackPts() {
        val s = elio()
        assertSame(s, DayModelFactory.rescoreStrapless(s, emptyList(), params))
    }

    @Test fun otherAppSessionIsNotRescored() {
        val s = elio().copy(source = Source.ZEPP)
        assertSame(s, DayModelFactory.rescoreStrapless(s, watchHr(), params))
    }

    @Test fun goalSetsLightsOutWhateverTheHistory() {
        // usual bed 03:42 would hold the old rule near 02:57; the goal wins
        val m = DayModelFactory.build(fixtureSnapshot(targetWake = LocalTime.of(7, 30), goalBed = LocalTime.of(23, 30), bedAt = LocalTime.of(3, 42)))
        assertEquals(date.atTime(23, 30).toInstant(zone), m.lightsOut)
        assertNull(m.idealLightsOut)
    }

    @Test fun goalAfterMidnightIsOnTheWakeDate() {
        val m = DayModelFactory.build(fixtureSnapshot(targetWake = LocalTime.of(8, 0), goalBed = LocalTime.of(0, 30)))
        assertEquals(date.plusDays(1).atTime(0, 30).toInstant(zone), m.lightsOut)
    }

    @Test fun noGoalLeavesLightsOutAsBefore() {
        val base = fixtureSnapshot(targetWake = LocalTime.of(7, 30), bedAt = LocalTime.of(3, 42))
        val m = DayModelFactory.build(base)
        val days = SleepProcessor.days(base.sleepRecords, zone)
        val need = SleepProcessor.needHours(days)
        val expected = SleepProcessor.lightsOut(days, date.plusDays(1), zone, need, SleepProcessor.debtHours(days, need), LocalTime.of(7, 30))
        assertEquals(expected, m.lightsOut)
        assertNotNull(m.idealLightsOut)
    }

    @Test fun aHardYesterdayLowersTodayAndChangesThePlan() {
        fun build(yesterday: Int): DayModel {
            val pts = (1..28).associate { date.minusDays(it.toLong()) to if (it == 1) yesterday else 800 }
            return DayModelFactory.build(fixtureSnapshot().copy(dailyPts = LoadEngine.baseline(date, pts), ptsByDay = pts))
        }
        val usual = build(800)
        val after = build(1600)
        assertEquals(920, usual.budgetPts)
        assertEquals(0, usual.easePts)
        assertEquals(Directive.PUSH, usual.plan.directive)
        assertEquals(830, after.budgetPts)
        assertTrue(after.easePts > 0)
        assertEquals(Directive.STEADY_AFTER_HARD_DAY, after.plan.directive)
    }

    /** 30 nights at 440 min, except the ones [slept] names by how many nights ago they were (0 = last night). */
    private fun afterNights(slept: Map<Int, Int>, nights: Int = 30): DayModel {
        val base = fixtureSnapshot(nights = nights)
        val recs = base.sleepRecords.mapIndexed { ago, r -> r.copy(asleepMin = slept[ago] ?: r.asleepMin) }
        val signals = recs.mapIndexed { ago, r -> NightSignals(date.minusDays(ago.toLong()), 60.0, 55.0, 14.0, null, r.asleepMin) }.reversed()
        // quiet days lately, so none of them went over a budget the short nights had lowered
        val pts = (1..28).associate { date.minusDays(it.toLong()) to if (it <= 4) 300 else 800 }
        return DayModelFactory.build(base.copy(sleepRecords = recs, nights = signals, dailyPts = LoadEngine.baseline(date, pts), ptsByDay = pts))
    }

    @Test fun severalShortNightsChangeTheDay() {
        val rested = afterNights(emptyMap())
        val one = afterNights(mapOf(0 to 330))
        val four = afterNights(mapOf(0 to 330, 1 to 330, 2 to 330, 3 to 330))
        assertEquals(Directive.PUSH, rested.plan.directive)
        assertEquals(Directive.STEADY, one.plan.directive)
        assertEquals(Directive.EASY_AFTER_SHORT_NIGHTS, four.plan.directive)
        assertTrue("${four.budgetPts} < ${one.budgetPts}", four.budgetPts < one.budgetPts)
    }

    @Test fun oneGoodNightDoesNotClearShortNights() {
        val m = afterNights(mapOf(1 to 330, 2 to 330, 3 to 330))
        assertEquals(Directive.STEADY_AFTER_SHORT_NIGHTS, m.plan.directive)
        assertFalse(m.confident)
        assertEquals(Directive.PUSH, afterNights(mapOf(2 to 330, 3 to 330, 4 to 330)).plan.directive)
    }

    @Test fun shortNightsCountFromTwoWeeksOfNights() {
        assertEquals(Directive.EASY_AFTER_SHORT_NIGHTS, afterNights(mapOf(0 to 330, 1 to 330, 2 to 330), nights = 14).plan.directive)
    }
}
