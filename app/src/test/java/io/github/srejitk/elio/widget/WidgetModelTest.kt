package io.github.srejitk.elio.widget

import io.github.srejitk.elio.app.CachedToday
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.GlanceUi
import io.github.srejitk.elio.ui.state.NowInput
import io.github.srejitk.elio.ui.state.PlannedSession
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.state.SessionPhase
import io.github.srejitk.elio.ui.state.TodayMode
import io.github.srejitk.elio.ui.state.TodayState
import io.github.srejitk.elio.ui.state.Tone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WidgetModelTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 15)
    private fun at(h: Int, m: Int = 0) = day.atTime(h, m).toInstant(zone).toEpochMilli()

    // the one evening every screen tells: table tennis at 20:00, 45 min, 280 pts; wind-down 22:45, lights out 23:30, alarm 06:50
    private val tt = PlannedSession(Activity.TABLE_TENNIS, "Table tennis", 20 * 60, 45, 280)
    private fun input(min: Int = 8 * 60, phase: SessionPhase = SessionPhase.PLANNED, lastCall: Int? = 14 * 60 + 20) =
        NowInput(min, tt, phase, spare = 323, lastCallMin = lastCall, coffeeNowMg = 12, windDownMin = 1365, bedMin = 1410, alarmMin = 410, needMin = 442)
    private val nights = listOf(414, 205, 232, 402, 399, 434, 449)
    private fun glance(i: NowInput = input(), cups: Int = 1, lastCall: Int? = i.lastCallMin) =
        GlanceUi(i, nights, "Tue 8", "Mon 14", lastCall, atBedMg = 12, cupNowMg = 45, cups = cups, safeMg = 40)

    private fun state(
        mode: TodayMode = TodayMode.NORMAL, tone: Tone = Tone.NORMAL, left: Int = 420,
        segments: List<Segment> = emptyList(), glance: GlanceUi? = glance(),
    ) = TodayState(mode, "Tue 15 Dec", "Push today", left, 900, tone, segments, emptyList(), "Room for table tennis",
        emptyList(), null, 14, null, glance = glance)
    private fun cached(s: TodayState = state(), d: LocalDate = day, savedAt: Long = at(8)) = CachedToday(d, s, savedAt)
    private fun today(nowMs: Long, c: CachedToday? = cached()) = WidgetModel.today(c, day, zone, nowMs, setUp = true)

    // ------------------------------------------------------------------ Today

    @Test fun todayTellsNowsNextStepInClockTimesAsTheDayMovesOn() {
        val c = cached(savedAt = at(8))
        // the same cache, drawn later: the hero moves on without a new reading (fresh within three hours)
        assertEquals("Walk 10 min outside", today(at(9), c).title)
        assertEquals("Coffee fits until 14:20", today(at(12), cached(savedAt = at(10))).title)
        val tonight = today(at(17), cached(savedAt = at(16)))
        assertEquals("Tonight at 20:00", tonight.eyebrow)
        assertEquals("Table tennis · 45 min", tonight.title)
        assertEquals("Starts at 20:00", today(at(19, 50), cached(savedAt = at(19))).eyebrow)
        assertEquals("Wind-down at 22:45", today(at(22), cached(state(glance = glance(input(phase = SessionPhase.DONE))), savedAt = at(21))).eyebrow)
    }

    @Test fun neverACountdown() {
        (6 * 60 until 24 * 60 step 5).forEach { m ->
            val t = today(at(m / 60, m % 60), cached(savedAt = at(m / 60, m % 60)))
            // "in 1h 20", "· 23 min", "Bed in 12 min" would all be wrong a minute later
            assertFalse("$m: ${t.eyebrow}", Regex("\\bin \\d|· \\d+ min").containsMatchIn(t.eyebrow))
        }
    }

    @Test fun eachHeroGetsItsOwnButton() {
        val walk = today(at(9))
        assertEquals(WidgetModel.Family.WALK, walk.family)
        assertEquals(WidgetModel.Button.Start(Activity.WALK), walk.button)
        assertEquals("Start walk", walk.cta)
        val coffee = today(at(12), cached(savedAt = at(11)))
        assertEquals(WidgetModel.Family.CAFFEINE, coffee.family)
        assertEquals(WidgetModel.Button.Coffee, coffee.button)
        val start = today(at(19, 50), cached(savedAt = at(19)))
        assertEquals(WidgetModel.Family.ACTIVITY, start.family)
        assertEquals(WidgetModel.Button.Start(Activity.TABLE_TENNIS), start.button)
    }

    @Test fun aRunningSessionShowsInsteadOfGoingBlank() {
        val running = state(glance = glance(input(min = 20 * 60 + 5, phase = SessionPhase.RUNNING).copy(runningMin = 5)))
        val t = today(at(20, 24), cached(running, savedAt = at(20, 5)))
        assertEquals("Table tennis · since 20:00", t.eyebrow)
        assertEquals("Your session is running", t.title)
        assertEquals(WidgetModel.Button.Open(WidgetModel.Tap.SESSION), t.button)
        assertEquals(WidgetModel.Tap.SESSION, t.tap)
    }

    @Test fun aPlannedSessionNotStartedTurnsIntoStillTimeThenTooLate() {
        val c = cached(savedAt = at(20, 30))
        assertEquals("Still time for table tennis", today(at(21, 5), c).title)
        assertEquals("Wind-down at 22:45", today(at(22, 10), c).eyebrow)
    }

    @Test fun pointsSayLeftOverOrReserveAsTheTodayCardDoes() {
        assertEquals("420", today(at(9)).pts)
        assertEquals("pts left · of 900", today(at(9)).ptsUnit)
        val over = today(at(9), cached(state(left = -80)))
        assertEquals("80", over.pts)
        assertEquals("pts over · of 900", over.ptsUnit)
        val segs = listOf(Segment(Activity.TABLE_TENNIS, 280, false), Segment(null, 20, true))
        assertEquals("pts in reserve · of 900", today(at(9), cached(state(segments = segs, left = 20))).ptsUnit)
    }

    @Test fun estimatedShowsTheDayTotal() {
        val t = today(at(9), cached(state(tone = Tone.ESTIMATED)))
        assertEquals("~900", t.pts)
        assertEquals("pts today", t.ptsUnit)
    }

    @Test fun oldPointsSayTheirAgeAndLoseTheButton() {
        val old = today(at(12, 10), cached(savedAt = at(8)))
        assertTrue(old.stale)
        assertEquals("As of 08:00 · open Elio to update", old.eyebrow)
        assertEquals("~420", old.pts)
        assertNull(old.button)
        assertNull(old.cta)
    }

    @Test fun notSetUpAsksForSetUp() {
        val t = WidgetModel.today(null, day, zone, at(9), setUp = false)
        assertEquals("Set up Elio to plan your day", t.title)
        assertEquals(WidgetModel.Button.Open(WidgetModel.Tap.FIRST_RUN), t.button)
        assertNull(t.pts)
    }

    @Test fun yesterdaysOrLoadingCacheIsNotToday() {
        assertEquals(WidgetModel.OPEN, today(at(9), cached(d = day.minusDays(1))).title)
        assertEquals(WidgetModel.OPEN, today(at(9), cached(state(mode = TodayMode.LOADING))).title)
        assertEquals(WidgetModel.OPEN, today(at(9), null).title)
    }

    @Test fun anOlderCacheWithoutGlanceFallsBackToTheDirective() {
        val t = today(at(9), cached(state(glance = null)))
        assertEquals("Push today", t.title)
        assertEquals("420", t.pts)
    }

    // ------------------------------------------------------------------ Tonight

    @Test fun tonightLooksBackInTheMorningAndAheadAfter() {
        val morning = WidgetModel.tonight(cached(), day, zone, at(9))
        assertEquals("Last night", morning.eyebrow)
        assertEquals("7h29", morning.big)
        assertEquals("7 min over your 7h 22 need", morning.line)
        val day2 = WidgetModel.tonight(cached(), day, zone, at(15))
        assertEquals("Lights out", day2.eyebrow)
        assertEquals("23:30", day2.big)
        assertEquals("Wind-down 22:45 · alarm 06:50", day2.line)
        assertEquals(WidgetModel.Tap.SLEEP, day2.tap)
        assertEquals(nights, day2.nights)
    }

    @Test fun fromWindDownTonightOpensWindDown() {
        val t = WidgetModel.tonight(cached(), day, zone, at(22, 50))
        assertEquals("Wind-down · lights out", t.eyebrow)
        assertEquals(WidgetModel.Tap.WIND_DOWN, t.tap)
        // past midnight it is still the same evening
        assertEquals(WidgetModel.Tap.WIND_DOWN, WidgetModel.tonight(cached(), day, zone, day.plusDays(1).atTime(0, 20).toInstant(zone).toEpochMilli()).tap)
    }

    @Test fun tonightWithNothingYet() {
        val t = WidgetModel.tonight(null, day, zone, at(15))
        assertEquals("Nothing yet", t.big)
        assertTrue(t.bigIsWord)
        assertTrue(t.nights.isEmpty())
    }

    // ------------------------------------------------------------------ Coffee

    @Test fun coffeeBeforeAndAfterLastCall() {
        val before = WidgetModel.coffee(cached(), day, zone, at(12))
        assertEquals("Coffee fits until", before.eyebrow)
        assertEquals("14:20", before.big)
        assertEquals("~12 mg at 23:30 so far. Safe under 40.", before.line)
        assertTrue(before.loud)
        val after = WidgetModel.coffee(cached(), day, zone, at(14, 21))
        assertEquals("Done for today", after.big)
        assertEquals("A cup now leaves ~45 mg at bed, over the 40 line.", after.line)
        assertFalse(after.loud)
    }

    @Test fun coffeeBeforeTheFirstCup() {
        val c = cached(state(glance = glance(cups = 0)))
        assertEquals("Nothing in you yet. The sleep-safe line is 40 mg at 23:30.", WidgetModel.coffee(c, day, zone, at(8)).line)
    }

    @Test fun noRoomLeftIsDoneForToday() {
        val c = cached(state(glance = glance(lastCall = null)))
        assertEquals("Done for today", WidgetModel.coffee(c, day, zone, at(9)).big)
    }

    // ------------------------------------------------------------------ refresh

    @Test fun theNextRefreshIsWhereTheWordsChange() {
        assertEquals(at(11), WidgetModel.nextChangeMs(cached(), zone, at(9)))
        // at 12:00 the coffee hero holds until 14:30, but last call passes at 14:20
        assertEquals(at(14, 21), WidgetModel.nextChangeMs(cached(), zone, at(12)))
        assertEquals(at(14, 30), WidgetModel.nextChangeMs(cached(), zone, at(14, 25)))
        assertNull(WidgetModel.nextChangeMs(cached(state(glance = null)), zone, at(9)))
    }

    // ------------------------------------------------------------------ bar

    @Test fun barNeverExceedsNineSegmentsAndKeepsTheReserve() {
        val many = (1..12).map { Segment(if (it % 2 == 0) Activity.WALK else Activity.RUN, 10 * it, false) } + Segment(null, 200, true)
        val bar = WidgetModel.barSegments(many)
        assertEquals(WidgetModel.MAX_BAR_SEGMENTS, bar.size)
        assertNull(bar.last().activity)
        assertEquals(many.sumOf { it.pts }, bar.sumOf { it.pts })
    }

    @Test fun mergedSegmentTakesTheLargerOnesLook() {
        val segs = listOf(Segment(Activity.WALK, 5, false), Segment(Activity.RUN, 6, true), Segment(Activity.STRENGTH, 500, false))
        assertEquals(listOf(Segment(Activity.RUN, 11, true), Segment(Activity.STRENGTH, 500, false)), WidgetModel.barSegments(segs, max = 2))
    }
}
