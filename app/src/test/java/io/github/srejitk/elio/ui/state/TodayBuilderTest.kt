package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.MissedNight
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class TodayBuilderTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 10, 21)
    private fun at(h: Int, m: Int = 0): Instant = date.atTime(h, m).atZone(zone).toInstant()
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    private val night = SleepDay(date, SleepRecord(at(0).minusSeconds(40 * 60), at(6, 40), 440), emptyList(), 440, 3.0)

    private fun model(
        now: Instant = at(10, 40),
        lastNight: SleepDay? = night,
        nights: Int = 20,
        spent: Int = 60,
        sessions: List<ActivitySession> = listOf(ActivitySession("w1", Activity.WALK, at(7, 30), at(7, 50), Source.ZEPP, 60)),
        wake: Instant? = at(6, 40),
        estimated: Boolean = false,
        doses: List<CaffeineDose> = listOf(CaffeineDose(at(8, 20), 95.0)),
        checkIns: List<EnergyCheckIn> = emptyList(),
        roomFor: List<RoomOption> = listOf(RoomOption(Activity.TABLE_TENNIS, 75), RoomOption(Activity.RUN, 95)),
        actions: List<TimedAction> = emptyList(),
        recovery: RecoveryRead = RecoveryRead(emptySet(), Level.NORMAL, 1.0, null),
        water: List<io.github.srejitk.elio.data.WaterEntry> = emptyList(),
        profile: Profile = Profile(30, true, 75.0),
        sleepDays: List<SleepDay> = emptyList(),
        missedNights: List<MissedNight> = emptyList(),
        sleepless: Boolean = false,
        /** The curve has 30-minute points from 06:40 to 22:40 (32); more run on past the 22:45 bed. */
        curvePoints: Int = 32,
        noCaffeine: List<CurvePoint> = emptyList(),
    ): DayModel {
        val snap = DaySnapshot(date, zone, now, profile, emptyList(),
            listOf(NightSignals(date, 58.0, 54.0, 14.0, 96.0, 440)), emptyList(), sessions, emptyList(), doses,
            checkIns, null, null, at(6, 58), water = water, missedNights = missedNights)
        val curve = (0..curvePoints).map { i ->
            val inst = at(6, 40).plusSeconds(i * 30 * 60L)
            CurvePoint(inst, 50.0 + 40.0 * Math.sin(i / 5.0))
        }
        val windows = listOf(
            Window(WindowKind.WARMING_UP, t(6, 40), t(9)), Window(WindowKind.SHARP, t(9), t(11, 30)),
            Window(WindowKind.DIP, t(12, 30), t(14, 30)), Window(WindowKind.SECOND_WIND, t(16), t(19, 30)),
            Window(WindowKind.WIND_DOWN, t(21, 45), t(22, 45)))
        return DayModel(snap, sleepDays, lastNight, 7.75, 0.4, recovery, HrParams(54.0, 190.0, true), 900, estimated,
            sessions, spent, wake, at(22, 45), curve, windows, at(14, 45), 33.0,
            DayPlan(Directive.PUSH, 900 - spent, roomFor, actions), nights, sleepless = sleepless, curveNoCaffeine = noCaffeine)
    }

    /** [m] with a no-coffee curve that sits [lifts] below the curve, from point [from] on (30-minute points from 06:40). */
    private fun withLift(m: DayModel, lifts: List<Double>, from: Int) = m.copy(
        curveNoCaffeine = m.curve.mapIndexed { i, p -> CurvePoint(p.at, p.alertness - (if (i >= from) lifts.getOrElse(i - from) { 0.0 } else 0.0)) },
    )

    /** A cup at 14:00: lift 0 at 14:10, peak 4 at 15:10, back under a quarter of it (0.5 < 1.0) at 17:10. */
    private val cupLifts = listOf(0.0, 2.0, 4.0, 3.0, 2.0, 1.0, 0.5, 0.0)
    private fun coffeeDay(doses: List<CaffeineDose> = listOf(CaffeineDose(at(14), 95.0)), lifts: List<Double> = cupLifts) =
        withLift(model(doses = doses), lifts, from = 15)

    private fun missedDay(min: Int = 0) = SleepDay(date, null, emptyList(), min, 3.0, missed = true)

    /** A day with no recorded night: the usual wake plans the curve, and [min] is what Elio counts for the night. */
    private fun sleeplessModel(now: Instant = at(10, 40), min: Int = 0, confirmed: Boolean = false, curvePoints: Int = 32) =
        model(now = now, lastNight = null, wake = null, sleepDays = listOf(missedDay(min)),
            missedNights = listOf(MissedNight(date, min, confirmed)), sleepless = true, curvePoints = curvePoints)

    // ---- without coffee ----

    @Test fun stripHasNoBaselineWithoutANoCoffeeCurve() {
        assertTrue(TodayBuilder.strip(model()).baseline.isEmpty())
        assertEquals("", TodayBuilder.coffeeLine(model()))
        assertEquals("", TodayBuilder.energy(model()).coffeeLine)
    }

    @Test fun stripMapsTheNoCoffeeCurveOntoTheSameXSteps() {
        val m = coffeeDay()
        val s = TodayBuilder.strip(m)
        assertEquals(s.curve.size, s.baseline.size)
        assertEquals(s.curve.map { it.first }, s.baseline.map { it.first })
        // never above the curve, and below it while the coffee works
        assertTrue(s.curve.zip(s.baseline).all { (a, b) -> b.second <= a.second + 1e-6f })
        assertTrue(s.curve[17].second > s.baseline[17].second)
        assertEquals(s.curve[3].second, s.baseline[3].second, 1e-6f)
    }

    @Test fun stripScaleCoversBothCurvesSoNeitherClips() {
        // pull the no-coffee line 5 units under the day's lowest point: the scale must grow to hold it
        val m0 = model()
        val low = m0.curve.indexOfFirst { it.alertness == m0.curve.minOf { p -> p.alertness } }
        val m = m0.copy(curveNoCaffeine = m0.curve.mapIndexed { i, p -> CurvePoint(p.at, if (i == low) p.alertness - 5.0 else p.alertness) })
        val s = TodayBuilder.strip(m)
        val lo = m.curveNoCaffeine.minOf { it.alertness }
        val hi = m.curve.maxOf { it.alertness }
        assertEquals(m.curve.minOf { it.alertness } - 5.0, lo, 1e-9)
        assertEquals(0f, s.baseline[low].second, 1e-6f)
        assertEquals(1f, s.curve.maxOf { it.second }, 1e-6f)
        // y = (alertness - lo) / (hi - lo) on both lines, with one lo and hi
        m.curve.forEachIndexed { i, p ->
            assertEquals(((p.alertness - lo) / (hi - lo)).toFloat(), s.curve[i].second, 1e-5f)
            assertEquals(((m.curveNoCaffeine[i].alertness - lo) / (hi - lo)).toFloat(), s.baseline[i].second, 1e-5f)
        }
        // and without a baseline the curve is scaled over itself as before
        assertEquals(0f, TodayBuilder.strip(m0).curve.minOf { it.second }, 1e-6f)
    }

    @Test fun coffeeLineSaysWhenTheLatestCoffeeLiftsMostAndFades() {
        val line = TodayBuilder.coffeeLine(coffeeDay())
        // peak at 15:10 and below a quarter of it at 17:10, each to the nearest quarter hour
        assertEquals("Coffee at 14:00 lifts you most around 15:15 and fades by about 17:15.", line)
        assertEquals(line, TodayBuilder.energy(coffeeDay()).coffeeLine)
    }

    @Test fun coffeeLineWaitsForTheLiftToFallUnderAQuarterOfItsPeak() {
        // 1.0 is exactly a quarter of 4: not yet faded; 0.9 is
        val atQuarter = TodayBuilder.coffeeLine(coffeeDay(lifts = listOf(0.0, 2.0, 4.0, 3.0, 2.0, 1.0, 1.0, 0.9, 0.0)))
        assertTrue(atQuarter, atQuarter.endsWith("fades by about 17:45."))
    }

    @Test fun coffeeLineWithSeveralDosesDescribesTheLatest() {
        val line = TodayBuilder.coffeeLine(coffeeDay(doses = listOf(CaffeineDose(at(8, 20), 95.0), CaffeineDose(at(14), 95.0))))
        assertEquals("Coffee at 14:00 lifts you most around 15:15 and fades by about 17:15.", line)
    }

    @Test fun coffeeLineLeavesOutTheFadeWhenTheLiftOutlastsTheDay() {
        // still at its peak when the curve ends at 22:40
        val line = TodayBuilder.coffeeLine(coffeeDay(lifts = List(30) { 4.0 }))
        assertEquals("Coffee at 14:00 lifts you most around 14:15.", line)
    }

    @Test fun coffeeLineIsEmptyForATinyLiftOrNoDoseOnTheChart() {
        assertEquals("", TodayBuilder.coffeeLine(coffeeDay(lifts = listOf(0.01, 0.02, 0.01))))
        // a baseline with no dose on the chart: the dose is from long before the chart starts
        val old = withLift(model(doses = listOf(CaffeineDose(at(0).minusSeconds(20 * 3600), 95.0))), cupLifts, 15)
        assertEquals("", TodayBuilder.coffeeLine(old))
    }

    @Test fun curveEndingAtBedHasNoLateMark() {
        val strip = TodayBuilder.strip(model(now = at(10, 40)))
        assertNull(strip.lateFromX)
        assertEquals("Dip from 12:30. Last call 14:45.", strip.footer)
    }

    @Test fun curveRunningPastBedIsMarkedFromBed() {
        // 36 half-hours from 06:40 reach 00:40; it is 23:50 and bed (22:45) has passed
        val strip = TodayBuilder.strip(model(now = at(23, 50), curvePoints = 36))
        assertEquals(strip.bedX, strip.lateFromX)
        assertTrue(strip.curve.any { it.first > strip.lateFromX!! })
        assertTrue(strip.curve.all { it.first in 0f..1f })
        assertEquals(1f, strip.curve.last().first, 1e-6f)
        assertTrue(strip.nowX!! < 1f && strip.nowX!! > strip.bedX!!)
        // the footer still says bed has passed
        assertEquals("Bed by 22:45 has passed.", strip.footer)
        // the windows are the ones up to bed, and the strip's scale covers the whole curve
        assertEquals(model(now = at(23, 50)).windows.size, strip.windows.size)
        assertEquals(6 * 60 + 40, strip.startMin)
        assertEquals(18 * 60, strip.spanMin)
    }

    @Test fun sleeplessFooterSaysWhyTheForecastIsFromAUsualWake() {
        val strip = TodayBuilder.strip(sleeplessModel())
        assertEquals("Dip from 12:30. Last call 14:45. No sleep recorded last night.", strip.footer)
        assertFalse(strip.footer.contains("Forecast from"))
        // sleep the user entered is said differently
        assertTrue(TodayBuilder.strip(sleeplessModel(min = 180, confirmed = true)).footer.endsWith("Forecast from the sleep you entered."))
    }

    @Test fun sleepCheckAsksWhileTheGuessIsUnconfirmed() {
        val asked = TodayBuilder.today(sleeplessModel(), false).sleepCheck
        assertEquals(SleepCheckUi("No sleep recorded last night", "Elio is treating it as a night awake."), asked)
        assertNull(TodayBuilder.today(sleeplessModel(confirmed = true), false).sleepCheck)
        assertNull(TodayBuilder.today(sleeplessModel(min = 150, confirmed = true), false).sleepCheck)
        assertNull(TodayBuilder.today(sleeplessModel(), true).sleepCheck)
        // a real night: nothing to ask, even with a stored guess
        assertNull(TodayBuilder.today(model(missedNights = listOf(MissedNight(date, 0, false))), false).sleepCheck)
        assertNull(TodayBuilder.today(model(), false).sleepCheck)
    }

    @Test fun aNightWithNoSleepIsKnownNotStillSyncing() {
        // by 10:00 an unknown night means "still syncing"; a counted one does not
        assertEquals(TodayMode.NOT_SYNCED, TodayBuilder.today(model(lastNight = null, wake = null), false).mode)
        val st = TodayBuilder.today(sleeplessModel(), false)
        assertEquals(TodayMode.NORMAL, st.mode)
        assertEquals("Wednesday 21 Oct · no sleep recorded", st.dateLine)
        assertEquals("Wednesday 21 Oct · slept 3h 00", TodayBuilder.today(sleeplessModel(min = 180, confirmed = true), false).dateLine)
    }

    @Test fun whySaysWhatSleepIsCounted() {
        fun sleepRow(m: DayModel) = TodayBuilder.why(m).contributors.first { it.title == "Sleep" }.value
        assertEquals("No sleep recorded last night", sleepRow(sleeplessModel()))
        assertEquals("2h 30, entered by you", sleepRow(sleeplessModel(min = 150, confirmed = true)))
    }

    @Test fun rapidCheckInsCountOnce() {
        val taps = listOf(at(19, 0), at(19, 1), at(19, 2), at(19, 3), at(19, 4), at(19, 5)).map { EnergyCheckIn(it, 3) }
        assertEquals(1, TodayBuilder.distinctCheckIns(taps))
        assertEquals(3, TodayBuilder.distinctCheckIns(listOf(at(9), at(13), at(13, 10), at(19)).map { EnergyCheckIn(it, 3) }))
        assertEquals(0, TodayBuilder.distinctCheckIns(emptyList()))
    }

    private fun w(h: Int, ml: Int) = io.github.srejitk.elio.data.WaterEntry(at(h), ml)

    @Test fun waterStartsAtZeroWithUsualGoal() {
        // 75 kg at 32 ml/kg is 2400 ml
        val water = TodayBuilder.today(model(now = at(7)), false).water!!
        assertEquals(0, water.totalMl); assertEquals(2400, water.goalMl)
        assertEquals("0 of 2,400 ml", water.line); assertEquals(0f, water.progress, 0f)
        assertEquals("2,400 ml to go.", water.hint)
    }

    @Test fun waterSumsLoggedAndCountsToGoal() {
        val water = TodayBuilder.today(model(now = at(11), water = listOf(w(8, 500), w(9, 250))), false).water!!
        assertEquals(750, water.totalMl); assertEquals("750 of 2,400 ml", water.line)
        assertEquals(750f / 2400f, water.progress, 0.001f)
    }

    @Test fun waterListsTodaysDrinksNewestFirst() {
        val water = TodayBuilder.today(model(now = at(11), water = listOf(w(8, 500), w(9, 250))), false).water!!
        assertEquals(listOf(250, 500), water.entries.map { it.ml })
        assertEquals(listOf(at(9).toEpochMilli(), at(8).toEpochMilli()), water.entries.map { it.atMs })
    }

    @Test fun waterBehindPaceSaysSo() {
        // wake 06:40, pace ends 19:45 (bed 22:45 less 3 h): by 15:00 about 1,500 ml is due
        val behind = TodayBuilder.today(model(now = at(15), water = listOf(w(8, 250))), false).water!!
        assertEquals("A glass now gets you back on pace.", behind.hint)
        val onPace = TodayBuilder.today(model(now = at(15), water = listOf(w(8, 1500))), false).water!!
        assertEquals("900 ml to go.", onPace.hint)
    }

    @Test fun waterGoalReachedAndOwnGoalWins() {
        val done = TodayBuilder.today(model(water = listOf(w(8, 1000), w(9, 1000)), profile = Profile(30, true, 75.0, waterGoalMl = 2000)), false).water!!
        assertEquals(2000, done.goalMl); assertEquals(1f, done.progress, 0f)
        assertEquals("Goal reached. Well done.", done.hint)
    }

    @Test fun waterHiddenWhileLoading() {
        assertNull(TodayBuilder.today(model(), true).water)
    }

    @Test fun roomForSentence() {
        assertEquals("Room for 1h 15 of table tennis or 1h 35 of running", TodayBuilder.today(model(), false).roomFor)
    }

    @Test fun dateLine() {
        assertEquals("Wednesday 21 Oct · slept 7h 20", TodayBuilder.today(model(), false).dateLine)
    }

    @Test fun modeFirstWeek() {
        assertEquals(TodayMode.FIRST_WEEK, TodayBuilder.today(model(nights = 6), false).mode)
        assertEquals(6, TodayBuilder.today(model(nights = 6), false).nightsLearned)
        assertEquals(TodayMode.NORMAL, TodayBuilder.today(model(nights = 7), false).mode)
    }

    @Test fun modeNotSynced() {
        assertEquals(TodayMode.NOT_SYNCED, TodayBuilder.today(model(lastNight = null), false).mode)
        assertEquals(TodayMode.NORMAL, TodayBuilder.today(model(lastNight = null, now = at(9, 30)), false).mode)
        assertEquals(TodayMode.LOADING, TodayBuilder.today(model(), true).mode)
    }

    @Test fun stripXInRange() {
        // wake after window/dose times and a dose before wake must all clamp into 0..1
        val m = model(wake = at(9), doses = listOf(CaffeineDose(at(5), 95.0), CaffeineDose(at(8, 20), 95.0)))
        val s = TodayBuilder.strip(m)
        val xs = s.curve.map { it.first } + s.curve.map { it.second } + s.coffeeXs +
            s.windows.flatMap { listOf(it.startX, it.endX) } + listOfNotNull(s.nowX, s.lastCallX, s.bedX)
        assertTrue(xs.isNotEmpty())
        assertTrue(xs.all { it in 0f..1f })
        assertEquals(0f, TodayBuilder.strip(model(wake = null)).windows.first().startX, 0.01f)
    }

    @Test fun oldDoseGetsNoMarkerButStillCountsTowardCaffeine() {
        val old = at(9, 8).minusSeconds(86_400) // 21 h before wake: beyond the look-back
        val with = model(doses = listOf(CaffeineDose(old, 95.0), CaffeineDose(at(8, 20), 95.0)))
        val without = model(doses = listOf(CaffeineDose(at(8, 20), 95.0)))
        assertEquals(1, TodayBuilder.strip(with).coffeeXs.size)
        assertEquals(100f / 965f, TodayBuilder.strip(with).coffeeXs.single(), 0.001f)
        assertEquals(400, TodayBuilder.strip(with).startMin) // wake 06:40
        // the entries list agrees with the markers
        assertEquals(1, TodayBuilder.energy(with).loggedToday.size)
        assertNotEquals(TodayBuilder.energy(without).caffeine, TodayBuilder.energy(with).caffeine)
    }

    @Test fun lateNightDoseFromYesterdayShowsAtItsRealTime() {
        val late = at(23, 30).minusSeconds(86_400)
        val m = model(doses = listOf(CaffeineDose(late, 95.0), CaffeineDose(at(8, 20), 95.0)))
        val s = TodayBuilder.strip(m)
        // the chart starts at 23:00 yesterday and runs to 22:45 bed: 23 h 45 min
        assertEquals(23 * 60, s.startMin)
        assertEquals(1425, s.spanMin)
        assertEquals(2, s.coffeeXs.size)
        assertEquals(30f / 1425f, s.coffeeXs[0], 0.001f)
        assertTrue(s.coffeeXs[0] > 0f)
        assertEquals((9 * 60 + 20f) / 1425f, s.coffeeXs[1], 0.001f)
        // the caffeine band starts there too, with the dose still in the body, decaying
        val c = TodayBuilder.energy(m).caffeine
        assertEquals(0f, c.first().mg, 0.01f)
        assertTrue(c.drop(1).first { it.x >= 0.1f }.mg > c.first { it.x >= 0.35f }.mg) // decaying overnight
        assertTrue(c.first { it.x >= 0.35f }.mg > 0f)
        assertTrue(c.all { it.x in 0f..1f })
        // "Logged today" stays today-only
        assertEquals(1, TodayBuilder.energy(m).loggedToday.size)
    }

    @Test fun doseBetweenMidnightAndWakeIsNotPinnedToWake() {
        val m = model(doses = listOf(CaffeineDose(at(1, 15), 95.0)))
        val s = TodayBuilder.strip(m)
        assertEquals(60, s.startMin)
        assertEquals(15f / (21 * 60 + 45f), s.coffeeXs.single(), 0.001f)
        assertTrue((s.curve.first().first) > 0f)
    }

    @Test fun stripMappingAndTitle() {
        val s = TodayBuilder.strip(model())
        assertEquals("Sharp until 11:30", s.title)
        assertEquals(listOf("Warming up", "Sharp", "Dip", "Second wind", "Wind-down"), s.windows.map { it.label })
        // (08:20 - 06:40) / (22:45 - 06:40) = 100 / 965
        assertEquals(100f / 965f, s.coffeeXs.single(), 0.001f)
        assertEquals(1f, s.bedX!!, 0.001f)
        assertEquals("Dip from 12:30. Last call 14:45.", s.footer)
        assertEquals("Second wind from 16:00", TodayBuilder.strip(model(now = at(14, 40))).title.let {
            // 12:30-14:30 dip has ended at 14:40; next window is second wind
            it
        })
    }

    @Test fun reserveSegmentLast() {
        val st = TodayBuilder.today(model(), false)
        assertEquals(900, st.totalPts)
        assertEquals(840, st.leftPts)
        val segs = st.segments
        assertEquals(Segment(Activity.WALK, 60, false), segs.first())
        // 840 left: 70% (588) may be spent, the other 252 is reserve; the table-tennis room takes 563 of the 588
        assertEquals(listOf(Segment(Activity.WALK, 60, false), Segment(Activity.TABLE_TENNIS, 563, true), Segment(null, 25, true), Segment(null, 252, true)), segs)
        assertEquals(252, st.reservePts)
        assertEquals(840, segs.filter { it.planned }.sumOf { it.pts })
        assertEquals(listOf(Activity.TABLE_TENNIS, Activity.RUN, Activity.WALK, Activity.STRENGTH, Activity.BADMINTON, Activity.MEDITATION), st.quickStart)
        assertEquals(Tone.NORMAL, st.tone)
        assertEquals(Tone.ESTIMATED, TodayBuilder.today(model(estimated = true), false).tone)
        assertEquals("Walk", st.rows.first().title)
        assertTrue(st.rows.first().done)
    }

    @Test fun noPlannedRows() {
        val st = TodayBuilder.today(model(sessions = emptyList(), spent = 0), false)
        assertTrue(st.rows.isEmpty())
        assertEquals(900, st.segments.sumOf { it.pts })
        assertEquals(listOf(Activity.TABLE_TENNIS, null, null), st.segments.map { it.activity })
    }

    @Test fun nightHasOneUnspentSegmentAndNoReserve() {
        val st = TodayBuilder.today(model(now = at(21, 30), roomFor = emptyList()), false)
        assertEquals(0, st.reservePts)
        assertEquals(listOf(Segment(Activity.WALK, 60, false), Segment(null, 840, true)), st.segments)
        assertEquals("Wind down", st.ask?.line1)
    }

    @Test fun askIsTheRoomAtTheNextQuarterHour() {
        val st = TodayBuilder.today(model(), false)
        val ask = st.ask!!
        assertEquals(Activity.TABLE_TENNIS, ask.activity)
        assertEquals("Table tennis", ask.line1)
        assertEquals("10:45 \u00b7 1h 15", ask.line2)
        // the strip starts at 06:40 wake, so 10:45 is hour 10.75 on the clock
        assertEquals(10.75f, ask.atHour, 0.01f)
    }

    @Test fun windDownAskWhenTheRoomWouldRunIntoIt() {
        val st = TodayBuilder.today(model(now = at(20, 30), roomFor = listOf(RoomOption(Activity.TABLE_TENNIS, 120))), false)
        assertEquals("Wind down", st.ask?.line1)
        assertEquals("from 22:00", st.ask?.line2)
        assertEquals("22:00", st.windDownFrom)
    }

    @Test fun doneMarkIsTheFinishedSessionEnd() {
        val st = TodayBuilder.today(model(), false)
        assertEquals("20 min done", st.done?.label)
        assertEquals(7.8333f, st.done!!.atHour, 0.01f)
        assertNull(TodayBuilder.today(model(sessions = emptyList(), spent = 0), false).done)
    }

    @Test fun usualDeltaIsTheBudgetCut() {
        assertEquals(0, TodayBuilder.today(model(), false).usualDeltaPts)
        val m = model(recovery = RecoveryRead(setOf(Flag.HRV_LOW), Level.LIGHTER, 0.9, null))
        assertEquals(-100, TodayBuilder.today(m, false).usualDeltaPts)
    }

    @Test fun bedLabelIsExactToTheMinute() {
        val m = model(now = at(20, 30).plusSeconds(45)).copy(lightsOut = dayAt(1, 2, 25).plusSeconds(10))
        assertEquals("02:25", TodayBuilder.forecast(m).bedLabel)
    }

    @Test fun presets() {
        val s = TodayBuilder.logCoffee(model())
        // the 95 mg dose logged today leads
        assertEquals((listOf("Coffee") + io.github.srejitk.elio.data.DEFAULT_DRINKS.map { it.name }.filter { it != "Coffee" }).map { it to io.github.srejitk.elio.data.DEFAULT_DRINKS.first { d -> d.name == it }.mg }, s.presets.map { it.label to it.mg })
        assertEquals("About 33 mg left at bed, 22:45.", s.residualLine)
        assertEquals("Last call is 14:45.", s.lastCallLine)
        assertEquals(10 * 60 + 40, s.nowMin)
    }

    @Test fun energy() {
        val e = TodayBuilder.energy(model(checkIns = listOf(EnergyCheckIn(at(9), 3))))
        assertEquals("Synced 06:58", e.syncedLine)
        assertEquals("Coffee by 14:45", e.strip.title)
        assertEquals(3, e.checkInRating)
        assertEquals(2, e.dipOptions.size)
        assertEquals("13:30 · bed stays 22:45", e.dipOptions[0].subtitle)
        assertEquals("Set 13:30 nap", e.primaryLabel)
        assertEquals(at(13, 30).toEpochMilli(), e.dipAtMs)
        assertEquals("Saved.", e.checkInLine)
        assertTrue(e.caffeine.all { it.x in 0f..1f })
        assertTrue(e.lateX < e.tooLateX)
    }

    @Test fun checkInLineOnlyConfirmsTheSave() {
        assertEquals("", TodayBuilder.energy(model()).checkInLine)
        assertEquals("Saved.", TodayBuilder.checkInLine(true))
        assertEquals("", TodayBuilder.checkInLine(false))
    }

    @Test fun checkInHistoryDoesNotChangeTodaysAnswer() {
        val old = (1..5).map { EnergyCheckIn(at(9).minusSeconds(it * 3 * 86_400L), 3) }
        val e = TodayBuilder.energy(model(checkIns = old + EnergyCheckIn(at(9), 4)))
        assertEquals(4, e.checkInRating)
        assertEquals("Saved.", e.checkInLine)
    }

    private fun tuned(felt: Double?, samples: Int, dip: Window? = Window(WindowKind.DIP, t(13, 30), t(15))) = model().copy(
        dipTuning = DipTuning(felt, samples, listOf(FeltBucket(0.0, 3.0, 1), FeltBucket(3.0, 4.0, 2), FeltBucket(3.5, 2.0, 2), FeltBucket(6.0, 1.0, 5))),
        predictedDip = dip,
    )

    @Test fun feltHistoryHasSixteenHourlyBarsFromWakeAndMarksTheDip() {
        val f = TodayBuilder.energy(tuned(6.25, 20)).felt!!
        assertEquals(16, f.bars.size)
        assertEquals("06:40", f.bars.first().label)
        assertEquals("21:40", f.bars.last().label)
        assertEquals(listOf(6), f.bars.indices.filter { f.bars[it].dip })
        assertEquals(1f, f.bars[6].mean!!, 1e-6f)
        assertEquals(5, f.bars[6].n)
        assertEquals(3f, f.bars[3].mean!!, 1e-6f) // 4 and 2, two each
        assertNull(f.bars[1].mean)
        assertTrue(TodayBuilder.energy(model()).felt!!.bars.none { it.dip })
    }

    @Test fun feltLineSaysHowFarAlongTheTuningIs() {
        assertEquals("4 of 12 check-ins; Elio starts tuning your dip at 12.", TodayBuilder.energy(tuned(null, 4)).felt!!.line)
        assertEquals("0 of 12 check-ins; Elio starts tuning your dip at 12.", TodayBuilder.energy(model()).felt!!.line)
        assertEquals("No clear dip in your check-ins yet.", TodayBuilder.energy(tuned(null, 20)).felt!!.line)
    }

    @Test fun feltLineComparesTheCurveWithTheFeltDip() {
        // curve 13:30-15:00 centres 14:15; felt 6.25 h after 06:40 is 12:55, 13:00 on the quarter
        val m = tuned(6.25, 20).let { it.copy(windows = it.windows.map { w -> if (w.kind == WindowKind.DIP) Window(WindowKind.DIP, t(13), t(14, 30)) else w }) }
        assertEquals("Curve says 14:15; you usually dip around 13:00. Today's dip moved 30 min earlier.", TodayBuilder.energy(m).felt!!.line)
        val later = m.copy(windows = m.windows.map { w -> if (w.kind == WindowKind.DIP) Window(WindowKind.DIP, t(14), t(15, 30)) else w })
        assertTrue(TodayBuilder.energy(later).felt!!.line.endsWith("Today's dip moved 30 min later."))
        val same = m.copy(windows = m.windows.map { w -> if (w.kind == WindowKind.DIP) Window(WindowKind.DIP, t(13, 30), t(15)) else w })
        assertTrue(TodayBuilder.energy(same).felt!!.line.endsWith("Today's dip stays where the curve put it."))
    }

    @Test fun thirtyHistoricalCheckInsMoveTheDipInTheFactory() {
        val d = LocalDate.of(2026, 10, 22)
        val recs = (0 until 14).map { i ->
            val day = d.minusDays(i.toLong())
            SleepRecord(day.minusDays(1).atTime(23, 20).toInstant(zone), day.atTime(6, 40).toInstant(zone), 440)
        }
        val cis = (1..10).flatMap { i ->
            val w = d.minusDays(i.toLong()).atTime(6, 40).toInstant(zone)
            listOf(w.plusSeconds(3 * 3600) to 1, w.plusSeconds(6 * 3600) to 4, w.plusSeconds(8 * 3600) to 4).map { (at, r) -> EnergyCheckIn(at, r) }
        }
        fun build(c: List<EnergyCheckIn>) = io.github.srejitk.elio.data.DayModelFactory.build(DaySnapshot(d, zone, d.atTime(15, 0).toInstant(zone),
            Profile(40, true, 70.0), recs, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), c, null, null, null))
        val plain = build(emptyList())
        val m = build(cis)
        val base = plain.windows.first { it.kind == WindowKind.DIP }
        assertEquals(base, m.predictedDip)
        assertEquals(30, m.dipTuning.samples)
        assertEquals(3.25, m.dipTuning.feltDipH!!, 1e-9)
        assertEquals(base.start.minusMinutes(90), m.windows.first { it.kind == WindowKind.DIP }.start)
        assertTrue(TodayBuilder.energy(m).felt!!.line, TodayBuilder.energy(m).felt!!.line.endsWith("Today's dip moved 1h 30 earlier."))
    }

    @Test fun loggedTodayListsNewestFirstWithInferredDrink() {
        val e = TodayBuilder.energy(model(doses = listOf(
            CaffeineDose(at(8, 20), 95.0), CaffeineDose(at(10, 5), 65.0), CaffeineDose(at(9), 100.0),
            // before the logical day began: not listed
            CaffeineDose(at(0).minusSeconds(3600), 80.0),
        )))
        assertEquals(listOf("10:05" to "Espresso", "09:00" to "Caffeine", "08:20" to "Coffee"), e.loggedToday.map { it.timeLabel to it.drink })
        assertEquals(listOf(65, 100, 95), e.loggedToday.map { it.mg })
        assertEquals(at(10, 5).toEpochMilli(), e.loggedToday.first().atMs)
        assertTrue(TodayBuilder.energy(model(doses = emptyList())).loggedToday.isEmpty())
    }

    @Test fun loggedTodayIncludesYesterdayEveningUntilDayRolls() {
        // 00:18 on the 22nd, logical day still the 21st: 23:30 yesterday belongs to it
        val now = at(0, 18).plusSeconds(86_400)
        val e = TodayBuilder.energy(model(now = now, doses = listOf(CaffeineDose(at(23, 30), 95.0))))
        assertEquals(listOf("23:30"), e.loggedToday.map { it.timeLabel })
        val s = TodayBuilder.logCoffee(model(now = now))
        assertEquals(at(0).toEpochMilli(), s.dayStartMs)
    }

    @Test fun why() {
        val w = TodayBuilder.why(model())
        assertEquals(listOf("Sleep", "Recovery signal", "Resting heart", "Legs"), w.contributors.map { it.title })
        assertEquals("7h 20, 25 min short of need", w.contributors[0].value)
        assertEquals("HRV 58 ms", w.contributors[1].value)
        assertEquals("54 bpm, breathing normal", w.contributors[2].value)
        assertEquals("900 pts today", w.budgetLine)
        // Legs carries no points effect, so it shows none rather than a "0"
        assertEquals("", w.contributors[3].effect)
    }

    @Test fun whyShowsTheCutAgainstUsual() {
        val w = TodayBuilder.why(model(recovery = RecoveryRead(setOf(Flag.SHORT_SLEEP), Level.NORMAL, 0.9, null)))
        assertEquals("900 pts today, usual 1,000", w.budgetLine)
        assertEquals("−100 pts", w.contributors[0].effect)
        assertEquals(-100, w.contributors[0].delta)
        assertEquals("0", w.contributors[1].effect)
        assertTrue(w.summary.startsWith("100 pts lower than usual: slept "))
        assertEquals("", TodayBuilder.why(model()).summary)
    }

    @Test fun whyCarriesRulerNumbersReserveAndFoot() {
        val w = TodayBuilder.why(model(recovery = RecoveryRead(setOf(Flag.HRV_LOW), Level.LIGHTER, 0.9, null)))
        assertEquals(1000, w.usualPts)
        assertEquals(900, w.todayPts)
        assertEquals(252, w.reservePts)
        assertEquals("Your budget goes back to usual once the week\u2019s average is back in range.", w.foot)
        assertEquals(0, TodayBuilder.why(model(roomFor = emptyList())).reservePts)
        assertEquals("", TodayBuilder.why(model()).foot)
    }

    @Test fun energyVerdictInTheDip() {
        val e = TodayBuilder.energy(model(now = at(13)))
        assertEquals("In the dip. A walk beats a coffee now.", e.headline)
        assertEquals("Room for one more coffee before 14:45, if you want it.", e.headSub)
        assertEquals(40f, e.safeMg!!, 0.01f)
        assertEquals(e.caffeine.size, e.ghost.size)
        // one more 65 mg coffee only ever adds caffeine, from now on
        assertTrue(e.ghost.zip(e.caffeine).all { (g, c) -> g.mg >= c.mg - 1e-3f })
        assertTrue(e.ghost.last().mg > e.caffeine.last().mg)
    }

    @Test fun energyVerdictAfterLastCallHasNoGhost() {
        val e = TodayBuilder.energy(model(now = at(20, 30)))
        assertEquals("Last call has passed. Water from here.", e.headline)
        assertTrue(e.ghost.isEmpty())
        assertEquals("", TodayBuilder.energy(model(now = at(23))).headline)
    }

    @Test fun logCoffeeForecastIsTheBodyAgainstTheSafeLine() {
        val f = TodayBuilder.logCoffee(model(now = at(16, 25))).forecast!!
        assertEquals(40f, f.safeMg, 0.01f)
        assertEquals(16.4167f, f.startHour, 0.01f)
        assertEquals(22.75f, f.bedHour, 0.01f)
        assertEquals(1, f.doses.size)
        assertEquals(8.333f, f.doses.first().first, 0.01f)
        assertEquals(95, f.doses.first().second)
    }

    @Test fun windDownCarriesNowLabelAndNextStep() {
        val m = model(now = at(21, 50), actions = listOf(TimedAction(t(21, 45), ActionKind.WIND_DOWN), TimedAction(t(22, 45), ActionKind.BED)))
        val w = TodayBuilder.windDown(m)
        assertEquals("21:50", w.nowLabel)
        assertEquals("Next: bed by 22:45 at 22:45.", w.subLine)
    }

    private fun whyWith(nights: List<NightSignals>, flags: Set<Flag>, mult: Double): WhyState {
        val m = model(recovery = RecoveryRead(flags, Level.LIGHTER, mult, null))
        return TodayBuilder.why(m.copy(snapshot = m.snapshot.copy(nights = nights), budgetPts = (1000 * mult).toInt()))
    }

    private fun sig(day: Int, hrv: Double?) = NightSignals(date.minusDays(day.toLong()), hrv, 61.0, null, null, 449)

    @Test fun whyNamesTheRealCauseAndSaysWhenItRestsOnEarlierNights() {
        val missingTonight = listOf(sig(2, 58.0), sig(1, 64.0), sig(0, null))
        val low = whyWith(missingTonight, setOf(Flag.HRV_LOW), 0.9).contributors.first { it.title == "Recovery signal" }
        assertEquals("HRV below your range. Based on earlier nights", low.value)
        assertEquals(-100, low.delta)
        val rr = whyWith(missingTonight, setOf(Flag.RR_HIGH), 0.9).contributors
        assertEquals("Breathing rate is up. Based on earlier nights", rr.first { it.title == "Recovery signal" }.value)
        // the breathing flag no longer leaks into the resting heart row
        assertEquals("61 bpm, breathing normal", rr.first { it.title == "Resting heart" }.value)
        val fine = whyWith(missingTonight, emptySet(), 1.0).contributors.first { it.title == "Recovery signal" }
        assertEquals("HRV 64 ms. Based on earlier nights", fine.value)
        assertEquals("No HRV reading yet", whyWith(listOf(sig(0, null)), emptySet(), 1.0).contributors[1].value)
        assertEquals("HRV 58 ms", whyWith(listOf(sig(0, 58.0)), emptySet(), 1.0).contributors[1].value)
    }

    @Test fun whyShowsACutNoFlagExplainsAsOtherSignals() {
        val w = whyWith(listOf(sig(0, null)), emptySet(), 0.9)
        val other = w.contributors.first { it.title == "Other signals" }
        assertEquals(0, w.contributors.first { it.title == "Recovery signal" }.delta)
        assertEquals(-100, other.delta)
        assertEquals("100 pts lower than usual: other signals.", w.summary)
        // a flagged cut stays on its own row, with no Other signals row
        assertTrue(whyWith(listOf(sig(0, 58.0)), setOf(Flag.SHORT_SLEEP), 0.9).contributors.none { it.title == "Other signals" })
    }

    @Test fun windDownPlanLineNamesTimeLeadAndFirstMove() {
        val base = model()
        assertEquals("", TodayBuilder.windDown(base).planLine)
        fun withCue(lead: Int, action: String?) = base.copy(snapshot = base.snapshot.copy(profile = base.snapshot.profile.copy(windDownLeadMin = lead, windDownAction = action)))
        assertEquals("At 21:45, 60 min before bed, I will dim the lights.", TodayBuilder.windDown(withCue(60, "LIGHTS")).planLine)
        assertEquals("At 22:15, 30 min before bed, I will put my phone down.", TodayBuilder.windDown(withCue(30, "PHONE")).planLine)
        assertEquals("", TodayBuilder.windDown(withCue(45, "NOT_A_MOVE")).planLine)
    }

    @Test fun windDownRows() {
        val acts = listOf(TimedAction(t(20, 0), ActionKind.OTHER), TimedAction(t(21, 45), ActionKind.WIND_DOWN),
            TimedAction(t(22, 45), ActionKind.BED))
        val a = TodayBuilder.windDown(model(now = at(21, 40), actions = acts))
        assertEquals(listOf("done", "now", "next"), a.rows.map { it.state })
        assertEquals("22:45", a.bedtime)
        val b = TodayBuilder.windDown(model(now = at(20, 30), actions = acts))
        assertEquals(listOf("done", "next", "next"), b.rows.map { it.state })
        assertFalse(b.active)
        // active from bed minus the lead (22:45 - 45 min), not from the energy fade
        assertFalse(TodayBuilder.windDown(model(now = at(21, 50), actions = acts)).active)
        assertTrue(TodayBuilder.windDown(model(now = at(22, 0), actions = acts)).active)
    }

    @Test fun windDownRowsAcrossMidnight() {
        val bed = date.plusDays(1).atTime(0, 30).atZone(zone).toInstant()
        val acts = listOf(TimedAction(t(23, 45), ActionKind.WIND_DOWN), TimedAction(t(0, 30), ActionKind.BED))
        fun rows(now: Instant) = TodayBuilder.windDown(model(now = now, actions = acts).copy(lightsOut = bed)).rows.map { it.state }
        assertEquals(listOf("next", "next"), rows(at(20)))
        assertEquals(listOf("now", "next"), rows(at(23, 40)))
        assertEquals(listOf("done", "next"), rows(at(23, 50)))
        assertEquals(listOf("done", "now"), rows(date.plusDays(1).atTime(0, 20).atZone(zone).toInstant()))
    }

    @Test fun noScoresOrBadWords() {
        val m = model()
        val text = listOf(TodayBuilder.today(m, false).toString(), TodayBuilder.energy(m).toString(),
            TodayBuilder.why(m).toString(), TodayBuilder.windDown(m).toString()).joinToString(" ").lowercase()
        assertFalse(Regex("\\b(bad|poor)\\b").containsMatchIn(text))
    }

    @Test fun everydayActivityIsOneRowAndNeverAQuickStart() {
        val everyday = ActivitySession("everyday-2026-10-21", Activity.EVERYDAY, at(8), at(17), Source.ELIO, 60, activeSec = 34 * 60 + 20)
        val samsung = ActivitySession("hc-1", Activity.RUN, at(7, 0), at(7, 30), Source.OTHER, 180, origin = "com.sec.android.app.shealth")
        val s = TodayBuilder.today(model(sessions = listOf(samsung, everyday), spent = 240), false)
        val row = s.rows.last()
        assertEquals(Activity.EVERYDAY, row.activity)
        assertEquals("Everyday activity", row.title)
        assertEquals("34 min in zone 2+", row.subtitle)
        assertEquals(60, row.pts)
        assertTrue(row.done)
        assertEquals("07:00 · 30 min · done · from Samsung Health", s.rows.first().subtitle)
        assertEquals(listOf(180, 60), s.segments.filter { !it.planned }.map { it.pts })
        assertNull(s.activeSessionId)
        assertFalse(Activity.EVERYDAY in s.quickStart)
    }

    private fun dayAt(d: Long, h: Int, m: Int = 0): Instant = date.plusDays(d).atTime(h, m).atZone(zone).toInstant()

    @Test fun stripPastBedtimeShowsNow() {
        val m = model(now = dayAt(1, 0, 18)).copy(wake = at(6, 40), lightsOut = at(22, 45))
        val s = TodayBuilder.strip(m)
        assertEquals(1f, s.nowX!!, 1e-6f)
        assertTrue(s.bedX!! < 1f)
        assertEquals(1058, s.spanMin)
        assertTrue(s.footer, s.footer.contains("Bed by 22:45 has passed."))
    }

    @Test fun stripPastBedtimeFooterOnlyBed() {
        val m = model(now = dayAt(1, 0, 18)).copy(wake = at(6, 40), lightsOut = at(22, 45), lastCall = at(14, 45))
        assertTrue(m.windows.any { it.kind == WindowKind.DIP })
        assertEquals("Bed by 22:45 has passed.", TodayBuilder.strip(m).footer)
    }

    @Test fun stripNoWakeUsesTarget() {
        val m = model(wake = null).copy(wakeTarget = t(7))
        assertEquals(420, TodayBuilder.strip(m).startMin)
    }

    @Test fun stripDaytimeUnchanged() {
        val s = TodayBuilder.strip(model(now = at(15)))
        assertEquals(1f, s.bedX!!, 1e-6f)
        assertEquals(965, s.spanMin) // 06:40 to 22:45
        assertTrue(s.nowX!! < 1f)
        assertFalse(s.footer.contains("has passed"))
    }

    @Test fun windDownStepping() {
        val m = model().copy(lightsOut = at(23, 45), idealLightsOut = at(22, 45), wakeTarget = t(7))
        assertEquals("Tomorrow: up by 07:00, 7h 15 in bed. Moving bed toward 22:45.", TodayBuilder.windDown(m).tomorrowLine)
    }

    @Test fun windDownOnTarget() {
        val m = model().copy(lightsOut = at(22, 45), idealLightsOut = null, wakeTarget = t(7))
        assertFalse(TodayBuilder.windDown(m).tomorrowLine.contains("Moving"))
    }

    @Test fun todayEveningBedLineStepping() {
        val m = model(now = dayAt(1, 0, 48)).copy(lightsOut = dayAt(1, 2), idealLightsOut = at(22, 45))
        assertEquals("Bed by 02:00 tonight · aiming for 22:45", TodayBuilder.today(m, false).roomFor)
    }

    @Test fun todayEveningBedLineOnTarget() {
        val m = model(now = at(21, 30)).copy(lightsOut = at(22, 45), idealLightsOut = null)
        assertEquals("Bed by 22:45 tonight", TodayBuilder.today(m, false).roomFor)
    }

    @Test fun todayDaytimeRoomUnchanged() {
        val r = TodayBuilder.today(model(now = at(15)), false).roomFor
        assertTrue(r, r.startsWith("Room for") || r == "Keep the rest of today easy")
    }

    @Test fun plannedFooter() {
        val m = model(wake = null).copy(curvePlanned = true, wakeTarget = t(7))
        assertTrue(TodayBuilder.strip(m).footer, TodayBuilder.strip(m).footer.endsWith("Forecast from a 07:00 wake."))
    }

    private fun syncedAt(last: Instant?, now: Instant = at(10, 40)) =
        model(now = now).let { m -> m.copy(snapshot = m.snapshot.copy(lastSyncAt = last)) }

    @Test fun freshReadingsSayNothing() {
        assertNull(TodayBuilder.dataAge(syncedAt(at(9, 0))))
        assertNull(TodayBuilder.dataAge(syncedAt(null)))
    }

    @Test fun readingsOverThreeHoursOldGetAQuietNote() {
        val age = TodayBuilder.dataAge(syncedAt(at(6, 58)))!!
        assertEquals("Last reading 06:58", age.line)
        assertEquals(false, age.stale)
    }

    @Test fun readings26HoursOldShowTheStaleBanner() {
        val st = TodayBuilder.today(syncedAt(at(10, 40).minus(java.time.Duration.ofHours(26))), false)
        val age = st.dataAge!!
        assertTrue(age.stale)
        assertEquals("No new readings since yesterday 08:40. Open Zepp to sync your strap; the plan is from older data.", age.line)
    }

    @Test fun olderReadingsNameTheDay() {
        // the test day is Wed 21 Oct 2026, so three days back is a Sunday
        val age = TodayBuilder.dataAge(syncedAt(at(10, 40).minus(java.time.Duration.ofDays(3))))!!
        assertTrue(age.line, age.line.startsWith("No new readings since Sun 10:40."))
        assertNull(TodayBuilder.today(syncedAt(at(6, 0)), true).dataAge)
    }

    @Test fun learningSaysWhatIsStillStandardOrEstimated() {
        val none = Baseline.learning(model(nights = 0, estimated = true))!!
        assertEquals("Learning your baseline \u00b7 no nights yet", none.line)
        assertEquals("Sleep need is a standard 7h 45 until night 3. Points are estimated for the first week.", none.sub)
        val three = Baseline.learning(model(nights = 3, estimated = true))!!
        assertEquals("Learning your baseline \u00b7 night 3 of 14", three.line)
        assertEquals("Sleep need 7h 45, from your nights so far. Points are estimated for the first week.", three.sub)
        val ten = TodayBuilder.today(model(nights = 10), false).learning!!
        assertEquals("Learning your baseline \u00b7 night 10 of 14", ten.line)
        assertEquals("Sleep need 7h 45, from your nights so far. Recovery signals start at night 14.", ten.sub)
        assertNull(TodayBuilder.today(model(nights = 14), false).learning)
        assertNull(TodayBuilder.today(model(nights = 3), true).learning)
    }

    private fun goalModel(now: Instant, bed: LocalTime = t(23, 30), wake: LocalTime = t(7, 30)): DayModel {
        val m = model(now = now, profile = Profile(30, true, 75.0, targetWake = wake, goalBed = bed))
        return m.copy(lightsOut = at(23, 30), wakeTarget = wake)
    }

    @Test fun headlineUsesBedMinusLead() {
        val w = TodayBuilder.windDown(goalModel(at(20, 0)))
        assertEquals("Bed by 23:30. Wind down from 22:45.", w.directive)
        assertFalse(w.active)
        assertFalse(w.noGoal)
    }

    @Test fun headlineIsActiveFromWindDownTime() {
        assertEquals("Wind down. Bed by 23:30.", TodayBuilder.windDown(goalModel(at(22, 45))).directive)
        assertTrue(TodayBuilder.windDown(goalModel(at(22, 45))).active)
        assertEquals("Bed by 23:30. Wind down from 22:45.", TodayBuilder.windDown(goalModel(at(22, 44))).directive)
    }

    @Test fun headlineNeverShowsTheEnergyFadeTime() {
        // the model has an energy WIND_DOWN window from 21:45; no goal, bed 22:45, lead 45: wind-down 22:00
        assertEquals("Bed by 22:45. Wind down from 22:00.", TodayBuilder.windDown(model(now = at(20, 0))).directive)
    }

    @Test fun needLineShownWhenGoalIsShorterThanNeed() {
        // need 7.75 h = 7h 45m; goal 23:30 to 07:00 = 7h 30m
        val m = goalModel(at(20, 0), wake = t(7, 0))
        assertEquals("Your goal gives 7h 30m. Elio thinks you need 7h 45m.", TodayBuilder.windDown(m).needLine)
    }

    @Test fun needLineAbsentWhenGoalCoversNeedOrNoGoal() {
        assertEquals("", TodayBuilder.windDown(goalModel(at(20, 0), wake = t(7, 30))).needLine)
        val none = TodayBuilder.windDown(model(now = at(20, 0)))
        assertEquals("", none.needLine)
        assertTrue(none.noGoal)
    }

    @Test fun chartCarriesTheRealCurve() {
        val m = goalModel(at(20, 0))
        val c = TodayBuilder.windDown(m).chart!!
        assertEquals(m.curve.size, c.curve.size)
        assertEquals(at(22, 45).toEpochMilli(), c.windDownMs)
        assertEquals(at(23, 30).toEpochMilli(), c.lightsOutMs)
    }

    @Test fun heroLeftUnderAtOverBudget() {
        assertEquals(840, TodayBuilder.heroLeft(model(spent = 60)))
        assertEquals(0, TodayBuilder.heroLeft(model(spent = 900)))
        assertEquals(-226, TodayBuilder.heroLeft(model(spent = 1126)))
        assertEquals(-226, TodayBuilder.today(model(spent = 1126), false).leftPts)
    }

    @Test fun whyShowsSpendAgainstBudget() {
        assertEquals("1,126 spent of 900", TodayBuilder.why(model(spent = 1126)).spentLine)
        assertEquals("", TodayBuilder.why(model(spent = 0, sessions = emptyList())).spentLine)
    }

    @Test fun pastBedtimeSaysBedtimeWas() {
        assertEquals("Bedtime was 22:45", TodayBuilder.today(model(now = at(23, 10)), false).roomFor)
        assertEquals("Bed by 22:45 tonight", TodayBuilder.today(model(now = at(22, 30)), false).roomFor)
        assertEquals("Bedtime was 22:45", TodayBuilder.today(model(now = at(22, 45)), false).roomFor)
    }

    // ---- Now ----

    private val tt = PlannedSession(Activity.TABLE_TENNIS, "Table tennis", 20 * 60, 45, 280)

    @Test fun heroFollowsClock() {
        val st = TodayBuilder.today(model(now = at(15, 30)), loading = false)
        assertEquals(930, st.nowMin)
        assertNotNull(st.hero)
        assertTrue(st.moment.isNotEmpty())
        val i = TodayBuilder.nowInput(model(now = at(15, 30)))
        assertEquals(930, i.nowMin)
        assertEquals(SessionPhase.PLANNED, i.phase)
        assertEquals(14 * 60 + 45, i.lastCallMin)
        assertEquals(465, i.needMin)
        assertEquals(450, i.alarmMin)
        assertTrue((i.coffeeNowMg ?: 0) > 0)
        assertEquals(22 * 60 + 45, i.bedMin)
    }

    @Test fun loadingHasNoHeroOrNote() {
        val st = TodayBuilder.today(model(), loading = true)
        assertNull(st.hero); assertNull(st.note); assertEquals("", st.moment)
    }

    @Test fun runningSessionHero() {
        val run = ActivitySession("tt", Activity.TABLE_TENNIS, at(20), null, Source.ELIO)
        val m = model(now = at(20, 15), sessions = listOf(run), spent = 0)
        val i = TodayBuilder.nowInput(m, tt)
        assertEquals(SessionPhase.RUNNING, i.phase)
        assertEquals(15, i.runningMin)
        assertEquals(1215, i.nowMin)
        assertEquals("tt", TodayBuilder.today(m, false, tt).activeSessionId)
    }

    @Test fun derivedPhases() {
        val room = listOf(RoomOption(Activity.TABLE_TENNIS, 45))
        val planned = model(now = at(19, 50), spent = 500, roomFor = room, sessions = emptyList())
        val p = TodayBuilder.nowInput(planned, TodayBuilder.plannedSession(planned))
        assertEquals(SessionPhase.PLANNED, p.phase); assertEquals(1200, p.session?.startMin)
        val run = ActivitySession("r", Activity.RUN, at(19, 30), null, Source.ELIO)
        val r = TodayBuilder.nowInput(model(now = at(19, 50), sessions = listOf(run), roomFor = room), null)
        assertEquals(SessionPhase.RUNNING, r.phase); assertEquals(20, r.runningMin); assertEquals(Activity.RUN, r.session?.activity)
        val done = ActivitySession("d", Activity.TABLE_TENNIS, at(20), at(20, 45), Source.ELIO, 264)
        val d = TodayBuilder.nowInput(model(now = at(21, 10), sessions = listOf(done)), null)
        assertEquals(SessionPhase.DONE, d.phase); assertEquals(264, d.donePts); assertEquals("Table tennis", d.session?.title)
        // a walk never sets DONE, even in the evening
        val walk = ActivitySession("w", Activity.WALK, at(18), at(18, 30), Source.ELIO, 30)
        assertEquals(SessionPhase.PLANNED, TodayBuilder.nowInput(model(now = at(19, 50), sessions = listOf(walk)), tt).phase)
    }

    @Test fun morningWalkKeepsPlanned() {
        val walk = ActivitySession("w", Activity.WALK, at(9), at(9, 30), Source.ELIO, 30)
        assertEquals(SessionPhase.PLANNED, TodayBuilder.nowInput(model(now = at(15, 30), sessions = listOf(walk)), null).phase)
    }

    @Test fun eveningTableTennisIsDone() {
        val done = ActivitySession("d", Activity.TABLE_TENNIS, at(20), at(20, 45), Source.ELIO, 264)
        val i = TodayBuilder.nowInput(model(now = at(21, 10), sessions = listOf(done)), null)
        assertEquals(SessionPhase.DONE, i.phase); assertEquals(264, i.donePts)
    }

    @Test fun missedIsOverrideOnly() {
        assertEquals(SessionPhase.PLANNED, TodayBuilder.nowInput(model(now = at(20, 59), sessions = emptyList()), tt).phase)
        assertEquals(SessionPhase.MISSED, TodayBuilder.nowInput(model(now = at(21, 0), sessions = emptyList()), tt).phase)
        assertEquals(SessionPhase.NONE, TodayBuilder.nowInput(model(now = at(22, 0), sessions = emptyList()), tt).phase)
    }

    @Test fun noteForEachEdgeState() {
        assertNull(TodayBuilder.today(model(), false).note)
        val syncing = TodayBuilder.today(model(lastNight = null, wake = null), false).note!!
        assertEquals(NowNoteKind.SYNCING, syncing.kind); assertEquals("Last night still syncing", syncing.title)
        assertEquals("Open Zepp", syncing.primary); assertFalse(syncing.warm)
        val m = model()
        val stale = m.copy(snapshot = m.snapshot.copy(lastSyncAt = at(0)))
        assertNull(TodayBuilder.today(stale, false).note)
        val old = m.copy(snapshot = m.snapshot.copy(lastSyncAt = at(10).minusSeconds(24 * 3600L)))
        val n = TodayBuilder.today(old, false).note!!
        assertEquals(NowNoteKind.NO_READINGS, n.kind); assertEquals("No new readings since yesterday 10:00", n.title); assertTrue(n.warm)
        val paused = m.copy(snapshot = m.snapshot.copy(lastSync = io.github.srejitk.elio.data.LastSync(io.github.srejitk.elio.data.SyncResult.DENIED, at(9, 12))))
        val p = TodayBuilder.today(paused, false).note!!
        assertEquals(NowNoteKind.SYNC_PAUSED, p.kind); assertEquals("Background sync is paused", p.title)
        assertTrue(p.body.startsWith("Since 09:12 ")); assertEquals("Allow again", p.primary); assertEquals("Not now", p.secondary)
        val ns = TodayBuilder.today(sleeplessModel(), false).note!!
        assertEquals(NowNoteKind.NO_SLEEP, ns.kind); assertEquals("No sleep recorded last night", ns.title)
        assertEquals("Stayed up", ns.primary); assertEquals("I slept…", ns.secondary)
        // a missed session is the hero's, never a note
        assertNull(TodayBuilder.today(model(now = at(21, 10)), false, tt).note)
        // syncing outranks stale readings, stale outranks a paused sync
        val both = model(lastNight = null, wake = null).let { it.copy(snapshot = it.snapshot.copy(lastSyncAt = at(0).minusSeconds(48 * 3600L))) }
        assertEquals(NowNoteKind.SYNCING, TodayBuilder.today(both, false).note?.kind)
        val sp = old.copy(snapshot = old.snapshot.copy(lastSync = paused.snapshot.lastSync))
        assertEquals(NowNoteKind.NO_READINGS, TodayBuilder.today(sp, false).note?.kind)
    }

    @Test fun aSyncThatFailedOffersARefresh() {
        val m = model()
        val failed = m.copy(snapshot = m.snapshot.copy(lastSync = io.github.srejitk.elio.data.LastSync(io.github.srejitk.elio.data.SyncResult.FAILED, at(9, 12))))
        val n = TodayBuilder.today(failed, false).note!!
        assertEquals(NowNoteKind.SYNC_FAILED, n.kind)
        assertEquals("Refresh now", n.primary); assertEquals("Not now", n.secondary)
    }

    @Test fun hidingTheSyncNoteLetsTheSleepQuestionThrough() {
        val m = sleeplessModel()
        val st = TodayBuilder.today(m.copy(snapshot = m.snapshot.copy(lastSync = io.github.srejitk.elio.data.LastSync(io.github.srejitk.elio.data.SyncResult.DENIED, at(9, 12)))), false)
        assertEquals(NowNoteKind.SYNC_PAUSED, st.note?.kind)
        assertEquals(NowNoteKind.NO_SLEEP, st.withoutSyncNote().note?.kind)
        assertNull(st.withoutSyncNote().syncNote)
        // any other note stays
        val asks = TodayBuilder.today(m, false)
        assertEquals(asks, asks.withoutSyncNote())
    }

    @Test fun beforeYouSleepTheClockRunsPastMidnight() {
        val i = TodayBuilder.nowInput(model(now = at(23, 59).plusSeconds(21 * 60)))
        assertEquals(1460, i.nowMin)
        assertEquals("Lights out now", TodayBuilder.today(model(now = at(23, 59).plusSeconds(21 * 60)), false).hero?.title)
    }

    @Test fun theCoffeeFigureIsTheWidgets() {
        val m = model(now = at(13))
        val st = TodayBuilder.today(m, false)
        val i = TodayBuilder.nowInput(m)
        assertEquals(st.glance!!.cupNowMg, i.coffeeNowMg)
        // a cup now, five hours' half-life, 9 h 45 to bed
        assertEquals(CaffeineEngine().bodyMg(m.snapshot.doses + CaffeineDose(at(13), 95.0), at(22, 45)).toInt().toFloat(), i.coffeeNowMg!!.toFloat(), 1f)
        assertEquals(30, TodayBuilder.nowInput(model(profile = Profile(30, true, 75.0, caffeineThresholdMg = 30))).safeMg)
    }

    @Test fun aLastCallBeforeTodayIsNoTimeToName() {
        val i = TodayBuilder.nowInput(model(now = at(12)).copy(lastCall = at(22, 45).minusSeconds(48 * 3600)))
        assertNull(i.lastCallMin)
        assertEquals("Coffee is done for today", NowRules.hero(i).title)
    }

    @Test fun theHeroAndTheChartShareOneDip() {
        val i = TodayBuilder.nowInput(model(now = at(13)))
        assertEquals(12 * 60 + 30, i.dipStartMin); assertEquals(14 * 60 + 30, i.dipEndMin)
        assertEquals("In the dip until 14:30 · 90 min", NowRules.hero(i).eyebrow)
    }

    @Test fun onlyFinishedWalksLongEnoughCount() {
        fun walk(id: String, from: Instant, to: Instant?) = ActivitySession(id, Activity.WALK, from, to, Source.ELIO, 20)
        val i = TodayBuilder.nowInput(model(now = at(9), sessions = listOf(
            walk("yesterday", at(0).minusSeconds(3600), at(0).minusSeconds(600)), walk("short", at(7), at(7, 5)), walk("real", at(8), at(8, 25)),
            ActivitySession("run", Activity.RUN, at(7, 10), at(7, 40), Source.ELIO, 90))))
        assertEquals(listOf(505), i.walkEnds)
        assertTrue(NowRules.hero(i).why.startsWith("Morning walk done."))
    }

    @Test fun theRoomForASessionDoesNotSlide() {
        fun hero(h: Int, min: Int) = TodayBuilder.today(model(now = at(h, min), spent = 500, roomFor = listOf(RoomOption(Activity.TABLE_TENNIS, 45)), sessions = emptyList()), false).hero!!
        val first = hero(16, 31)
        assertEquals("Room for table tennis", first.title)
        // 22:45 bed: the plan turns to the evening two hours before it
        assertEquals("Fits any time until 20:45", first.eyebrow)
        assertEquals(first, hero(17, 0)); assertEquals(first, hero(19, 50))
        assertEquals("An easy evening", hero(20, 46).title)
    }

    @Test fun plannedSessionComesFromThePlan() {
        val m = model(now = at(19, 50), spent = 500, roomFor = listOf(RoomOption(Activity.TABLE_TENNIS, 45)), sessions = emptyList())
        val p = TodayBuilder.plannedSession(m)!!
        assertEquals(Activity.TABLE_TENNIS, p.activity); assertEquals(1200, p.startMin); assertEquals(45, p.durMin); assertEquals(280, p.planPts)
        assertEquals(p, TodayBuilder.nowInput(m, p).session)
        assertEquals(SessionPhase.PLANNED, TodayBuilder.today(m, false).let { TodayBuilder.nowInput(m, TodayBuilder.plannedSession(m)).phase })
    }

    @Test fun heartIsTheLatestReading() {
        val m = model()
        val hr = m.copy(snapshot = m.snapshot.copy(hrToday = listOf(HrSample(at(9), 70), HrSample(at(10), 64))))
        assertEquals(64, TodayBuilder.today(hr, false).heartBpm)
        assertNull(TodayBuilder.today(m, false).heartBpm)
    }

    @Test fun whyPutsAHardYesterdayOnTheLegsRow() {
        val m = model().copy(easePts = 100)
        val w = TodayBuilder.why(m)
        assertEquals("900 pts today, usual 1,000", w.budgetLine)
        assertEquals("100 pts lower than usual: yesterday went over budget.", w.summary)
        val legs = w.contributors.first { it.title == "Legs" }
        assertEquals("Over budget yesterday, so ease in", legs.value)
        assertEquals(-100, legs.delta)
        assertTrue(w.contributors.filter { it.title != "Legs" }.all { it.delta == 0 })
        assertEquals("Your budget goes back to usual tomorrow if today stays inside it.", w.foot)
        assertEquals(-100, TodayBuilder.today(m, false).usualDeltaPts)
        // the Now screen says it too
        assertEquals(w.summary, TodayBuilder.today(m, false).usualNote)
        assertEquals("", TodayBuilder.today(model(), false).usualNote)
    }

    @Test fun whySplitsTheCutBetweenRecoveryAndYesterday() {
        val w = TodayBuilder.why(model(recovery = RecoveryRead(setOf(Flag.SHORT_SLEEP), Level.LIGHTER, 0.9, null)).copy(easePts = 90))
        // (900 + 90) / 0.9 = 1,100 usual: 110 for the short night, 90 for yesterday
        assertEquals(1100, w.usualPts)
        assertEquals(listOf(-110, 0, 0, -90), w.contributors.map { it.delta })
    }

    @Test fun whyNamesSeveralShortNights() {
        fun why(run: Int, vararg flags: Flag, mult: Double) =
            TodayBuilder.why(model(recovery = RecoveryRead(flags.toSet(), Level.LIGHTER_PLUS, mult, null, shortNights = run)))
        val all = why(4, Flag.SHORT_SLEEP, Flag.SHORT_NIGHTS, mult = 0.8)
        assertEquals("230 pts lower than usual: your last 4 nights were all short.", all.summary)
        assertEquals(listOf(-230, 0, 0, 0), all.contributors.map { it.delta })
        assertEquals("7h 20, 25 min short of need. Your last 4 nights were all short", all.contributors[0].value)
        assertEquals("Two nights in a row within an hour of your need bring your budget back to usual.", all.foot)
        // last night was fine, so the cut is put on the nights before it
        assertEquals("100 pts lower than usual: 3 of your last 4 nights were short.", why(3, Flag.SHORT_NIGHTS, mult = 0.9).summary)
        // two sleep flags take two shares, and the footer promises nothing while another signal is off
        val mixed = why(3, Flag.SHORT_SLEEP, Flag.SHORT_NIGHTS, Flag.RHR_HIGH, mult = 0.7)
        assertEquals(listOf(-260, 0, -130, 0), mixed.contributors.map { it.delta })
        assertEquals("", mixed.foot)
    }
}
