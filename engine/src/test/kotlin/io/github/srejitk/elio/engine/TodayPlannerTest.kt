package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.*

class TodayPlannerTest {
    private val zone = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 10, 22)
    private fun at(h: Int, m: Int = 0): Instant = day.atTime(h, m).atZone(zone).toInstant()
    private val rates = mapOf(
        Activity.WALK to 1.0, Activity.RUN to 6.0, Activity.TABLE_TENNIS to 7.5,
        Activity.STRENGTH to 5.0, Activity.MEDITATION to 0.0, Activity.OTHER to 4.0, Activity.BADMINTON to 8.0,
    )
    private val windows = listOf(
        Window(WindowKind.SHARP, LocalTime.of(9, 0), LocalTime.of(12, 0)),
        Window(WindowKind.DIP, LocalTime.of(14, 0), LocalTime.of(16, 0)),
    )

    private fun input(
        budget: Int = 900, spent: Int = 60, level: Level = Level.NORMAL, now: Instant = at(10, 40),
        lastCall: Instant? = at(13, 0), lightsOut: Instant = at(22, 30), windows: List<Window> = this.windows,
    ) = PlanInput(now, zone, budget, spent, level, rates, windows, lastCall, lightsOut, emptyList(), defaults = Defaults.ORIGINAL)

    @Test fun windDownFollowsTheLead() {
        val before = TodayPlanner.plan(input().copy(windDownLeadMin = 60, now = at(20, 30)))
        assertEquals(TimedAction(LocalTime.of(21, 30), ActionKind.WIND_DOWN), before.actions.first { it.at.hour == 21 })
        assertEquals(Directive.WIND_DOWN, TodayPlanner.plan(input().copy(windDownLeadMin = 60, now = at(21, 40))).directive)
        // 30 min lead: at 21:40 it has not started yet
        assertEquals(Directive.EASY_EVENING, TodayPlanner.plan(input().copy(windDownLeadMin = 30, now = at(21, 40))).directive)
    }

    @Test fun example_room() {
        val p = TodayPlanner.plan(input())
        assertEquals(840, p.leftPts)
        assertEquals(listOf(RoomOption(Activity.TABLE_TENNIS, 75), RoomOption(Activity.RUN, 95)), p.roomFor)
        assertEquals(Directive.PUSH, p.directive)
    }

    @Test fun spent_budget() {
        val p = TodayPlanner.plan(input(spent = 900))
        assertEquals(Directive.BUDGET_SPENT, p.directive)
        assertTrue(p.roomFor.isEmpty())
    }

    @Test fun directiveByLevel() {
        assertEquals(Directive.STEADY, TodayPlanner.plan(input(level = Level.LIGHTER)).directive)
        assertEquals(Directive.EASY, TodayPlanner.plan(input(level = Level.LIGHTER_PLUS)).directive)
        assertEquals(Directive.PUSH, TodayPlanner.plan(input(spent = 450)).directive)
        assertEquals(Directive.EASY_SESSION, TodayPlanner.plan(input(spent = 451)).directive)
    }

    @Test fun shortNightsAreNamedOnALighterDay() {
        fun line(level: Level, now: Instant = at(10, 40)) = TodayPlanner.plan(input(level = level, now = now).copy(shortNights = true)).directive
        assertEquals(Directive.STEADY_AFTER_SHORT_NIGHTS, line(Level.LIGHTER))
        assertEquals(Directive.EASY_AFTER_SHORT_NIGHTS, line(Level.LIGHTER_PLUS))
        // the evening still talks about bed
        assertEquals(Directive.EASY_EVENING, line(Level.LIGHTER_PLUS, at(21, 0)))
    }

    @Test fun unsureAppDoesNotTellYouToPush() {
        assertEquals(Directive.BY_FEEL, TodayPlanner.plan(input(spent = 450).copy(confident = false)).directive)
        // the other lines are not pushes, so they stay
        assertEquals(Directive.EASY_SESSION, TodayPlanner.plan(input(spent = 451).copy(confident = false)).directive)
        assertEquals(Directive.STEADY, TodayPlanner.plan(input(level = Level.LIGHTER).copy(confident = false)).directive)
    }

    @Test fun actionsFutureOnlyMax3KeepsBed() {
        val all = TodayPlanner.plan(input(now = at(10, 0)))
        assertEquals(
            listOf(
                TimedAction(LocalTime.of(14, 0), ActionKind.DIP),
                TimedAction(LocalTime.of(21, 45), ActionKind.WIND_DOWN),
                TimedAction(LocalTime.of(22, 30), ActionKind.BED),
            ),
            all.actions,
        )
        val late = TodayPlanner.plan(input(now = at(15, 0)))
        assertEquals(
            listOf(TimedAction(LocalTime.of(21, 45), ActionKind.WIND_DOWN), TimedAction(LocalTime.of(22, 30), ActionKind.BED)),
            late.actions,
        )
        assertTrue(TodayPlanner.plan(input(now = at(23, 0))).actions.isEmpty())
    }

    @Test fun noLastCallOrDip() {
        val p = TodayPlanner.plan(input(now = at(10, 0), lastCall = null, windows = emptyList()))
        assertEquals(listOf(ActionKind.WIND_DOWN, ActionKind.BED), p.actions.map { it.kind })
    }

    @Test fun negativeLeftClampedZero() {
        val p = TodayPlanner.plan(input(spent = 1200))
        assertEquals(0, p.leftPts)
        assertTrue(p.roomFor.isEmpty())
    }

    @Test fun roomKeepsFirstTwoWithAtLeast10Min() {
        val p = TodayPlanner.plan(input(spent = 700)) // left 200 -> spendable 140
        assertEquals(listOf(RoomOption(Activity.TABLE_TENNIS, 15), RoomOption(Activity.RUN, 20)), p.roomFor)
        val q = TodayPlanner.plan(input(spent = 860)) // spendable 28: TT, RUN, STRENGTH under 10 min
        assertEquals(listOf(RoomOption(Activity.WALK, 25)), q.roomFor)
    }

    @Test fun roomLeadsWithWhatTheUserActuallyDoes() {
        val walker = input(spent = 700).copy(recent = listOf(Activity.WALK, Activity.WALK, Activity.RUN))
        // spendable 140: walks first (140 min), then running (20 min); table tennis drops to third and is cut
        assertEquals(listOf(RoomOption(Activity.WALK, 140), RoomOption(Activity.RUN, 20)), TodayPlanner.plan(walker).roomFor)
        // one table tennis game against three walks still loses; a tie keeps the fixed order
        val tie = input(spent = 700).copy(recent = listOf(Activity.RUN, Activity.TABLE_TENNIS))
        assertEquals(listOf(RoomOption(Activity.TABLE_TENNIS, 15), RoomOption(Activity.RUN, 20)), TodayPlanner.plan(tie).roomFor)
    }

    @Test fun badmintonLeadsTheRoomOnceItIsWhatTheUserPlays() {
        // spendable 140 -> badminton at 8 pts/min is 15 min, then table tennis 15 min
        val player = input(spent = 700).copy(recent = listOf(Activity.BADMINTON, Activity.BADMINTON, Activity.TABLE_TENNIS))
        assertEquals(listOf(RoomOption(Activity.BADMINTON, 15), RoomOption(Activity.TABLE_TENNIS, 15)), TodayPlanner.plan(player).roomFor)
    }

    @Test fun aNewUserStartsWithHalfAnHourOfSomethingEveryoneCanDo() {
        val new = input(budget = 400, spent = 0).copy(defaults = Defaults.GENERAL)
        assertEquals(listOf(RoomOption(Activity.WALK, 30), RoomOption(Activity.RUN, 30)), TodayPlanner.plan(new).roomFor)
        // what they do leads and is not capped: 280 spendable is 35 min of table tennis
        val player = new.copy(recent = listOf(Activity.TABLE_TENNIS))
        assertEquals(listOf(RoomOption(Activity.TABLE_TENNIS, 35), RoomOption(Activity.WALK, 30)), TodayPlanner.plan(player).roomFor)
    }

    @Test fun aMissingNightIsDueByTheWakeTimeForNewUsersOnly() {
        assertEquals(LocalTime.of(10, 0), Defaults.GENERAL.nightDue(LocalTime.of(7, 30)))
        assertEquals(LocalTime.of(13, 30), Defaults.GENERAL.nightDue(LocalTime.of(11, 0)))
        assertEquals(LocalTime.of(23, 59), Defaults.GENERAL.nightDue(LocalTime.of(22, 0)))
        assertEquals(LocalTime.of(10, 0), Defaults.ORIGINAL.nightDue(LocalTime.of(11, 0)))
    }

    @Test fun actionTimesAreInTheUsersZone() {
        val ist = ZoneId.of("Asia/Kolkata")
        val p = TodayPlanner.plan(input(now = at(10, 0)).copy(zone = ist, lightsOut = at(17, 0)))
        assertTrue(p.actions.any { it.kind == ActionKind.BED && it.at == LocalTime.of(22, 30) })
    }

    @Test fun pastBedtime() {
        val p = TodayPlanner.plan(input(now = at(22, 48)))
        assertEquals(Directive.PAST_BEDTIME, p.directive)
        assertTrue(p.roomFor.isEmpty())
    }

    @Test fun pastBedtimeNextDay() {
        val p = TodayPlanner.plan(input(now = at(22, 30).plus(Duration.ofMinutes(108))))
        assertEquals(Directive.PAST_BEDTIME, p.directive)
    }

    @Test fun windDown() {
        val p = TodayPlanner.plan(input(now = at(22, 0)))
        assertEquals(Directive.WIND_DOWN, p.directive)
        assertTrue(p.roomFor.isEmpty())
    }

    @Test fun beforeWindDown() {
        assertEquals(Directive.EASY_EVENING, TodayPlanner.plan(input(now = at(21, 44))).directive)
    }

    @Test fun eveningNoSessions() {
        val p = TodayPlanner.plan(input(now = at(21, 0)))
        assertEquals(Directive.EASY_EVENING, p.directive)
        assertTrue(p.roomFor.isEmpty())
    }

    @Test fun eveningStartsAtTwoHours() {
        assertEquals(Directive.EASY_EVENING, TodayPlanner.plan(input(now = at(20, 30))).directive)
    }

    @Test fun beforeEvening() {
        val p = TodayPlanner.plan(input(now = at(20, 29)))
        assertEquals(Directive.PUSH, p.directive)
        assertTrue(p.roomFor.isNotEmpty())
    }

    @Test fun nightBeatsBudget() {
        assertEquals(Directive.PAST_BEDTIME, TodayPlanner.plan(input(spent = 900, now = at(22, 48))).directive)
    }

    @Test fun afterAHardDayItDoesNotTellYouToPush() {
        assertEquals(Directive.STEADY_AFTER_HARD_DAY, TodayPlanner.plan(input().copy(afterHardDay = true)).directive)
        // low recovery, a spent budget and the evening keep their own lines
        assertEquals(Directive.EASY, TodayPlanner.plan(input(level = Level.LIGHTER_PLUS).copy(afterHardDay = true)).directive)
        assertEquals(Directive.BUDGET_SPENT, TodayPlanner.plan(input(spent = 900).copy(afterHardDay = true)).directive)
    }
}
