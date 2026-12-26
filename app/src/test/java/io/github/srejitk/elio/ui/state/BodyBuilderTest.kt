package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.*

class BodyBuilderTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 10, 21)
    private val now = Instant.parse("2026-10-21T08:00:00Z")

    private fun at(d: LocalDate, h: Int, min: Int = 0): Instant = d.atTime(h, min).toInstant(ZoneOffset.UTC)

    private fun night(date: LocalDate, asleep: Int, naps: List<SleepRecord> = emptyList(), stages: List<StageSpan> = emptyList()): SleepDay {
        val rec = SleepRecord(at(date.minusDays(1), 23), at(date, 7), asleep, stages)
        return SleepDay(date, rec, naps, asleep, 3.0)
    }

    private fun nights(hrv: Double? = 58.0) = (0 until 30).map {
        NightSignals(today.minusDays((29 - it).toLong()), hrv, 54.0, 14.5, 96.0, 440)
    }

    private fun model(
        sleepDays: List<SleepDay> = emptyList(),
        sigs: List<NightSignals> = nights(),
        range: ClosedFloatingPointRange<Double>? = 52.0..66.0,
        level: Level = Level.NORMAL,
        vo2: Double? = 47.0,
        lastNight: SleepDay? = sleepDays.lastOrNull(),
        ideal: Instant? = null,
        profile: Profile = Profile(40, true, 75.0),
    ): DayModel {
        val snap = DaySnapshot(today, zone, now, profile, emptyList(), sigs, emptyList(), emptyList(),
            listOf(100, 200, 300, 400, 500, 600), emptyList(), emptyList(), vo2, 7420, now)
        return DayModel(snap, sleepDays, lastNight, 7.75, 1.083, RecoveryRead(emptySet(), level, 1.0, range),
            HrParams(54.0, 180.0, true), 900, false, emptyList(), 250, at(today, 6, 50), at(today, 22, 45),
            emptyList(), emptyList(), null, 0.0, DayPlan(Directive.PUSH, 0, emptyList(), emptyList()), 30,
            wakeTarget = LocalTime.of(7, 0), idealLightsOut = ideal)
    }

    private val sevenNights = listOf(440, 430, 485, 455, 470, 450, 440).mapIndexed { i, a ->
        night(today.minusDays((6 - i).toLong()), a,
            naps = if (i == 2) listOf(SleepRecord(at(today.minusDays(4), 14, 10), at(today.minusDays(4), 14, 30), 20)) else emptyList())
    }

    @Test
    fun sevenNightBars() {
        val s = BodyBuilder.sleep(model(sevenNights))
        assertEquals(7, s.nights.size)
        assertEquals(listOf("Thu", "Fri", "Sat", "Sun", "Mon", "Tue", "Wed"), s.nights.map { it.dayLabel })
        assertEquals(listOf(440, 430, 485, 455, 470, 450, 440), s.nights.map { it.asleepMin })
        assertEquals(20, s.nights[2].napMin)
        assertEquals(465, s.nights[0].needMin)
        assertEquals("22:45", s.bedtime)
        assertEquals(listOf("Sat · 20 min nap at 14:10"), s.naps)
        assertEquals("A little behind.\nBed by 22:45.", s.directive)
        assertEquals("Sleep debt 1h 05", s.debtLine)
        assertEquals("Over the last 2 weeks you've slept 1h 05 less than you need. " +
            "About 15 min extra a night clears it in about 5 nights.", s.debtDetail)
        // 22:45 to the usual 07:00 wake, less 15 min to fall asleep, is the 7h 45 need plus 15 min payback
        assertEquals(listOf("Your usual need" to "7h 45", "Catching up on debt" to "+15 min", "Falling asleep" to "+15 min"),
            s.breakdown)
        assertEquals("Bed by 22:45, up at 07:00, your usual wake time.", s.bedtimeNote)
        assertEquals("Last night · 7h 20 asleep · 25 min short of your 7h 45 need. In bed 23:00, up 07:00.", s.nights[6].detail)
        assertEquals("Sat 17 Oct · 8h 05 asleep + 20 min nap · 40 min more than your need. In bed 23:00, up 07:00.", s.nights[2].detail)
        assertEquals("Steady \u00b7 usually in bed 23:00, last 14 nights", s.regularityLine)
        assertEquals("Usually in bed 23:00 \u00b7 up 07:00 \u00b7 last 14 nights", s.typicalLine)
        // 7 nights average 7h 33 against 7h 45; the 7 nights before are not in the model, so no trend
        assertEquals("Averaging 7h 33 a night, 12 min under your 7h 45 need", s.avgLine)
    }

    @Test
    fun missingNightIsMarkedAndBarsSayNothingRecorded() {
        val s = BodyBuilder.sleep(model(sevenNights.filterIndexed { i, _ -> i != 1 }))
        assertFalse(s.nights[1].hasData)
        assertEquals("Fri 16 Oct · nothing recorded", s.nights[1].detail)
        assertTrue(s.nights[0].hasData)
    }

    @Test
    fun noDebtSaysSo() {
        val m = model(sevenNights).copy(debtH = 0.0)
        val s = BodyBuilder.sleep(m)
        assertEquals("No sleep debt", s.debtLine)
        assertTrue(s.debtDetail.startsWith("Over the last 2 weeks you've slept about what you need."))
        assertEquals("Well rested.\nBed by 22:45.", s.directive)
    }

    /** 14 nights with bedtimes moving between 01:00 and 04:00 and wakes 09:00 to 10:30. */
    private val swingyNights = (0 until 14).map {
        val date = today.minusDays((13 - it).toLong())
        val bedH = listOf(1, 3, 2, 4, 1, 3, 2, 2, 3, 1, 4, 2, 3, 2)[it]
        val wakeMin = listOf(540, 600, 570, 630, 540, 600, 570, 570, 600, 540, 630, 570, 600, 570)[it]
        val rec = SleepRecord(at(date, bedH), date.atStartOfDay().plusMinutes(wakeMin.toLong()).toInstant(ZoneOffset.UTC), 400)
        SleepDay(date, rec, emptyList(), 400, 5.0)
    }

    @Test
    fun regularityInPlainWords() {
        val m = model(swingyNights).copy(lightsOut = at(today.plusDays(1), 2, 14))
        val r = BodyBuilder.regularity(m)
        assertEquals("Bed and wake move around.\nPick one bedtime: 02:15.", r.directive)
        assertEquals("Usually in bed 02:00 \u00b1 1h 00 and up 09:30 \u00b1 30 min over the last 14 nights. " +
            "Aim for 02:14 ± 30 min tonight, and keep it the same each night.", r.summary)
        assertTrue(r.varianceLine, r.varianceLine.startsWith("Night to night your bedtime swings by about ±1 h"))
        assertTrue(r.varianceLine, r.varianceLine.endsWith("within 30 min of your usual 02:00."))
        assertEquals(26.233f, r.targetBed!!, 0.01f)
        assertEquals(25f to 27f, r.usualBed)
        val all = listOf(r.directive, r.summary, r.varianceLine).joinToString(" ").lowercase()
        assertFalse(all.contains("drift"))
        assertEquals("Shifting by 1h 00 \u00b7 pick 02:15", BodyBuilder.body(m).bedVariance)
        assertEquals("Shifting by 1h 00 \u00b7 pick 02:15", BodyBuilder.sleep(m).regularityLine)
    }

    @Test
    fun plainWordHelpers() {
        assertEquals("±30 min", BodyBuilder.swingText(28))
        assertEquals("±5 min", BodyBuilder.swingText(1))
        assertEquals("±1h 45", BodyBuilder.swingText(110))
        assertEquals("±1 h", BodyBuilder.swingText(58))
        assertEquals("01:30", BodyBuilder.clock(25.6f))
        assertEquals("01:45", BodyBuilder.clock(25.6f, up = true))
        assertEquals("02:14", BodyBuilder.clock(26.2333f, 1))
        assertEquals(2f to 5f, BodyBuilder.usualWindow(listOf(1f, 2f, 3f, 4f, 5f, 9f)))
        assertEquals(null, BodyBuilder.usualWindow(listOf(1f, 2f)))
        assertEquals("around 23:00", BodyBuilder.span(23f to 23f))
        assertEquals("between 23:00 and 23:45", BodyBuilder.span(23f to 23.7f, words = true))
    }

    @Test
    fun stagesMinutesSum() {
        val b = at(today.minusDays(1), 23)
        fun span(from: Int, to: Int, st: Stage) = StageSpan(b.plusSeconds(from * 60L), b.plusSeconds(to * 60L), st)
        val spans = listOf(span(0, 40, Stage.AWAKE), span(40, 120, Stage.DEEP), span(120, 385, Stage.LIGHT), span(385, 480, Stage.REM))
        val day = night(today, 440, stages = spans)
        val s = BodyBuilder.stages(model(listOf(day)))
        assertEquals(listOf(Stage.LIGHT, Stage.DEEP, Stage.REM), s.stages.map { it.stage })
        assertEquals(listOf(265, 80, 95), s.stages.map { it.minutes })
        assertEquals(440, s.stages.sumOf { it.minutes })
        assertEquals(3, s.spans.size)
        assertEquals(40f / 480f, s.spans[0].startX, 0.001f)
        assertEquals(Stage.DEEP, s.spans[0].stage)
        assertTrue(s.title.startsWith("Deep came early."))
        assertEquals("Half your deep sleep landed before 00:20.", s.line)
        assertEquals("23:00", s.startLabel)
        assertEquals("07:00", s.endLabel)
    }

    @Test
    fun bedtimeTonightIsOneNumberAndTargetIsLabelled() {
        val m = model(swingyNights).copy(lightsOut = at(today.plusDays(1), 2, 25), idealLightsOut = at(today, 22, 25))
        val s = BodyBuilder.sleep(m)
        assertTrue(s.directive, s.directive.endsWith("Bed by 02:25."))
        assertTrue(s.bedtimeNote, s.bedtimeNote.startsWith("Bed by 02:25, up at"))
        assertTrue(s.bedtimeNote, s.bedtimeNote.endsWith("Your target is 22:25. Move earlier by about 45 min a night."))
        // "pick" is tonight's step, not the 22:25 target
        assertEquals("Shifting by 1h 00 \u00b7 pick 02:25", s.regularityLine)
        assertTrue(BodyBuilder.regularity(m).directive.endsWith("Pick one bedtime: 02:25."))
        assertFalse(s.regularityLine.contains("22:2"))
        // within 15 min the target adds nothing
        val close = BodyBuilder.sleep(m.copy(idealLightsOut = at(today.plusDays(1), 2, 15)))
        assertFalse(close.bedtimeNote, close.bedtimeNote.contains("target"))
        assertFalse(BodyBuilder.sleep(m.copy(idealLightsOut = null)).bedtimeNote.contains("target"))
        // windows are named so 14 nights and 7 nights can differ
        assertTrue(s.typicalLine, s.typicalLine.endsWith("last 14 nights"))
    }

    @Test
    fun behindHeadlineScalesWithDebt() {
        fun head(debtMin: Int) = BodyBuilder.sleep(model(sevenNights).copy(debtH = debtMin / 60.0)).directive
        assertEquals("A little behind.\nBed by 22:45.", head(45))
        assertEquals("A little behind.\nBed by 22:45.", head(119))
        assertEquals("Behind on sleep.\nBed by 22:45.", head(120))
        assertEquals("Behind on sleep.\nBed by 22:45.", head(299))
        assertEquals("Well behind on sleep.\nBed by 22:45.", head(529))
        assertEquals("Well rested.\nBed by 22:45.", head(44))
    }

    /** 30 nights of HRV 58 with the newest night's reading gone and the one before at 64. */
    private val hrvGone = nights().mapIndexed { i, n ->
        when (i) { 29 -> n.copy(hrvMs = null); 28 -> n.copy(hrvMs = 64.0); else -> n }
    }

    @Test
    fun hrvTileFallsBackToTheLatestReadingWithItsAge() {
        val b = BodyBuilder.body(model(sevenNights, sigs = hrvGone))
        assertEquals("64", b.hrv.value)
        assertEquals("in your range \u00b7 yesterday", b.hrv.note)
        val older = hrvGone.mapIndexed { i, n -> if (i == 28) n.copy(hrvMs = null) else if (i == 27) n.copy(hrvMs = 64.0) else n }
        assertEquals("in your range \u00b7 2 days ago", BodyBuilder.body(model(sevenNights, sigs = older)).hrv.note)
        assertEquals("in your range \u00b7 yesterday", BodyBuilder.hrv(model(sevenNights, sigs = hrvGone)).value.note)
        // last night's own reading carries no age; no reading at all is "no data yet" for the first nights,
        // and once 3 nights of sleep are in without one, the device does not send it
        assertEquals("in your range", BodyBuilder.body(model(sevenNights)).hrv.note)
        assertEquals("no data yet", BodyBuilder.body(model(sevenNights.takeLast(2), sigs = nights(hrv = null))).hrv.note)
        assertEquals("not available from your device", BodyBuilder.body(model(sevenNights, sigs = nights(hrv = null))).hrv.note)
    }

    @Test
    fun hrvVerdictNeverClearsHardTrainingWhenTheDayIsNotNormal() {
        val r = 52.0..66.0
        val steady = listOf(58f, 59f, 57f, 58f, 59f, 58f)
        assertEquals("Steady and in your range.\nFine to train hard today.", BodyBuilder.hrvVerdict(steady, r).title)
        val light = BodyBuilder.hrvVerdict(steady, r, Level.LIGHTER)
        assertEquals("Steady and in your range.\nOther signals say keep today light.", light.title)
        assertFalse(BodyBuilder.hrvVerdict(listOf(58f, 70f), r, Level.LIGHTER_PLUS).title.contains("train"))
        // an earlier night's reading is named as the last reading
        assertEquals("Last reading 64 ms, in your range.", BodyBuilder.hrvVerdict(listOf(58f, 64f), r, stale = true).title)
        assertEquals("Last reading 64 ms, in your range.\nOther signals say keep today light.",
            BodyBuilder.hrvVerdict(listOf(58f, 64f), r, Level.LIGHTER, stale = true).title)
        val m = model(sevenNights, sigs = hrvGone, level = Level.LIGHTER)
        assertEquals("Last reading 64 ms, in your range. Other signals say keep today light.", BodyBuilder.body(m).hrvVerdict)
        assertEquals("Your body wants a lighter day.", BodyBuilder.body(m).headline)
    }

    @Test
    fun hrvRangeText() {
        val b = BodyBuilder.body(model(sevenNights))
        assertEquals("your range 52–66", b.hrvRange)
        assertEquals("ms HRV", b.hrv.unit)
        assertEquals("58", b.hrv.value)
        assertEquals("in your range", b.hrv.note)
        assertEquals(30, b.hrvSeries.size)
        val d = BodyBuilder.hrv(model(sevenNights))
        assertEquals(52f, d.bandLow)
        assertEquals(66f, d.bandHigh)
        assertEquals("Steady and in your range.\nFine to train hard today.", d.headline)
        assertEquals("Steady and in your range. Fine to train hard today.", b.hrvVerdict)
        assertEquals(30, b.hrvTrend.size)
        assertEquals(30, d.dates.size)
        assertEquals(today, d.dates.last())
        assertEquals(today, d.today)
        assertEquals(30, d.trend.size)
        assertEquals("Your usual: 52–66 ms, from the 23 nights before this week. One night outside it is normal.", d.rangeLine)
        assertEquals(listOf("Sleep", "Hard sessions", "Alcohol", "Illness"), d.movers.map { it.title })
        assertEquals("7-night average" to "58 ms", d.stats.first())
    }

    @Test
    fun hrvVerdictFollowsRangeAndTrend() {
        val r = 52.0..66.0
        assertEquals("No reading yet.\nWear your strap overnight.", BodyBuilder.hrvVerdict(emptyList(), r).title)
        assertTrue(BodyBuilder.hrvVerdict(listOf(58f), null).title.startsWith("Still learning"))
        assertEquals("Below your range 2 nights running.\nKeep today easy, sleep early.",
            BodyBuilder.hrvVerdict(listOf(58f, 59f, 57f, 50f, 48f), r).title)
        assertEquals("A little below your range.\nGo lighter today.", BodyBuilder.hrvVerdict(listOf(58f, 59f, 50f), r).title)
        assertEquals("Above your range.\nFine to train today.", BodyBuilder.hrvVerdict(listOf(58f, 70f), r).title)
        val falling = List(7) { 64f } + listOf(56f, 55f, 54f)
        assertEquals("In range, drifting down.\nTrain, but keep it moderate.", BodyBuilder.hrvVerdict(falling, r).title)
        val rising = List(7) { 54f } + listOf(62f, 63f, 64f)
        assertTrue(BodyBuilder.hrvVerdict(rising, r).title.startsWith("In range and climbing."))
        assertEquals("In range, drifting down. Train, but keep it moderate.", BodyBuilder.hrvVerdict(falling, r).line)
    }

    @Test
    fun trendAndRollingMean() {
        assertEquals(BodyBuilder.Trend.STEADY, BodyBuilder.trendOf(listOf(50f, 70f, 50f)))
        assertEquals(BodyBuilder.Trend.STEADY, BodyBuilder.trendOf(List(10) { 58f }))
        assertEquals(listOf(10f, 15f, 20f), BodyBuilder.rollingMean(listOf(10f, 20f, 30f)))
        assertEquals(4f, BodyBuilder.rollingMean(listOf(1f, 2f, 3f, 4f, 5f, 6f, 7f), window = 7).last())
        assertEquals(5f, BodyBuilder.rollingMean(listOf(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f), window = 7).last())
    }

    @Test
    fun hrvMoversNameTheLowestNightSleepAndSession() {
        val low = today.minusDays(3)
        val sigs = nights().map { if (it.date == low) it.copy(hrvMs = 45.0) else it }
        val short = SleepDay(low, SleepRecord(at(low, 1), at(low, 6, 38), 338), emptyList(), 338, 4.0)
        val run = ActivitySession("r", Activity.RUN, at(low.minusDays(1), 18), at(low.minusDays(1), 19), Source.ZEPP, 640)
        val d = BodyBuilder.hrv(model(listOf(short), sigs = sigs, lastNight = short), mapOf(low.minusDays(1) to listOf(run)))
        assertEquals("Your lowest lately, 45 ms on Sun 18 Oct, came after a 5h 38 night.", d.movers[0].line)
        assertEquals("Your lowest lately, 45 ms on Sun 18 Oct, followed a run (640 pts) the day before.", d.movers[1].line)
        assertEquals("Lowest, Sun 18 Oct" to "45 ms", d.stats.last())
    }

    @Test
    fun vo2SingleReadingEstimated() {
        val d = BodyBuilder.vo2(model(sevenNights))
        assertEquals("47", d.value.value)
        assertEquals("one reading so far", d.value.note)
        assertEquals(listOf(47f), d.series)
        assertEquals("One reading so far.\nRun outdoors to add more.", d.headline)
        assertEquals("How to get more readings", d.moversTitle)
        assertTrue(d.movers.first().line.contains("outside"))
        val tile = BodyBuilder.body(model(sevenNights)).tiles.last()
        assertEquals("1 reading", tile.note)
    }

    @Test
    fun missingSignalsDash() {
        val m = model(sigs = emptyList(), range = null, vo2 = null, lastNight = null)
        val b = BodyBuilder.body(m)
        assertEquals("–", b.hrv.value)
        assertEquals("no data yet", b.hrv.note)
        assertEquals("–", b.hrvRange)
        assertTrue(b.tiles.all { it.value == "–" && it.note == "no data yet" })
        assertTrue(b.stages.isEmpty())
        val v = BodyBuilder.vo2(m)
        assertEquals("–", v.value.value)
        assertEquals("no data yet", v.value.note)
        assertTrue(v.series.isEmpty())
        assertEquals("How to get a reading", v.moversTitle)
        assertEquals("No reading yet.\nWear your strap overnight.", BodyBuilder.hrv(m).headline)
        assertTrue(BodyBuilder.hrv(m).movers.isNotEmpty())
        assertEquals("no data yet", BodyBuilder.stages(m).line)
    }

    @Test
    fun headlineFollowsLevelAndBed() {
        assertEquals("Your body is steady.", BodyBuilder.body(model(sevenNights)).headline)
        assertTrue(BodyBuilder.body(model(sevenNights, level = Level.LIGHTER)).headline.startsWith("Your body wants a lighter day."))
        assertEquals("Steady \u00b7 usually in bed 23:00, last 14 nights", BodyBuilder.body(model(sevenNights)).bedVariance)
        assertEquals("A few more nights to learn your bedtime", BodyBuilder.body(model()).bedVariance)
    }

    @Test
    fun copyAvoidsBannedWords() {
        val m = model(sevenNights)
        val all = listOf(BodyBuilder.sleep(m), BodyBuilder.stages(m), BodyBuilder.regularity(m), BodyBuilder.body(m),
            BodyBuilder.hrv(m), BodyBuilder.vo2(m)).joinToString(" ").lowercase()
        assertFalse(all.contains("bad"))
        assertFalse(all.contains("poor"))
    }

    @Test
    fun regularityFourteenNights() {
        val days = (0 until 14).map { night(today.minusDays((13 - it).toLong()), 440) }
        val r = BodyBuilder.regularity(model(days))
        assertEquals(14, r.bedHours.size)
        assertEquals(24f - 1f, r.bedHours[0].second!!, 0.001f)
        assertEquals(7f, r.wakeHours[0].second!!, 0.001f)
        assertEquals("Thu 8 Oct", r.bedHours[0].first)
        assertTrue(r.directive.startsWith("Bed and wake are steady."))
        assertEquals(23f, r.usualBedHour!!, 0.001f)
        assertTrue(r.summary, r.summary.startsWith("Usually in bed 23:00 and up 07:00 over the last 14 nights."))
    }

    @Test
    fun activityBarsKeyedByDateWithGapsAndSummary() {
        val d = { n: Long -> today.minusDays(n) }
        val run = ActivitySession("r", Activity.RUN, at(d(2), 18), at(d(2), 18, 45), Source.ZEPP, 640)
        val walk = ActivitySession("w", Activity.WALK, at(d(2), 8), at(d(2), 8, 30), Source.ELIO, 120)
        val med = ActivitySession("m", Activity.MEDITATION, at(d(4), 21), at(d(4), 21, 10), Source.ELIO, 0)
        // stored: an explicit rest day (0), a stale value the loaded sessions override, and a day with no record (d5)
        val stored = mapOf(d(6) to 300, d(4) to 0, d(3) to 0, d(2) to 500, d(1) to 90)
        val s = BodyBuilder.body(model(), mapOf(d(2) to listOf(walk, run), d(4) to listOf(med)), stored)
        assertEquals(listOf("Thu", "Fri", "Sat", "Sun", "Mon", "Tue", "Wed"), s.activityBars.map { it.label })
        assertEquals(listOf(300, null, 0, 0, 760, 90, 250), s.activityBars.map { it.pts })
        assertEquals((6L downTo 0L).map(d), s.activityBars.map { it.date })
        assertEquals(listOf(false, false, false, false, false, false, true), s.activityBars.map { it.isToday })
        assertEquals(2, s.activityBars[4].workouts)
        assertEquals(0, s.activityBars[2].workouts) // meditation is not a workout
        assertEquals(900, s.activityBudget)
        assertEquals("Used 22% of your 7-day budget. Room for a hard session today.", s.activityLine)
        assertEquals("Today 250 of 900 pts", s.activityToday)
    }

    @Test
    fun activityWithoutHistoryOnlyHasToday() {
        val s = BodyBuilder.body(model())
        assertEquals(listOf(null, null, null, null, null, null, 250), s.activityBars.map { it.pts })
        assertEquals("Used 4% of your 7-day budget. Room for a hard session today.", s.activityLine)
    }

    @Test
    fun activityAdviceSaysWhatToDo() {
        fun bars(vararg p: Int?) = p.mapIndexed { i, v -> ActivityDayUi("d$i", today.minusDays((p.size - 1 - i).toLong()), v, i == p.lastIndex) }
        assertEquals("No activity yet. Wear your strap through the day to start counting.", BodyBuilder.activityAdvice(bars(null, null), 300, 0))
        assertEquals("Avg 50 pts a day over the last 7 days.", BodyBuilder.activityAdvice(bars(40, 60), 0, 60))
        assertEquals("Used 9% of your 7-day budget. Save the hard session for tomorrow.", BodyBuilder.activityAdvice(bars(0, 0, 0, 0, 13, 0, 170), 300, 170))
        assertEquals("Used 5% of your 7-day budget. Room for a hard session today.", BodyBuilder.activityAdvice(bars(0, 0, 0, 0, 13, 0, 90), 300, 90))
        assertEquals("Used 14% of your 7-day budget. Today's is spent, so keep the rest of it easy.", BodyBuilder.activityAdvice(bars(300), 300, 300))
        assertEquals("Used 90% of your 7-day budget. Plan an easy day tomorrow.", BodyBuilder.activityAdvice(bars(300, 300, 300, 300, 300, 300, 90), 300, 90))
    }

    @Test
    fun bodyTonightUsesTarget() {
        val m = model(sevenNights)
        assertEquals("Bed by 22:45, up at 07:00, your usual wake time.", BodyBuilder.sleep(m).bedtimeNote)
        assertEquals("Aim for 22:45. Within 30 min either way keeps your rhythm steady.", BodyBuilder.sleep(m).bedWindow)
        val s = BodyBuilder.sleep(m.copy(wakeTarget = LocalTime.of(7, 30)))
        assertTrue(s.bedtimeNote, s.bedtimeNote.contains("up at 07:30"))
    }

    private fun withBody(weight: Double, height: Double?, waist: Double?): DayModel {
        val m = model()
        val prof = m.snapshot.profile.copy(waistCm = waist)
        return m.copy(snapshot = m.snapshot.copy(profile = prof), weightKg = weight, heightCm = height)
    }

    @Test fun metricsFull() {
        val u = BodyBuilder.metrics(withBody(90.5, 180.0, 95.0))
        assertEquals("90.5 kg", u.weight)
        assertEquals("BMI 27.9", u.bmi)
        assertEquals("Healthy weight for 180 cm: 59.9–80.7 kg", u.range)
        assertEquals("Waist-to-height 0.53 · aim under 0.50", u.whtr)
        assertTrue(u.outside)
        assertFalse(u.needsHeight)
        assertEquals(u, BodyBuilder.body(withBody(90.5, 180.0, 95.0)).metrics)
    }

    @Test fun bmiAboveRangeSaysHowFarAndHowFast() {
        val u = BodyBuilder.metrics(withBody(90.5, 190.0, null))
        assertEquals("Just above the healthy range", u.bmiSummary)
        assertEquals(25.1f, u.scale!!.bmi, 0.05f)
        assertEquals("To reach 89.9 kg, lose 0.6 kg.", u.bmiAdvice.first())
        assertEquals("A steady 0.25\u20130.5 kg a week is a gentle pace: about 2\u20133 weeks.", u.bmiAdvice[1])
    }

    @Test fun bmiInRangeAndBelow() {
        val inRange = BodyBuilder.metrics(withBody(72.0, 180.0, null))
        assertEquals("In the healthy range", inRange.bmiSummary)
        assertTrue(inRange.bmiAdvice.first().endsWith("You are inside it."))
        val below = BodyBuilder.metrics(withBody(55.0, 180.0, null))
        assertEquals("Below the healthy range", below.bmiSummary)
        assertEquals("To reach 59.9 kg, gain 4.9 kg.", below.bmiAdvice.first())
    }

    @Test fun bmiNeedsHeightGivesNoScale() {
        val u = BodyBuilder.metrics(withBody(72.0, null, null))
        assertNull(u.scale); assertNull(u.bmiSummary); assertTrue(u.bmiAdvice.isEmpty())
    }

    @Test fun metricsInRange() {
        val u = BodyBuilder.metrics(withBody(72.0, 180.0, null))
        assertFalse(u.outside)
        assertEquals(null, u.whtr)
    }

    @Test fun metricsNoHeight() {
        val u = BodyBuilder.metrics(withBody(72.0, null, 95.0))
        assertEquals(null, u.bmi)
        assertEquals(null, u.range)
        assertEquals(null, u.whtr)
        assertTrue(u.needsHeight)
        assertEquals("72.0 kg", u.weight)
    }

    private fun nightAt(date: LocalDate, asleep: Int, bedH: Int, bedMin: Int = 0) =
        SleepDay(date, SleepRecord(at(date.minusDays(1), bedH, bedMin), at(date, 7), asleep), emptyList(), asleep, 3.0)

    @Test
    fun sleepTrendVersusPreviousSevenNights() {
        val d = { n: Int -> today.minusDays(n.toLong()) }
        val week = (0..6).map { nightAt(d(it), 450, 23, 10) }
        val before = (7..13).map { nightAt(d(it), 432, 23, 10) }
        val s = BodyBuilder.sleep(model(before.reversed() + week.reversed()))
        assertEquals("Averaging 7h 30 a night, 15 min under your 7h 45 need \u00b7 +18 min vs the 7 nights before", s.avgLine)
        val flat = BodyBuilder.sleep(model((7..13).map { nightAt(d(it), 450, 23, 10) } + week.reversed()))
        assertEquals("Averaging 7h 30 a night, 15 min under your 7h 45 need \u00b7 same as the 7 nights before", flat.avgLine)
        val down = BodyBuilder.sleep(model((7..13).map { nightAt(d(it), 480, 23, 10) } + week.reversed()))
        assertTrue(down.avgLine, down.avgLine.endsWith("-30 min vs the 7 nights before"))
    }

    @Test
    fun typicalBedIsMedianWithSpreadNotMinToMax() {
        val d = { n: Int -> today.minusDays(n.toLong()) }
        // five nights at 23:00..23:20 plus one 02:00 outlier: usual stays near 23:10
        val beds = listOf(0 to 23, 1 to 23, 2 to 23, 3 to 23, 4 to 23)
        val days = beds.map { (n, h) -> nightAt(d(n), 450, h, n * 5) }.reversed()
        val s = BodyBuilder.sleep(model(days))
        assertTrue(s.typicalLine, s.typicalLine.startsWith("Usually in bed 23:10 \u00b1 "))
        assertFalse(s.typicalLine.contains("–"))
        assertTrue(s.typicalLine, s.typicalLine.contains("up 07:00"))
    }

    @Test
    fun regularitySteadyShiftingAndNotEnoughNights() {
        val d = { n: Int -> today.minusDays(n.toLong()) }
        // shifting: bed alternates 22:00 / 00:00 -> ~60 min swing; target is tonight's planned bed (22:45)
        val swing = (0 until 14).map { nightAt(d(13 - it), 450, if (it % 2 == 0) 22 else 0, 0) }
        val s = BodyBuilder.sleep(model(swing))
        assertEquals("Shifting by 1h 00 \u00b7 pick 22:45", s.regularityLine)
        // steady within 25 min
        val steady = (0 until 14).map { nightAt(d(13 - it), 450, 23, if (it % 2 == 0) 0 else 20) }
        val st = BodyBuilder.sleep(model(steady))
        assertTrue(st.regularityLine, st.regularityLine.startsWith("Steady \u00b7 usually in bed 23:"))
        // under 3 nights: no verdict, no spread
        val two = BodyBuilder.sleep(model(listOf(nightAt(d(1), 450, 23, 10), nightAt(d(0), 450, 23, 20))))
        assertEquals("A few more nights and this shows how steady your bedtime is.", two.regularityLine)
        assertEquals("", two.typicalLine)
        assertEquals("Averaging 7h 30 over 2 nights \u00b7 need 7h 45", two.avgLine)
    }

    @Test
    fun oneNightAndNoNights() {
        val one = BodyBuilder.sleep(model(listOf(nightAt(today, 450, 23, 10))))
        assertEquals("Slept 7h 30 \u00b7 need 7h 45", one.avgLine)
        assertEquals("In bed 23:10 \u00b7 up 07:00", one.typicalLine)
        assertEquals("A few more nights and this shows how steady your bedtime is.", one.regularityLine)
        val none = BodyBuilder.sleep(model())
        assertEquals("", none.avgLine)
        assertEquals("", none.typicalLine)
    }

    private fun withDebt(days: List<SleepDay>) = model(days).let { it.copy(debtH = SleepProcessor.debtHours(days, it.needH)) }

    @Test
    fun debtTrendAgainstAWeekAgoOrYesterday() {
        val d = { n: Int -> today.minusDays(n.toLong()) }
        fun run(old: Int, new: Int) = (0..13).map { nightAt(d(it), if (it < 7) new else old, 23) }.reversed()
        assertTrue(BodyBuilder.sleep(withDebt(run(old = 400, new = 500))).debtTrend.let { it.startsWith("Debt down ") && it.endsWith(" since last week") })
        assertTrue(BodyBuilder.sleep(withDebt(run(old = 500, new = 400))).debtTrend.let { it.startsWith("Debt up ") && it.endsWith(" since last week") })
        // no night a week ago to judge by: yesterday stands in
        val fresh = (0..4).map { nightAt(d(it), if (it == 0) 300 else 480, 23) }.reversed()
        assertTrue(BodyBuilder.sleep(withDebt(fresh)).debtTrend.let { it.startsWith("Debt up ") && it.endsWith(" since yesterday") })
        // too few nights: nothing to compare
        assertEquals("", BodyBuilder.sleep(withDebt(fresh.takeLast(2))).debtTrend)
    }

    @Test
    fun bedTrendAgainstLastWeekAndTarget() {
        val d = { n: Int -> today.minusDays(n.toLong()) }
        val days = (0..13).map { nightAt(d(it), 450, 23, if (it < 7) 10 else 40) }.reversed()
        val m = model(days).copy(idealLightsOut = at(today, 23, 0))
        assertEquals(listOf("In bed 30 min earlier than the 7 nights before", "Last 7 nights: usually in bed 23:10, 10 min after your 23:00 target"),
            BodyBuilder.sleep(m).bedTrend)
        assertEquals(listOf("In bed about the same time as the 7 nights before"),
            BodyBuilder.sleep(model((0..13).map { nightAt(d(it), 450, 23, 10) }.reversed())).bedTrend)
        // under 3 nights this week: no line at all
        assertEquals(emptyList<String>(), BodyBuilder.sleep(model(days.takeLast(2))).bedTrend)
    }

    // ---- a night with no recorded sleep ----

    private fun missedToday(min: Int) = SleepDay(today, null, emptyList(), min, 3.0, missed = true)

    @Test
    fun upAllNightSaysSoAndDrawsAZeroBar() {
        val s = BodyBuilder.sleep(model(sevenNights.dropLast(1) + missedToday(0), lastNight = null))
        assertEquals("Up all night.\nBed by 22:45.", s.directive)
        val last = s.nights.last()
        assertEquals(0, last.asleepMin)
        // a night with no sleep is a bar of zero, not a gap
        assertTrue(last.hasData)
        assertEquals("Last night · No sleep recorded · 7h 45 short of your 7h 45 need.", last.detail)
        assertEquals(7, s.nights.size)
    }

    @Test
    fun enteredHoursAreANormalNightThroughDebt() {
        val s = BodyBuilder.sleep(model(sevenNights.dropLast(1) + missedToday(240), lastNight = null))
        assertEquals("A little behind.\nBed by 22:45.", s.directive)
        assertEquals(240, s.nights.last().asleepMin)
        assertEquals("Last night · Entered by you · 4h 00 asleep · 3h 45 short of your 7h 45 need.", s.nights.last().detail)
    }

    @Test
    fun anEnteredNightWithNapsSaysSo() {
        val nap = SleepRecord(at(today, 14, 10), at(today, 14, 30), 20)
        val day = SleepDay(today, null, listOf(nap), 0, 3.0, missed = true)
        val last = BodyBuilder.sleep(model(sevenNights.dropLast(1) + day, lastNight = null)).nights.last()
        assertEquals(20, last.napMin)
        assertEquals("Last night · No sleep recorded + 20 min nap · 7h 25 short of your 7h 45 need.", last.detail)
    }

    @Test
    fun bodyCarriesTheNightLineVitalsAndVerdict() {
        // 30 nights at 58 with two missing, last night's stages 252 + 80 + 117
        val sigs = nights().filterNot { it.date == today.minusDays(2) || it.date == today.minusDays(10) }
        val b0 = at(today.minusDays(1), 23)
        fun span(from: Int, to: Int, st: Stage) = StageSpan(b0.plusSeconds(from * 60L), b0.plusSeconds(to * 60L), st)
        val stages = listOf(span(0, 252, Stage.LIGHT), span(252, 332, Stage.DEEP), span(332, 449, Stage.REM))
        val b = BodyBuilder.body(model(sevenNights.dropLast(1) + night(today, 449, stages = stages), sigs = sigs))
        assertEquals(30, b.hrvSeries.size)
        assertEquals(30, b.hrvDates.size)
        assertEquals(today, b.hrvDates.last())
        assertTrue(b.hrvSeries[27].isNaN())
        assertTrue(b.hrvSeries[19].isNaN())
        assertEquals(58f, b.hrvSeries[29])
        assertEquals(58, b.hrvWeekAvg)
        assertEquals("7h 29", b.sleepTotal)
        assertEquals("14.5", b.breathing?.value)
        assertEquals("96", b.bloodOxygen?.value)
        assertEquals("47", b.vo2?.value)
        assertNull(BodyBuilder.body(model(sevenNights, vo2 = null)).vo2)
        assertEquals("", BodyBuilder.body(model(sevenNights)).sleepTotal)
        val none = BodyBuilder.body(model(sevenNights, sigs = emptyList()))
        assertTrue(none.hrvSeries.isEmpty())
        assertNull(none.hrvWeekAvg)
        assertNull(none.breathing)
    }

    @Test
    fun hrvDetailKeepsUpTo90NightsAndMoverDirections() {
        val long = (0 until 90).map { NightSignals(today.minusDays((89 - it).toLong()), 58.0 + it % 5, 54.0, 14.5, 96.0, 440) }
        val h = BodyBuilder.hrv(model(sevenNights, sigs = long))
        assertEquals(90, h.series.size)
        assertEquals(90, h.dates.size)
        assertEquals("30-night average", h.stats[1].first)
        assertTrue(h.movers.all { it.direction == MoverDirection.DOWN })
        assertTrue(BodyBuilder.vo2(model()).movers.all { it.direction == MoverDirection.UP })
    }

    @Test
    fun sleepSceneMarks() {
        val s = BodyBuilder.sleep(model(sevenNights, ideal = at(today, 22, 15)))
        assertEquals("22:15", s.target)
        assertEquals("22:00", s.windDown) // 45 min before 22:45
        assertEquals("07:00", s.wake)
        assertEquals("8h 00 asleep \u00b7 up 07:00", s.asleepLabel) // 22:45 to 07:00 less 15 min to fall asleep
        assertEquals(listOf("Last night" to "23:00", "Tue" to "23:00", "Mon" to "23:00"), s.prior)
        assertTrue(s.reminderOn)
        // no target once tonight is within reach of it, and none when the reminder is off
        val near = BodyBuilder.sleep(model(sevenNights, ideal = at(today, 22, 40),
            profile = Profile(40, true, 75.0, windDownReminder = false)))
        assertNull(near.target)
        assertFalse(near.reminderOn)
    }

    @Test
    fun regularityTargetLine() {
        val r = BodyBuilder.regularity(model(sevenNights, ideal = at(today, 22, 15)))
        assertEquals(22.25f, r.targetIdealBed!!, 0.01f)
        assertTrue(r.targetIdealBed!! < r.targetBed!!)
        assertNull(BodyBuilder.regularity(model(sevenNights)).targetIdealBed)
    }

    /** Readiness 4.2: a wearable that sends heart rate and sleep, nothing else. */
    private val hrAndSleepOnly = (0 until 30).map { NightSignals(today.minusDays((29 - it).toLong()), null, 54.0, null, null, 440) }

    @Test fun heartRateAndSleepOnlyDeviceSaysWhatItLacks() {
        val m = model(sevenNights, sigs = hrAndSleepOnly, range = null)
        assertEquals(setOf(DeviceSignal.HRV, DeviceSignal.STAGES, DeviceSignal.BREATHING, DeviceSignal.BLOOD_OXYGEN), DeviceSignals.missing(m))
        val b = BodyBuilder.body(m)
        assertEquals("not available from your device", b.hrv.note)
        assertEquals("Your device doesn\u2019t record HRV. Elio plans from your sleep and resting heart rate.", b.hrvVerdict)
        assertEquals("not available from your device", b.tiles.first { it.label.startsWith("Breathing") }.note)
        assertEquals("not available from your device", b.tiles.first { it.label.startsWith("Blood oxygen") }.note)
        assertEquals("54", b.tiles.first { it.label.startsWith("Resting") }.value)
        assertEquals("Your device doesn\u2019t record sleep stages.\nElio plans from your total sleep.", BodyBuilder.stages(m).title)
        assertEquals("Not available from your device", BodyBuilder.sleep(m).stagesSub)
        assertEquals("Your device doesn\u2019t record HRV.\nElio plans from your sleep and resting heart rate.", BodyBuilder.hrv(m).headline)
    }

    @Test fun aNewUserIsNotToldTheirDeviceLacksAnything() {
        assertEquals(emptySet<DeviceSignal>(), DeviceSignals.missing(model(sevenNights.takeLast(2), sigs = hrAndSleepOnly)))
        assertEquals("no data yet", BodyBuilder.body(model(sevenNights.takeLast(2), sigs = hrAndSleepOnly)).hrv.note)
        // a device that sends HRV, breathing and oxygen is not flagged for them
        assertEquals(setOf(DeviceSignal.STAGES), DeviceSignals.missing(model(sevenNights, sigs = nights())))
    }

    @Test fun sleepSaysTheBaselineIsStillBeingLearned() {
        // the shared model says 30 nights; a week in is set here
        val l = BodyBuilder.sleep(model(sevenNights).copy(nightsAvailable = 7)).learning!!
        assertEquals("Learning your baseline \u00b7 night 7 of 14", l.line)
        assertEquals("Sleep need 7h 45, from your nights so far. Recovery signals start at night 14.", l.sub)
        assertEquals(null, BodyBuilder.sleep(model(sevenNights).copy(nightsAvailable = 14)).learning)
    }
}
