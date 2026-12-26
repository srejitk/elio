package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.screens.week.selectedTile
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class WeekBuilderTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 10, 22) // Thursday
    private val now = Instant.parse("2026-10-22T10:00:00Z")
    private val profile = Profile(35, true, 70.0)
    private val tt = ActivitySession("a", Activity.TABLE_TENNIS, Instant.parse("2026-10-22T19:00:00Z"), null, Source.ELIO)

    private fun model(left: Int = 292, lastSync: Instant? = Instant.parse("2026-10-22T06:58:00Z"), level: Level = Level.NORMAL, spent: Int = 0, sessions: List<ActivitySession> = emptyList()): DayModel {
        val snap = DaySnapshot(date, zone, now, profile, emptyList(), emptyList(), emptyList(), sessions, emptyList(), emptyList(),
            emptyList(), null, null, lastSync)
        return DayModel(snap, listOf(SleepDay(date, null, emptyList(), 470, 3.0)), null, 7.5, 0.0,
            RecoveryRead(emptySet(), level, 1.0, null), HrParams(60.0, 180.0, true), 560, false, sessions, spent,
            null, Instant.parse("2026-10-22T22:45:00Z"), emptyList(), emptyList(), null, 0.0,
            DayPlan(Directive.PUSH, left, emptyList(), emptyList()), 14)
    }

    private fun live(paused: Boolean = false, strap: Boolean = true, bpm: Int? = 150, seen: Boolean = strap) =
        LiveSnapshot(tt, paused, strap, bpm, 1440, 210, listOf(0, 0, 0, 0, 0), strapSeen = seen)

    private fun review(avg: Int? = 425, bedOnTarget: Int? = 4, focus: Focus = Focus.KEEP_GOING) =
        WeekReview(avg, 480, bedOnTarget, 7, 20, -2.0, null, 3, focus)

    private val bed = LocalTime.of(23, 0)
    private val lo = LocalTime.of(22, 45)

    @Test fun coachingRows() {
        val r = review().copy(avgDeltaMin = 18, bedMedianMin = 1390, wakeMedianMin = 425, wakeSdMin = 20)
        assertEquals(listOf("Sleep" to "7h 05 avg \u00b7 need 8h 00 \u00b7 +18 min vs last week", "Bedtime" to "4 of 7 within 15 min of your 23:00 target",
            "Usually in bed, last 7 nights" to "23:10 \u00b1 20 min", "Usually up, last 7 nights" to "07:05 \u00b1 20 min",
            "Resting heart" to "2 bpm lower than last week", "Workouts" to "3"), WeekBuilder.coachingRows(r, bed))
    }

    @Test fun noTargetNoBedtimeRow() {
        val rows = WeekBuilder.coachingRows(review(bedOnTarget = null), null)
        assertTrue(rows.none { it.first == "Bedtime" })
        assertTrue(WeekBuilder.coachingRows(review(), null).none { it.first == "Bedtime" })
    }

    @Test fun deltaWording() {
        assertEquals("+18 min vs last week", WeekBuilder.deltaText(18))
        assertEquals("-1h 05 vs last week", WeekBuilder.deltaText(-65))
        assertEquals("same as last week", WeekBuilder.deltaText(3))
        assertEquals("23:10 \u00b1 25 min", WeekBuilder.typicalText(1390, 25))
        assertEquals("23:10", WeekBuilder.typicalText(1390, null))
        assertEquals("23:10", WeekBuilder.typicalText(1390, 1))
    }

    @Test fun headlineBranches() {
        assertEquals("Sleep averages 40 min under your need", WeekBuilder.headline(review(avg = 440)))
        assertEquals("Sleep averages 55 min under your need", WeekBuilder.headline(review(avg = 425)))
        assertEquals("Sleep averages 1h 00 over your need", WeekBuilder.headline(review(avg = 540)))
        assertEquals("Sleep averages about what you need", WeekBuilder.headline(review(avg = 470)))
        // no history: no sleep at all, then one night
        assertEquals("No sleep recorded in the last 7 days", WeekBuilder.headline(review(avg = null).copy(nightsCounted = 0)))
        assertEquals("Only 1 night recorded so far", WeekBuilder.headline(review().copy(nightsCounted = 1)))
        assertEquals("Only 2 nights recorded so far", WeekBuilder.headline(review().copy(nightsCounted = 2)))
    }

    @Test fun wentWellPicksOneSpecificPositive() {
        val ok = review(avg = 470)
        assertEquals("Sleep averaged 7h 50 against a need of 8h 00, up 18 min on last week",
            WeekBuilder.wentWell(ok.copy(avgDeltaMin = 18), bed))
        assertEquals("Sleep averaged 7h 50 against a need of 8h 00", WeekBuilder.wentWell(ok, bed))
        // short sleep: the next positive in line
        val short = review(avg = 400, bedOnTarget = 5)
        assertEquals("Within 15 min of your 23:00 target bedtime on 5 of 7 nights", WeekBuilder.wentWell(short, bed))
        assertEquals("Bedtime held within 20 min", WeekBuilder.wentWell(short.copy(bedOnTarget = 1), bed))
        val noBed = short.copy(bedOnTarget = null, bedSdMin = 40)
        assertEquals("Resting heart rate is 2 bpm lower than last week", WeekBuilder.wentWell(noBed, null))
        assertEquals("HRV is up 4 ms on last week", WeekBuilder.wentWell(noBed.copy(rhrDelta = null, hrvDelta = 4.0), null))
        assertEquals("3 sessions this week", WeekBuilder.wentWell(noBed.copy(rhrDelta = null), null))
        assertEquals("Sleep is up 20 min on last week", WeekBuilder.wentWell(noBed.copy(rhrDelta = null, workouts = 1, avgDeltaMin = 20), null))
        assertEquals("7 nights recorded", WeekBuilder.wentWell(noBed.copy(rhrDelta = null, workouts = 1), null))
    }

    @Test fun wentWellWithNoHistory() {
        assertEquals("", WeekBuilder.wentWell(review(avg = null).copy(nightsCounted = 0, workouts = 1), null))
        assertEquals("3 sessions this week", WeekBuilder.wentWell(review(avg = null).copy(nightsCounted = 0), null))
        assertEquals("1 night recorded", WeekBuilder.wentWell(review().copy(nightsCounted = 1), bed))
    }

    @Test fun toImproveGivesOneConcreteAction() {
        assertEquals("Add 1h 20 a night: aim for your 23:00 target bedtime on 5 of 7 nights.",
            WeekBuilder.toImprove(review(avg = 400, focus = Focus.SLEEP_MORE), bed, lo))
        assertEquals("Aim for your 23:00 target bedtime on 5 of 7 nights. You made it on 2.",
            WeekBuilder.toImprove(review(bedOnTarget = 2, focus = Focus.HIT_BEDTIME), bed, lo))
        assertEquals("Aim for bed by 22:45 on 5 of 7 nights.",
            WeekBuilder.toImprove(review(bedOnTarget = null, focus = Focus.HIT_BEDTIME), null, lo))
        assertEquals("Keep bedtime within 30 min of 22:45 on 5 of 7 nights. It moved \u00b1 20 min.",
            WeekBuilder.toImprove(review(focus = Focus.STEADY_BEDTIME), bed, lo))
        assertEquals("Fit in 3 sessions. You did 1.", WeekBuilder.toImprove(review(focus = Focus.MOVE_MORE).copy(workouts = 1), bed, lo))
        assertEquals("Fit in 3 sessions. You did none.", WeekBuilder.toImprove(review(focus = Focus.MOVE_MORE).copy(workouts = 0), bed, lo))
        assertEquals("Good week. Keep your routine.", WeekBuilder.toImprove(review(focus = Focus.KEEP_GOING), bed, lo))
    }

    @Test fun toImproveWithNoHistoryNeverNagsAboutSleep() {
        assertEquals("Wear your strap to bed so Elio can read your sleep.",
            WeekBuilder.toImprove(review(avg = null, focus = Focus.KEEP_GOING).copy(nightsCounted = 0), bed, lo))
        // one night of short sleep must not claim a pattern
        assertEquals("Wear your strap for 3 nights to see a trend.",
            WeekBuilder.toImprove(review(avg = 300, focus = Focus.SLEEP_MORE).copy(nightsCounted = 1), bed, lo))
    }

    @Test fun coachingUiIsVerdictFirst() {
        val ui = WeekBuilder.coachingUi(review(avg = 425, focus = Focus.SLEEP_MORE), bed, lo)
        assertEquals("Sleep averages 55 min under your need", ui.title)
        assertEquals("Add 55 min a night: aim for your 23:00 target bedtime on 5 of 7 nights.", ui.focus)
        assertFalse(ui.wentWell.isEmpty())
        val all = (listOf(ui.title, ui.focus, ui.wentWell) + ui.rows.map { it.second }).joinToString(" ").lowercase()
        assertFalse(all.contains("last 7 days"))
        assertFalse(all.contains("bad") || all.contains("poor") || all.contains("score") || all.contains("streak"))
    }

    // ---- points verdict

    @Test fun usualPtsNeedsTwoCompleteWeeks() {
        val mon = LocalDate.of(2026, 10, 19)
        val stored = (1..4).flatMap { w -> (0..6).map { mon.minusWeeks(w.toLong()).plusDays(it.toLong()) to 100 * w } }.toMap()
        // first 3 days: weeks of 100,200,300,400 per day -> 750 avg
        assertEquals(750, WeekBuilder.usualPts(mon, 3, stored))
        assertNull(WeekBuilder.usualPts(mon, 0, stored))
        // only one earlier week stored
        assertNull(WeekBuilder.usualPts(mon, 3, stored.filterKeys { it.isAfter(mon.minusWeeks(2)) }))
        // a week with a missing day does not count
        val gap = stored - mon.minusWeeks(1).plusDays(1) - mon.minusWeeks(2).plusDays(2)
        assertEquals(1050, WeekBuilder.usualPts(mon, 3, gap))
    }

    @Test fun verdictAgainstUsual() {
        assertEquals("on your usual pace", WeekBuilder.ptsVerdict(480, 500, null, 700, true))
        assertEquals("ahead of your usual by 120 pts", WeekBuilder.ptsVerdict(620, 500, null, 700, true))
        assertEquals("behind your usual by 1,200 pts", WeekBuilder.ptsVerdict(800, 2000, null, 900, true))
        assertEquals("about your usual", WeekBuilder.ptsVerdict(1980, 2000, null, 1980, false))
        // the usual wins over pace when both exist
        assertEquals("on your usual pace", WeekBuilder.ptsVerdict(500, 500, 100, 5000, true))
    }

    @Test fun verdictAgainstPaceWhenNoHistory() {
        assertEquals("on pace", WeekBuilder.ptsVerdict(0, null, 1000, 950, true))
        assertEquals("ahead of pace by 300 pts", WeekBuilder.ptsVerdict(0, null, 1000, 1300, true))
        assertEquals("behind pace by 600 pts", WeekBuilder.ptsVerdict(0, null, 1000, 400, true))
    }

    @Test fun verdictWithNoBasisIsHonest() {
        assertEquals("Not enough history yet", WeekBuilder.ptsVerdict(0, null, null, 183, true))
        // a day-one pace near zero is not a basis
        assertEquals("Not enough history yet", WeekBuilder.ptsVerdict(0, null, 20, 183, true))
        assertEquals("Not enough history yet", WeekBuilder.ptsVerdict(0, null, null, 183, false))
    }

    @Test fun weekLineUsesStoredHistoryThroughYesterday() {
        val mon = LocalDate.of(2026, 10, 19)
        val run = ActivitySession("r", Activity.RUN, utc("2026-10-19T18:00:00Z"), utc("2026-10-19T18:45:00Z"), Source.ZEPP, 850)
        val med = ActivitySession("w", Activity.WALK, utc("2026-10-20T08:00:00Z"), utc("2026-10-20T08:30:00Z"), Source.ZEPP, 100)
        val hist = mapOf(mon to listOf(run), mon.plusDays(1) to listOf(med))
        // Mon..Wed of the 4 weeks before: 300 each day -> 900 usual; this week through Wed is 950
        val stored = (1..4).flatMap { w -> (0..6).map { mon.minusWeeks(w.toLong()).plusDays(it.toLong()) to 300 } }.toMap()
        val w = WeekBuilder.week(model(), hist, dailyPts = stored)
        assertTrue(w.line, w.line.startsWith("950 pts spent so far \u00b7 "))
        assertTrue(w.line, w.line.endsWith("on your usual pace"))
        val ahead = WeekBuilder.week(model(), hist, dailyPts = stored.mapValues { 100 })
        assertTrue(ahead.line, ahead.line.endsWith("ahead of your usual by 650 pts"))
        val behind = WeekBuilder.week(model(), hist, dailyPts = stored.mapValues { 500 })
        assertTrue(behind.line, behind.line.endsWith("behind your usual by 550 pts"))
    }

    @Test fun weekLineFallsBackToPaceThenToNoHistory() {
        val noBudget = WeekBuilder.week(model(), emptyMap())
        // only today's budget is known (560); 3.42 days elapsed -> 1,913 expected, 0 spent
        assertEquals("0 pts spent so far \u00b7 behind pace by 1,913 pts", noBudget.line)
        val none = WeekBuilder.week(model(), emptyMap(), LocalDate.of(2026, 10, 13))
        assertEquals("0 pts spent \u00b7 Not enough history yet", none.line)
    }

    @Test fun onlyCurrentWeek() {
        val past = WeekBuilder.week(model(), emptyMap(), LocalDate.of(2026, 10, 15))
        assertNull(past.coaching)
    }

    @Test fun currentWeekHasCard() {
        assertNotNull(WeekBuilder.week(model(), emptyMap()).coaching)
    }

    @Test fun weekMonStart() {
        val past = ActivitySession("p", Activity.RUN, Instant.parse("2026-10-19T18:00:00Z"), Instant.parse("2026-10-19T18:55:00Z"), Source.ZEPP, 720)
        val w = WeekBuilder.week(model(), mapOf(LocalDate.of(2026, 10, 19) to listOf(past)))
        // Mon..Thu: the days after today fold into one upcoming row (usual budget is today's 560, no past budgets)
        assertEquals(4, w.days.size)
        assertEquals(UpcomingUi("Fri\u2013Sun open", "usual budget 560 pts \u00b7 bed by 22:45"), w.upcoming)
        assertEquals(LocalDate.of(2026, 10, 19), w.days[0].date)
        assertEquals("Mon", w.days[0].label)
        assertEquals(1, w.days[0].rows.size)
        assertTrue(w.days[3].isToday)
        assertEquals("22:45", w.days[3].bedtime)
    }

    @Test fun liveEaseOffAt85PercentOfLeft() {
        val s = WeekBuilder.live(model(left = 400), live())
        assertEquals(340, s.easeOffPts)
        assertEquals(190, s.leftPts) // 400 at the start, 210 spent
        assertEquals(400, s.spentPts + s.leftPts)
        assertEquals("Table tennis", s.title)
        assertEquals(LiveMode.LIVE, s.mode)
        assertEquals(4, s.zone)
        assertEquals("Hard but fine. Keep it here.", s.guidance)
    }

    @Test fun livePlanStaysFixedWhileSessionRuns() {
        // the model's points left do not move until the session ends, so the total must not grow as points are spent
        val a = WeekBuilder.live(model(left = 300), live().copy(spentPts = 10))
        val b = WeekBuilder.live(model(left = 300), live().copy(spentPts = 120))
        assertEquals(300, a.spentPts + a.leftPts)
        assertEquals(300, b.spentPts + b.leftPts)
        assertEquals(255, a.easeOffPts)
        assertEquals(255, b.easeOffPts)
        assertFalse(a.title.contains("live"))
        assertEquals(1240, WeekBuilder.live(model(), live(), steps = 1240).steps)
    }

    @Test fun liveRibbonSplitsSpentPtsByZone() {
        val runs = listOf(ZoneRun(1, 0.0, 600.0, 10.0), ZoneRun(3, 600.0, 840.0, 30.0))
        val s = WeekBuilder.live(model(left = 400), live().copy(runs = runs))
        assertEquals(listOf(1, 3), s.ribbon.map { it.zone })
        assertEquals(210f, s.ribbon.sumOf { it.pts.toDouble() }.toFloat(), 0.01f)
        assertNotNull(s.easeOffMin)
    }

    @Test fun liveForecastOnlyWhileTheStrapFeedsIt() {
        val runs = listOf(ZoneRun(3, 0.0, 1440.0, 40.0))
        assertNotNull(WeekBuilder.live(model(left = 400), live().copy(runs = runs)).easeOffMin)
        assertNull(WeekBuilder.live(model(left = 400), live(paused = true).copy(runs = runs)).easeOffMin)
        assertNull(WeekBuilder.live(model(left = 400), live(strap = false, bpm = null, seen = true).copy(runs = runs)).easeOffMin)
    }

    @Test fun liveSaysEaseOffPastTheLine() {
        // 292 left: ease off at 248
        assertEquals("Ease off now. You've reached today's line.", WeekBuilder.live(model(), live().copy(spentPts = 250)).guidance)
        assertEquals("Ease off soon. About 2 min at this pace.", WeekBuilder.liveGuidance("Hard but fine. Keep it here.", 4, 2, false))
        assertEquals("Paused. Points stop while you rest.", WeekBuilder.liveGuidance("Paused. Points stop while you rest.", null, 2, true))
    }

    @Test fun costLineClaimsOnlyWhatTheHeartRateShows() {
        val easy = listOf(900, 300, 0, 0, 0)
        assertEquals("Too short to say much. Almost nothing counted.", WeekBuilder.costLine(40, 1, 100, 380, listOf(40, 0, 0, 0, 0)))
        assertEquals("That went 20 pts past today's budget. Keep the evening easy and sleep on time.", WeekBuilder.costLine(1200, 100, 300, 380, easy))
        assertEquals("That used the rest of today. Keep the evening easy.", WeekBuilder.costLine(1200, 80, 300, 380, easy))
        assertEquals("Heart rate missed most of it, so these points are estimated from time. 200 pts left today.",
            WeekBuilder.costLine(1200, 80, 100, 380, listOf(60, 0, 0, 0, 0)))
        assertEquals("12 min in zones 3–5 counts as a real effort. 200 pts left today.",
            WeekBuilder.costLine(1200, 80, 100, 380, listOf(300, 180, 400, 320, 0)))
        assertEquals("Mostly zone 1, an easy load. 200 pts left today.", WeekBuilder.costLine(1200, 80, 100, 380, easy))
        assertEquals("Mostly zone 3. 200 pts left today.", WeekBuilder.costLine(1200, 80, 100, 380, listOf(100, 100, 500, 0, 0)))
    }

    @Test fun leftLineSaysHowFarPastTheBudget() {
        assertEquals("32 left today", WeekBuilder.leftLine(32, -32))
        assertEquals("0 left today", WeekBuilder.leftLine(0, 0))
        assertEquals("188 past today", WeekBuilder.leftLine(0, 188))
    }

    @Test fun afterCarriesLanesAndCost() {
        val s = ActivitySession("w", Activity.WALK, now.minusSeconds(600), now, Source.ELIO, 24)
        val hr = (0L until 600L step 5).map { HrSample(now.minusSeconds(600 - it), 110) }
        val a = WeekBuilder.after(model(spent = 124, sessions = listOf(s)), s, listOf(600, 0, 0, 0, 0), hr)
        assertEquals(600, a.durationSec)
        assertEquals(listOf(600, 0, 0, 0, 0), a.zoneSecs)
        assertTrue(a.trace.isNotEmpty() && a.trace.all { it.bpm == 110 })
        assertEquals(5, a.zoneBpm!!.size)
        val cost = a.cost!!
        assertEquals(100, cost.earlierPts) // 124 spent today, 24 of it this walk
        assertEquals(24f, cost.slices.sumOf { it.pts.toDouble() }.toFloat(), 0.01f)
        assertEquals(listOf(1), cost.slices.map { it.zone })
    }

    @Test fun afterWithoutHrCostsAsOneEstimate() {
        val s = ActivitySession("w", Activity.WALK, now.minusSeconds(600), now, Source.ELIO, 10)
        val cost = WeekBuilder.after(model(), s, List(5) { 0 }).cost!!
        assertEquals(listOf(RibbonSlice(0, 10f)), cost.slices)
    }

    @Test fun afterOnAnotherDayHasNoCost() {
        val s = ActivitySession("w", Activity.WALK, now.minus(Duration.ofDays(2)), now.minus(Duration.ofDays(2)).plusSeconds(600), Source.ELIO, 10)
        assertNull(WeekBuilder.after(model(), s, List(5) { 0 }).cost)
    }

    @Test fun livePlanAndZonesForTheDial() {
        val s = WeekBuilder.live(model(left = 300), live().copy(spentPts = 340))
        assertEquals(300, s.planPts) // spending past the plan does not move it
        assertEquals(0, s.leftPts)
        assertEquals("Ease off now. 40 pts past the plan for this session.", s.guidance)
        assertEquals(5, s.zoneBpm!!.size)
    }

    @Test fun afterCarriesSteps() {
        val s = ActivitySession("w", Activity.WALK, now.minusSeconds(660), now, Source.ELIO, 24)
        assertEquals(1830, WeekBuilder.after(model(), s, listOf(11, 0, 0, 0, 0), steps = 1830).steps)
        assertNull(WeekBuilder.after(model(), s, listOf(11, 0, 0, 0, 0)).steps)
    }

    @Test fun guidanceByZone() {
        assertEquals("Easy. Lift it if you like.", WeekBuilder.live(model(), live(bpm = 100)).guidance)
        assertEquals("Very hard. Ease off soon.", WeekBuilder.live(model(), live(bpm = 175)).guidance)
    }

    @Test fun strapLostMode() {
        // a strap that connected and then dropped is lost
        val lost = WeekBuilder.live(model(), live(strap = false, bpm = null, seen = true))
        assertEquals(LiveMode.STRAP_LOST, lost.mode)
        assertEquals("Strap lost. Points are estimated.", lost.guidance)
        assertTrue(lost.tips.contains("Strap not found"))
        assertEquals(LiveMode.PAUSED, WeekBuilder.live(model(), live(paused = true, strap = false, seen = true)).mode)
    }

    @Test fun neverConnectedStrapIsNotLost() {
        val none = WeekBuilder.live(model(), live(strap = false, bpm = null, seen = false))
        assertEquals(LiveMode.LIVE, none.mode)
        assertEquals("No strap. Points are estimated.", none.guidance)
        assertTrue(none.tips.none { it.startsWith("Strap") })
        assertTrue(none.zonesPending)
        // dropped before it sent a single sample is still a strap that was there
        val dropped = WeekBuilder.live(model(), live(strap = false, bpm = null, seen = true))
        assertEquals(LiveMode.STRAP_LOST, dropped.mode)
        assertFalse(dropped.zonesPending)
    }

    @Test fun zonesPendingOnlyWithoutStrapAndWithoutZoneTime() {
        assertTrue(WeekBuilder.live(model(), live(strap = false, bpm = null, seen = false)).zonesPending)
        assertFalse(WeekBuilder.live(model(), live(strap = true)).zonesPending)
        // the strap dropped out after zone time accrued: the band has something to show
        assertFalse(WeekBuilder.live(model(), live(strap = false, bpm = null, seen = false).copy(zoneSeconds = listOf(0, 40, 0, 0, 0))).zonesPending)
    }

    @Test fun strapHeartRateWritePermissionHasItsOwnLabel() {
        val read = "android.permission.health.READ_HEART_RATE"
        val write = "android.permission.health.WRITE_HEART_RATE"
        val hc = WeekBuilder.healthConnect(true, setOf(read), setOf(read), null, setOf(write))
        assertTrue(hc.allGranted)
        assertEquals(listOf("Heart rate", "Strap heart rate"), hc.rows.map { it.label })
        assertEquals(listOf(true, false), hc.rows.map { it.granted })
    }

    @Test fun afterOutlookIsOneSessionSpecificCard() {
        val easy = ActivitySession("e", Activity.WALK, now.minusSeconds(3600), now, Source.ELIO, 30)
        // morning, easy: no late note, just the bedtime and an open tomorrow
        assertEquals(listOf("Bed by 22:45 for 7h 30 of sleep.", "Tomorrow is open."), WeekBuilder.after(model(), easy, listOf(1800, 1800, 0, 0, 0)).outlook)
        // ended 2h45 before bed, hard: late-effort and caffeine note, easy tomorrow
        val late = ActivitySession("l", Activity.TABLE_TENNIS, tt.start, tt.start.plusSeconds(3000), Source.ELIO, 548)
        val o = WeekBuilder.after(model(), late, listOf(360, 1080, 1320, 1740, 0)).outlook
        assertEquals(3, o.size)
        assertTrue(o[0].contains("skip caffeine"))
        assertEquals("You did a lot today, so keep tomorrow easy.", o[2])
        // low recovery wins for tomorrow; easy late finish says so
        val low = WeekBuilder.after(model(level = Level.LIGHTER), late, listOf(2400, 600, 0, 0, 0)).outlook
        assertTrue(low[0].startsWith("You finished close to bed"))
        assertEquals("Recovery is low, so keep tomorrow easy.", low[2])
    }

    @Test fun afterTonightLine() {
        val s = ActivitySession("a", Activity.TABLE_TENNIS, tt.start, tt.start.plusSeconds(3000), Source.ELIO, 548)
        val a = WeekBuilder.after(model(), s, listOf(360, 1080, 1320, 1740, 0))
        assertEquals("Bed by 22:45 for 7h 30 of sleep.", a.outlook[1])
        assertEquals(listOf(6, 18, 22, 29, 0), a.zoneMinutes)
        assertEquals(548, a.spentPts)
        assertEquals("292 left today", a.planLine)
        assertNull(a.peakBpm)
        assertEquals("50 min · no heart rate recorded", a.summaryLine)
    }

    @Test fun afterSummaryIsDurationAndAverageHrNotZonesAgain() {
        val s = ActivitySession("z", Activity.TABLE_TENNIS, tt.start, tt.start.plusSeconds(3601), Source.ZEPP, 170)
        val hr = listOf(
            HrSample(tt.start.minusSeconds(60), 190), // before the session: ignored
            HrSample(tt.start.plusSeconds(60), 100), HrSample(tt.start.plusSeconds(120), 132),
            HrSample(tt.start.plusSeconds(180), 150),
        )
        val a = WeekBuilder.after(model(), s, List(5) { 0 }, hr)
        assertEquals(150, a.peakBpm)
        assertEquals("1h 00 · avg 127 bpm", a.summaryLine)
        assertEquals(60, a.durationMin)
        assertEquals(127, a.avgBpm)
        assertEquals("Duration", a.durationLabel)
        assertFalse(a.summaryLine.contains("zones"))
        assertEquals("Table tennis done", a.title)
    }

    @Test fun meditationModes() {
        assertEquals(MeditationMode.READY, WeekBuilder.meditation(300, 300, null, null).mode)
        assertEquals(MeditationMode.RUNNING, WeekBuilder.meditation(300, 120, 78, 70).mode)
        val f = WeekBuilder.meditation(300, 0, 78, 64)
        assertEquals(MeditationMode.FINISHED, f.mode)
        assertEquals("Heart rate down from 78 to 64.", f.line)
    }

    @Test fun meditationEndedEarlyIsFinishedAndKeepsWhatWasLeft() {
        val e = WeekBuilder.meditation(600, 480, null, null, ended = true)
        assertEquals(MeditationMode.FINISHED, e.mode)
        assertEquals(480, e.remainingSec)
        assertEquals("Heart rate down from 72 to 64.", WeekBuilder.meditation(600, 480, 72, 64, ended = true).line)
    }

    @Test fun activityMeterReadsHoursPastSixtyMinutes() {
        // a 125-minute walk at 3 pts/min: moderate, so every minute counts once
        val now = Instant.parse("2026-10-22T12:00:00Z")
        val a = WeekBuilder.activityMeter(listOf(act(Activity.WALK, 8, 125, 375)), now, utc, current = true, daysLeft = 5)
        assertEquals(125, a.minutes)
        assertEquals("2h 05 of 2h 30", a.line)
    }

    @Test fun settingsSayWhenBackgroundSyncStopped() {
        val m = model()
        val denied = m.copy(snapshot = m.snapshot.copy(lastSync = LastSync(SyncResult.DENIED, Instant.parse("2026-10-22T06:00:00Z"))))
        assertEquals("Background sync paused", WeekBuilder.settings(profile, denied).hcLine)
        val ok = m.copy(snapshot = m.snapshot.copy(lastSync = LastSync(SyncResult.OK, Instant.parse("2026-10-22T06:00:00Z"))))
        assertEquals("Synced 06:58", WeekBuilder.settings(profile, ok).hcLine)
        val req = setOf("android.permission.health.READ_SLEEP")
        assertEquals("Last background sync didn’t finish",
            WeekBuilder.healthConnect(true, req, req, null, background = LastSync(SyncResult.FAILED, Instant.EPOCH)).background)
        assertEquals("", WeekBuilder.healthConnect(true, req, req, null).background)
    }

    @Test fun settingsAndHealthConnect() {
        assertEquals("0.1", WeekBuilder.settings(profile, null).version)
        assertEquals("Not synced yet", WeekBuilder.settings(profile, null).hcLine)
        assertEquals("Synced 06:58", WeekBuilder.settings(profile, model()).hcLine)
        val req = setOf("android.permission.health.READ_HEART_RATE", "android.permission.health.READ_SLEEP")
        val hc = WeekBuilder.healthConnect(true, setOf("android.permission.health.READ_SLEEP"), req, null)
        assertFalse(hc.allGranted)
        assertEquals(listOf("Heart rate", "Sleep"), hc.rows.map { it.label })
        assertEquals("Not synced yet", hc.lastSync)
        assertTrue(WeekBuilder.healthConnect(true, req, req, null).allGranted)
        val opt = setOf("android.permission.health.READ_HEIGHT")
        val withOpt = WeekBuilder.healthConnect(true, req, req, null, opt)
        assertTrue(withOpt.allGranted)
        assertEquals(3, withOpt.rows.size)
        assertFalse(withOpt.rows.single { it.label == "Height" }.granted)
        assertTrue(withOpt.rows.single { it.label == "Height" }.optional)
        assertFalse(withOpt.rows.any { it.label == "Sleep" && it.optional })
        val mind = WeekBuilder.healthConnect(true, req, req, null,
            setOf("android.permission.health.WRITE_MINDFULNESS", "android.permission.health.READ_MINDFULNESS"))
        assertTrue(mind.allGranted) // optional permissions never make the connection "not allowed"
        assertEquals(2, mind.rows.count { it.label == "Mindfulness" && it.optional && !it.granted })
        // where Health Connect cannot take mindfulness, the page shows no row for it
        val req2 = io.github.srejitk.elio.data.HealthConnectSource.REQUIRED
        val shown = WeekBuilder.healthConnect(true, req2, req2, null, io.github.srejitk.elio.data.HealthConnectSource.optionalFor(true))
        val hidden = WeekBuilder.healthConnect(true, req2, req2, null, io.github.srejitk.elio.data.HealthConnectSource.optionalFor(false))
        assertEquals(2, shown.rows.count { it.label == "Mindfulness" })
        assertEquals(0, hidden.rows.count { it.label == "Mindfulness" })
        assertEquals(shown.rows.size - 2, hidden.rows.size)
    }

    @Test fun dayDetail() {
        val d = WeekBuilder.day(model(), LocalDate.of(2026, 10, 22), emptyList())
        assertEquals("Thursday 22 October", d.title)
        assertEquals("Slept 7h 50", d.sleepLine)
        assertEquals("0 pts spent of 560 budget", d.ptsLine)
    }

    @Test fun selectedTileFollowsFlag() {
        val past = LocalDate.of(2026, 10, 21)
        val state = WeekBuilder.day(model(), past, emptyList())
        assertEquals(1, state.strip.count { it.selected })
        val flagged = state.strip.single { it.selected }
        assertEquals(past, flagged.date)
        assertFalse(flagged.today)
        assertEquals(state.strip.indexOf(flagged), selectedTile(state))

        val todayState = WeekBuilder.day(model(), date, emptyList())
        assertEquals(1, todayState.strip.count { it.selected })
        assertTrue(todayState.strip.single { it.selected }.today)
        assertEquals(-1, selectedTile(todayState))
    }

    @Test fun weekPagingTitlesAndRange() {
        val cur = WeekBuilder.week(model(), emptyMap())
        assertEquals("This week", cur.title)
        assertEquals("19–25 Oct", cur.range)
        assertEquals(LocalDate.of(2026, 10, 19), cur.monday)
        assertFalse(cur.hasNext)
        val last = WeekBuilder.week(model(), emptyMap(), LocalDate.of(2026, 10, 14))
        assertEquals("Last week", last.title)
        assertTrue(last.hasNext)
        assertTrue(last.days.none { it.isToday })
        assertNull(last.upcoming)
        val old = WeekBuilder.week(model(), emptyMap(), LocalDate.of(2026, 10, 1))
        assertEquals("Week of 28 Sep", old.title)
        assertEquals("28 Sep – 4 Oct", old.range)
        assertEquals(LocalDate.of(2026, 9, 28), old.days[0].date)
        // a future week clamps to this one
        assertEquals("This week", WeekBuilder.week(model(), emptyMap(), LocalDate.of(2026, 11, 2)).title)
    }

    @Test fun pastWeekTotalsFromHistory() {
        val run = ActivitySession("p", Activity.RUN, Instant.parse("2026-10-13T18:00:00Z"), Instant.parse("2026-10-13T18:55:00Z"), Source.ZEPP, 720)
        val w = WeekBuilder.week(model(), mapOf(LocalDate.of(2026, 10, 13) to listOf(run)), LocalDate.of(2026, 10, 13))
        assertEquals("720 pts spent \u00b7 Not enough history yet", w.line)
        assertEquals(1, w.days[1].rows.size)
    }

    @Test fun dayDetailPastWithGivenSleep() {
        val night = SleepDay(LocalDate.of(2026, 9, 7), null, emptyList(), 450, 3.0)
        val d = WeekBuilder.day(model(), LocalDate.of(2026, 9, 7), emptyList(), night)
        assertEquals("Monday 7 September", d.title)
        assertEquals("Slept 7h 30", d.sleepLine)
        assertEquals("0 pts spent", d.ptsLine)
        assertEquals("No sleep recorded", WeekBuilder.day(model(), LocalDate.of(2026, 9, 8), emptyList()).sleepLine)
    }

    @Test fun afterSourceLineOnlyForUnmappedZeppTypes() {
        val start = Instant.parse("2026-10-22T08:00:00Z")
        val z = ActivitySession("zepp-1", Activity.OTHER, start, start.plusSeconds(3600), Source.ZEPP, hcType = 0, hcTitle = "Workout 3")
        val a = WeekBuilder.after(model(), z, List(5) { 0 })
        assertTrue(a.canChangeActivity)
        assertEquals("From Zepp · Health Connect type 0 (OTHER_WORKOUT) · title \u201cWorkout 3\u201d", a.sourceLine)
        assertEquals("From Zepp · Health Connect type 999 · no title", WeekBuilder.sourceLine(z.copy(hcType = 999, hcTitle = " ")))
        // mapped types, Elio sessions and sessions without raw fields show nothing
        assertNull(WeekBuilder.sourceLine(z.copy(hcType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS)))
        assertNull(WeekBuilder.sourceLine(z.copy(hcType = null)))
        val h = WeekBuilder.after(model(), tt.copy(end = tt.start.plusSeconds(600)), List(5) { 0 })
        assertFalse(h.canChangeActivity)
        assertNull(h.sourceLine)
    }

    private fun utc(s: String) = Instant.parse(s)

    private fun act(a: Activity, startH: Int, min: Int, pts: Int, day: Int = 19, source: Source = Source.ELIO) =
        ActivitySession("s$startH$day$min", a, Instant.parse("2026-10-${day}T%02d:00:00Z".format(startH)),
            Instant.parse("2026-10-${day}T%02d:00:00Z".format(startH)).plusSeconds(min * 60L), source, pts)
    private val utc = ZoneOffset.UTC

    @Test fun activityMeterCountsByEffortAndKeepsStrengthSeparate() {
        val now = Instant.parse("2026-10-22T12:00:00Z")
        val sessions = listOf(
            act(Activity.RUN, 7, 30, 180), // 6 pts/min: vigorous, 60
            act(Activity.WALK, 18, 40, 40), // 1 pt/min: light, 0
            act(Activity.OTHER, 9, 30, 90, day = 20), // 3 pts/min: moderate, 30
            act(Activity.STRENGTH, 8, 45, 225, day = 20), // a muscle day, no minutes
            act(Activity.MEDITATION, 21, 10, 0), // rest block, never counts
            ActivitySession("e1", Activity.EVERYDAY, Instant.parse("2026-10-21T08:00:00Z"), Instant.parse("2026-10-21T17:00:00Z"),
                Source.ZEPP, 0, activeSec = 25 * 60), // 25 min in zone 2+
        )
        val a = WeekBuilder.activityMeter(sessions, now, utc, current = true, daysLeft = 5)
        assertEquals(115, a.minutes)
        assertEquals("1h 55 of 2h 30", a.line)
        assertEquals("35 min to go, about 7 min a day. Hard effort counts double.", a.hint)
        assertEquals(1, a.strengthDays)
        assertEquals("Strength: 1 of 2 days.", a.strengthLine)
        assertEquals(115f / 150f, a.progress, 0.001f)
    }

    @Test fun activityMeterWordsTargetReachedPastRangeAndFinishedWeeks() {
        val now = Instant.parse("2026-10-30T12:00:00Z")
        val reached = listOf(act(Activity.RUN, 7, 40, 240), act(Activity.RUN, 7, 40, 240, day = 21)) // 80 + 80
        assertEquals("Target reached. Up to 5h 00 adds a little more.", WeekBuilder.activityMeter(reached, now, utc, true, 2).hint)
        val lots = reached + listOf(act(Activity.RUN, 7, 60, 360, day = 22), act(Activity.RUN, 7, 40, 240, day = 23))
        assertEquals("Above the 150\u2013300 range. That is plenty.", WeekBuilder.activityMeter(lots, now, utc, true, 2).hint)
        assertEquals("2h 30 short of the target.", WeekBuilder.activityMeter(emptyList(), now, utc, false, 0).hint)
        assertEquals(0f, WeekBuilder.activityMeter(emptyList(), now, utc, true, 7).progress, 0f)
        // a short strength session is not a muscle day
        assertEquals(0, WeekBuilder.activityMeter(listOf(act(Activity.STRENGTH, 8, 5, 30)), now, utc, true, 3).strengthDays)
    }

    @Test fun weekCarriesTheActivityMeter() {
        val m = model(sessions = emptyList())
        val w = WeekBuilder.week(m, emptyMap())
        assertEquals(0, w.activity!!.minutes)
        assertNotNull(w.activity)
    }

    @Test fun weekRowsSayWhatHappened() {
        val d19 = LocalDate.of(2026, 10, 19)
        val d21 = LocalDate.of(2026, 10, 21)
        val run = ActivitySession("r", Activity.RUN, utc("2026-10-19T18:00:00Z"), utc("2026-10-19T18:45:00Z"), Source.ZEPP, 520)
        val med = ActivitySession("m", Activity.MEDITATION, utc("2026-10-19T21:30:00Z"), utc("2026-10-19T21:40:00Z"), Source.ELIO, 0)
        val tt = ActivitySession("t", Activity.TABLE_TENNIS, utc("2026-10-22T08:00:00Z"), utc("2026-10-22T09:00:00Z"), Source.ZEPP, 170)
        val mon = SleepDay(d19, SleepRecord(utc("2026-10-18T23:40:00Z"), utc("2026-10-19T07:05:00Z"), 430), emptyList(), 430, 3.0)
        val wed = SleepDay(d21, SleepRecord(utc("2026-10-21T02:14:00Z"), utc("2026-10-21T08:30:00Z"), 370), emptyList(), 370, 5.0)
        val base = model(sessions = listOf(tt), spent = 170)
        val m = base.copy(
            snapshot = base.snapshot.copy(stepsToday = 4123, nights = listOf(NightSignals(d19, 48.0, 55.0, null, null, 430))),
            recovery = base.recovery.copy(hrvRange = 52.0..66.0),
        )
        val extras = mapOf(
            d19 to DayExtras(mon, 9840, 900),
            LocalDate.of(2026, 10, 20) to DayExtras(null, null, 900),
            d21 to DayExtras(wed, 0, 900),
        )
        val w = WeekBuilder.week(m, mapOf(d19 to listOf(run, med), LocalDate.of(2026, 10, 22) to listOf(tt)), extras = extras)
        val monRow = w.days[0]
        assertEquals(520, monRow.spentPts)
        assertEquals(900, monRow.budgetPts)
        assertEquals(listOf(Segment(Activity.RUN, 520, false), Segment(null, 380, false)), monRow.segments)
        assertEquals(listOf("Run 45 min", "Meditation 10 min"), monRow.workouts.map { it.label })
        assertEquals("Slept 7h 10 · bed 23:40 · up 07:05", monRow.sleepLine)
        assertEquals("9,840 steps · HRV 48 ms, below your range · RHR 55", monRow.extraLine)
        assertNull(monRow.bedtime)
        // Tuesday: nothing recorded, but the budget still shows as reserve
        assertNull(w.days[1].sleepLine)
        assertNull(w.days[1].extraLine)
        assertEquals(listOf(Segment(null, 900, false)), w.days[1].segments)
        // zero steps say nothing
        assertNull(w.days[2].extraLine)
        val today = w.days[3]
        assertTrue(today.isToday)
        assertEquals(560, today.budgetPts)
        assertEquals("4,123 steps", today.extraLine)
        assertEquals("22:45", today.bedtime)
        assertEquals("690 of 3,260 pts so far \u00b7 behind pace by 2,095 pts", w.line)
        // meditation is not a workout: 45 min run + 60 min table tennis
        // 3 nights, but only 2 bedtimes: no "usual" from two unlike times
        assertEquals(listOf("2 workouts · 1h 45 active", "Avg sleep 7h 03, 27 min under your need"), w.summary)
        assertEquals(4, w.days.size)
        assertEquals("Fri\u2013Sun open", w.upcoming?.title)
    }

    @Test fun weekSummaryWithoutBudgetsOrSleep() {
        val w = WeekBuilder.week(model(), emptyMap(), LocalDate.of(2026, 10, 13))
        assertEquals("0 pts spent \u00b7 Not enough history yet", w.line)
        assertEquals(listOf("No workouts", "No sleep recorded"), w.summary)
        assertEquals("No workouts yet", WeekBuilder.week(model(), emptyMap()).summary[0])
    }

    @Test fun dayDetailHasNightPointsAndStats() {
        val d19 = LocalDate.of(2026, 10, 19)
        val run = ActivitySession("r", Activity.RUN, utc("2026-10-19T18:00:00Z"), utc("2026-10-19T18:55:00Z"), Source.ZEPP, 720)
        val night = SleepDay(d19, SleepRecord(utc("2026-10-18T23:00:00Z"), utc("2026-10-19T07:00:00Z"), 470), emptyList(), 470, 3.0)
        val base = model()
        val m = base.copy(snapshot = base.snapshot.copy(nights = listOf(NightSignals(d19, 61.0, 53.0, null, null, 470))))
        val d = WeekBuilder.day(m, d19, listOf(run), night, steps = 9840, budgetPts = 890)
        assertEquals("720 pts spent of 890 budget", d.ptsLine)
        assertEquals(720, d.spentPts)
        assertEquals(890, d.budgetPts)
        assertEquals(listOf(Segment(Activity.RUN, 720, false), Segment(null, 170, false)), d.segments)
        assertEquals("Night into Monday", d.nightTitle)
        assertEquals("7h 50", d.slept)
        assertEquals("23:00", d.bed)
        assertEquals("07:00", d.wake)
        assertEquals(listOf("Steps" to "9,840", "HRV" to "61 ms", "Resting heart" to "53 bpm"), d.stats)
        // today adds tonight's bedtime and falls back to the model's steps
        val t = WeekBuilder.day(base.copy(snapshot = base.snapshot.copy(stepsToday = 4123)), date, emptyList())
        assertEquals(listOf("Steps" to "4,123", "Bed by" to "22:45"), t.stats)
        assertNull(t.bed) // a night with no main record still shows its duration
        assertEquals("7h 50", t.slept)
    }

    @Test fun otherAppSessionsNameTheirAppAndCanBeRelabelled() {
        val start = Instant.parse("2026-10-21T08:00:00Z")
        val o = ActivitySession("hc-1", Activity.RUN, start, start.plusSeconds(1800), Source.OTHER, 200,
            hcType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, origin = "com.sec.android.app.shealth")
        val a = WeekBuilder.after(model(), o, List(5) { 0 })
        assertTrue(a.canChangeActivity)
        assertEquals("From Samsung Health", a.sourceLine)
        assertEquals("From Samsung Health · Health Connect type 0 (OTHER_WORKOUT) · no title",
            WeekBuilder.sourceLine(o.copy(hcType = 0, activity = Activity.OTHER)))
        val d = WeekBuilder.day(model(), LocalDate.of(2026, 10, 21), listOf(o))
        assertEquals("08:00 · 30 min · done · from Samsung Health", d.rows.single().subtitle)
    }

    @Test fun everydayActivityRowAndSummary() {
        val start = Instant.parse("2026-10-21T08:00:00Z")
        val e = ActivitySession("everyday-2026-10-21", Activity.EVERYDAY, start, start.plusSeconds(9 * 3600), Source.ELIO, 85, activeSec = 95 * 60)
        val d = WeekBuilder.day(model(), LocalDate.of(2026, 10, 21), listOf(e))
        assertEquals(SessionRowUi(e.id, Activity.EVERYDAY, "Everyday activity", "1h 35 in zone 2+", 85, true, canOpen = false), d.rows.single())
        assertEquals("85 pts spent", d.ptsLine)
        val w = WeekBuilder.week(model(), mapOf(LocalDate.of(2026, 10, 21) to listOf(e)))
        assertEquals("Everyday activity", w.days[2].rows.single().title)
        assertEquals(listOf("Everyday activity 1h 35"), w.days[2].workouts.map { it.label })
        val a = WeekBuilder.after(model(), e, listOf(0, 95 * 60, 0, 0, 0), listOf(HrSample(start, 120), HrSample(start.plusSeconds(60), 124)))
        assertEquals("Everyday activity", a.title)
        assertFalse(a.canChangeActivity)
        assertEquals("1h 35 in zone 2+ · avg 122 bpm", a.summaryLine)
        assertEquals(95, a.durationMin)
        assertEquals("Zone 2+", a.durationLabel)
        assertEquals("From all-day heart rate, outside workouts", a.sourceLine)
    }

    private fun nightWithBed(d: LocalDate, bed: String, asleep: Int = 450): SleepDay {
        val t = LocalTime.parse(bed)
        val start = (if (t.isAfter(LocalTime.NOON)) d.minusDays(1) else d).atTime(t).toInstant(ZoneOffset.UTC)
        return SleepDay(d, SleepRecord(start, d.atTime(7, 0).toInstant(ZoneOffset.UTC), asleep), emptyList(), asleep, 3.0)
    }

    private fun weekWithNights(vararg nights: SleepDay): WeekState {
        val m = model().copy(sleepDays = emptyList())
        val extras = nights.associate { it.date to DayExtras(it) }
        return WeekBuilder.week(m, emptyMap(), extras = extras)
    }

    @Test fun weekSleepSummaryGivesMedianAndSpreadNotRange() {
        val mon = LocalDate.of(2026, 10, 19)
        val w = weekWithNights(nightWithBed(mon, "23:00"), nightWithBed(mon.plusDays(1), "23:10"), nightWithBed(mon.plusDays(2), "23:20"))
        assertEquals("Avg sleep 7h 30, about your need", w.summary[1])
        assertTrue(w.summary[2], w.summary[2].startsWith("Usually in bed 23:10 \u00b1 "))
        assertTrue(w.summary[2], w.summary[2].endsWith(", last 7 nights"))
        assertFalse(w.summary.joinToString().contains("–"))
    }

    @Test fun weekSleepSummaryOneNightHasNoSpreadOrTrend() {
        val w = weekWithNights(nightWithBed(LocalDate.of(2026, 10, 19), "23:10", 400))
        assertEquals(listOf("No workouts yet", "Avg sleep 6h 40", "In bed 23:10"), w.summary)
    }

    @Test fun weekSleepSummaryTrendVersusLastWeekAndNoSleep() {
        val mon = LocalDate.of(2026, 10, 19)
        val thisWeek = (0..2).map { nightWithBed(mon.plusDays(it.toLong()), "23:00", 450) }
        val last = (1L..3L).map { nightWithBed(mon.minusDays(it), "23:00", 432) }
        val m = model().copy(sleepDays = last)
        val w = WeekBuilder.week(m, emptyMap(), extras = thisWeek.associate { it.date to DayExtras(it) })
        assertEquals("Avg sleep 7h 30, about your need \u00b7 +18 min vs last week", w.summary[1])
        assertEquals("No sleep recorded", WeekBuilder.week(model(), emptyMap(), LocalDate.of(2026, 10, 13)).summary[1])
    }

    @Test fun weekCarriesSleepCardVerdictForecastAndAsk() {
        // Thursday 22 Oct; need 7.5 h; nights of 6h 00 on Mon-Thu
        val nights = (19..22).map { nightWithBed(LocalDate.of(2026, 10, it), "23:00", 360) }
        val w = WeekBuilder.week(model().copy(sleepDays = emptyList()), emptyMap(), extras = nights.associate { it.date to DayExtras(it) })
        val card = w.sleepCard!!
        assertEquals("Sleep averaged 6h 00", card.title)
        assertEquals("1h 30 under your need, last 7 nights", card.sub)
        assertEquals(listOf("Mon", "Tue", "Wed", "Thu"), card.nights.map { it.label })
        assertTrue(card.nights.last().isToday)
        assertEquals(450, card.needMin)
        assertEquals("Bed by 22:45 tonight", card.bedTitle)
        assertEquals("Usual in bed 23:00", card.usualLine?.removeSuffix(", last 7 nights")?.substringBefore(" \u00b1"))
        assertEquals(w.coaching!!.title, w.verdict!!.title)
        assertEquals(w.line, w.verdict!!.body)
        assertEquals(setOf(LocalDate.of(2026, 10, 22), LocalDate.of(2026, 10, 23), LocalDate.of(2026, 10, 24), LocalDate.of(2026, 10, 25)), w.forecast.keys)
        assertEquals(560, w.forecast[LocalDate.of(2026, 10, 22)])
        assertEquals("Strength fits Sunday", w.ask!!.title)
        assertEquals("0 of 2 days this week", w.ask!!.sub)
        // a past week has no forecast, ask or bed line
        val past = WeekBuilder.week(model(), emptyMap(), LocalDate.of(2026, 10, 13))
        assertTrue(past.forecast.isEmpty()); assertNull(past.ask); assertNull(past.verdict)
    }

    @Test fun dayCarriesLineHeadlineAndNightSub() {
        val d = LocalDate.of(2026, 10, 21)
        val walks = listOf(act(Activity.WALK, 9, 15, 27, 21), act(Activity.WALK, 12, 40, 50, 21), act(Activity.WALK, 15, 30, 30, 21),
            act(Activity.WALK, 17, 20, 20, 21), act(Activity.WALK, 19, 44, 25, 21))
        val night = SleepDay(d, SleepRecord(utc("2026-10-21T02:00:00Z"), utc("2026-10-21T06:00:00Z"), 240), emptyList(), 240, 3.0)
        val next = nightWithBed(d.plusDays(1), "23:30", 440)
        val day = WeekBuilder.day(model().copy(sleepDays = listOf(next)), d, walks, night, null, 300)
        assertEquals(5, day.line.marks.size)
        assertEquals(9.0f, day.line.marks[0].startHour, 0.01f)
        assertEquals(4, day.line.bigIndex)
        assertEquals("Longest walk", day.line.bigLabel)
        assertEquals(23.5f, day.line.bedHour!!, 0.01f)
        assertEquals("Bed 23:30", day.line.bedLabel)
        assertEquals("A steady day, after a short night.", day.headline)
        assertEquals("The night before ran 3h 30 under your need.", day.sub)
        assertEquals("Up 06:00 \u00b7 3h 30 short", day.nightSub)
        assertEquals("2 more walks \u00b7 1h 04", day.moreLine)
    }

    @Test fun aNightCountsAsShortFromHalfAnHourUnderTheNeed() {
        val d = LocalDate.of(2026, 10, 21)
        val need = Math.round(model().needH * 60).toInt()
        fun dayAfter(asleep: Int): DayDetailState {
            val night = SleepDay(d, SleepRecord(utc("2026-10-20T22:00:00Z"), utc("2026-10-21T06:00:00Z"), asleep), emptyList(), asleep, asleep / 60.0)
            return WeekBuilder.day(model(), d, listOf(act(Activity.WALK, 9, 15, 27, 21)), night, null, 300)
        }
        // 29 min under is ordinary noise: no short-night headline, note or tag
        val close = dayAfter(need - 29)
        assertEquals("A quiet day. Room to spare.", close.headline)
        assertEquals("After a night close to your need.", close.sub)
        assertEquals("Up 06:00", close.nightSub)
        // 30 min under is where it starts to count
        val short = dayAfter(need - 30)
        assertEquals("A quiet day, after a short night.", short.headline)
        assertEquals("The night before ran 30 min under your need.", short.sub)
        assertEquals("Up 06:00 \u00b7 30 min short", short.nightSub)
    }

    @Test fun afterSceneSitsOnTheEveningLine() {
        val m = model().copy(snapshot = model().snapshot.copy(now = utc("2026-10-22T20:30:00Z")))
        val s = ActivitySession("e", Activity.TABLE_TENNIS, utc("2026-10-22T19:30:00Z"), utc("2026-10-22T20:15:00Z"), Source.ELIO, 280)
        val st = WeekBuilder.after(m, s, listOf(0, 0, 0, 0, 0))
        assertEquals(19.5f, st.scene!!.startH, 0.01f)
        assertEquals(20.25f, st.scene!!.endH, 0.01f)
        assertEquals(20.5f, st.scene!!.nowH, 0.01f)
        assertEquals("Bed by 22:45 \u2192", st.scene!!.bedLabel)
        assertEquals("20:30", st.scene!!.timeLabel)
        val morning = s.copy(start = utc("2026-10-22T08:00:00Z"), end = utc("2026-10-22T08:30:00Z"))
        assertNull(WeekBuilder.after(m, morning, listOf(0, 0, 0, 0, 0)).scene)
    }

    @Test fun settingsCountsNudgesOn() {
        assertEquals("7 of 7 on", WeekBuilder.settings(profile, null).nudgesLine)
        assertEquals("5 of 7 on", WeekBuilder.settings(profile.copy(nudgesOff = setOf("PEAK", "WEEKLY")), null).nudgesLine)
        assertEquals("22:45", WeekBuilder.settings(profile, model()).tonightBed)
    }

    @Test fun plotUsesMeasuredTodayAndGrowsAxis() {
        val mon = LocalDate.of(2026, 12, 7)
        val dates = (0..6).map { mon.plusDays(it.toLong()) }
        val spent = mapOf(mon to 526, mon.minusDays(1) to 100)
        val fc = WeekBuilder.forecast(model(), mon, mon, 300).mapValues { it.value }
        assertTrue(fc.containsKey(mon))
        val p = WeekBuilder.plot(dates, spent, fc, mon)
        assertEquals(526, p.vals[0]); assertFalse(p.isForecast[0])
        assertTrue(p.isForecast[1]); assertEquals(300, p.vals[1])
        assertEquals(1.1f * 526, p.maxV, 0.01f)
        assertEquals(450f, WeekBuilder.plot(dates, mapOf(mon to 100), fc, mon).maxV, 0f)
    }

    @Test fun dayRowsOpenUnlessEveryday() {
        val d = LocalDate.of(2026, 12, 7)
        val t = d.atTime(23, 2).toInstant(ZoneOffset.UTC)
        fun s(id: String, a: Activity, src: Source) = ActivitySession(id, a, t, t.plusSeconds(3300), src, 40)
        assertTrue(SessionLines.canOpen(s("z", Activity.OTHER, Source.ZEPP)))
        assertTrue(SessionLines.canRelabel(s("z", Activity.OTHER, Source.ZEPP)))
        assertTrue(SessionLines.canOpen(s("h", Activity.WALK, Source.ELIO)))
        assertFalse(SessionLines.canRelabel(s("h", Activity.WALK, Source.ELIO)))
        assertFalse(SessionLines.canOpen(s("e", Activity.EVERYDAY, Source.OTHER)))
        val rows = WeekBuilder.day(model(), d, listOf(s("z", Activity.OTHER, Source.ZEPP), s("e", Activity.EVERYDAY, Source.OTHER))).rows
        assertEquals(listOf(true, false), rows.map { it.canOpen })
    }

    @Test fun goingOverTodayLowersTomorrowOnTheWeekLine() {
        val mon = LocalDate.of(2026, 12, 7)
        val m = model()
        val over = WeekBuilder.forecast(m.copy(spentPts = m.budgetPts * 2), mon, mon, 300)
        assertEquals(270, over[mon.plusDays(1)]); assertEquals(300, over[mon.plusDays(2)])
        assertEquals(300, WeekBuilder.forecast(m.copy(spentPts = 0), mon, mon, 300)[mon.plusDays(1)])
    }
}
