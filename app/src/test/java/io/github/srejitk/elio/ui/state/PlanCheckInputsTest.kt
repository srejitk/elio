package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.PlannedDay
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.engine.NightSignals
import io.github.srejitk.elio.engine.PlanPart
import io.github.srejitk.elio.engine.SleepRecord
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class PlanCheckInputsTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(s: String): Instant = LocalDateTime.parse(s).atZone(zone).toInstant()
    private fun at(d: LocalDate, t: LocalTime): Instant = d.atTime(t).atZone(zone).toInstant()

    /** A goal of 23:00 to 06:30; every night starts at 22:50 except those after the dates in [late], at 00:40. */
    private fun model(late: Set<LocalDate> = emptySet(), nights: Int = 60, goal: LocalTime? = LocalTime.of(23, 0), skip: Set<LocalDate> = emptySet()): DayModel {
        val evenings = (1L..nights).map(today::minusDays).filter { it !in skip }
        val sleep = evenings.map { d ->
            val start = if (d in late) at(d.plusDays(1), LocalTime.of(0, 40)) else at(d, LocalTime.of(22, 50))
            SleepRecord(start, at(d.plusDays(1), LocalTime.of(6, 30)), if (d in late) 330 else 440)
        }
        val signals = evenings.map { NightSignals(it.plusDays(1), if (it in late) 48.0 else 58.0, 55.0, null, null, null) }.sortedBy { it.date }
        return DayModelFactory.build(DaySnapshot(today, zone, at(today, LocalTime.of(10, 0)),
            Profile(40, true, 70.0, targetWake = LocalTime.of(6, 30), goalBed = goal),
            sleep, signals, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, null, null))
    }

    private fun PlanCheckInput.on(d: LocalDate) = days.single { it.date == d }

    @Test fun aNightIsJudgedByItsOwnEveningAndFollowedByItsOwnMorning() {
        val lateDay = today.minusDays(5)
        val i = planCheckInput(model(setOf(lateDay)), emptyMap(), emptyList(), emptyList())
        assertEquals(42, i.days.size)
        assertEquals(today.minusDays(1), i.days.last().date)
        val d = i.on(lateDay)
        assertEquals(false, d.kept[PlanPart.BED]); assertEquals(330, d.sleepMin); assertEquals(48.0, d.hrvMs!!, 0.0)
        assertEquals(41, i.days.count { it.kept[PlanPart.BED] == true })
        assertEquals("Last night: in bed 22:50, plan 23:00.", i.latest[PlanPart.BED])
        assertEquals("Bed by 23:00 tonight.", i.next[PlanPart.BED])
    }

    @Test fun theKeptPlanWinsOverTodaysSettings() {
        val d = today.minusDays(5)
        val i = planCheckInput(model(setOf(d)), emptyMap(), emptyList(), listOf(PlannedDay(d, at(d.plusDays(1), LocalTime.of(0, 30)), 900)))
        assertEquals("00:40 against a 00:30 plan", true, i.on(d).kept[PlanPart.BED])
        assertEquals(41, i.workedOut)
    }

    @Test fun aNightNotRecordedSaysNothing() {
        val d = today.minusDays(3)
        val i = planCheckInput(model(skip = setOf(d)), emptyMap(), emptyList(), emptyList())
        assertTrue(i.on(d).kept.isEmpty()); assertNull(i.on(d).sleepMin)
    }

    @Test fun beforeAWeekOfNightsNoPlanIsWorkedOut() {
        val i = planCheckInput(model(nights = 10), emptyMap(), emptyList(), emptyList())
        assertEquals(3, i.workedOut) // the evenings with seven nights already behind them
        assertTrue(i.days.take(39).all { it.kept.isEmpty() })
    }

    @Test fun coffeeIsJudgedOnlyOnDaysItWasLogged() {
        val doses = listOf("2026-12-10T09:00" to 95.0, "2026-12-11T19:00" to 95.0, "2026-12-13T08:15" to 95.0).map { (t, mg) -> CaffeineDose(at(t), mg) }
        val i = planCheckInput(model(), emptyMap(), doses, emptyList())
        assertEquals(mapOf(10 to true, 11 to false, 13 to true), i.days.filter { PlanPart.COFFEE in it.kept }.associate { it.date.dayOfMonth to it.kept[PlanPart.COFFEE] })
        assertTrue(i.latest[PlanPart.COFFEE]!!.startsWith("Yesterday: last cup 08:15, last call "))
    }

    @Test fun pointsAreJudgedAgainstThatDaysBudget() {
        val pts = (1L..42).associate { today.minusDays(it) to 500 } + mapOf(today.minusDays(2) to 1500)
        val i = planCheckInput(model(), pts, emptyList(), listOf(PlannedDay(today.minusDays(1), at(today.minusDays(1), LocalTime.of(23, 0)), 450)))
        assertEquals(false, i.on(today.minusDays(2)).kept[PlanPart.BUDGET])
        assertEquals(true, i.on(today.minusDays(4)).kept[PlanPart.BUDGET])
        assertEquals("500 against the 450 it was given", false, i.on(today.minusDays(1)).kept[PlanPart.BUDGET])
        assertEquals("Yesterday: 500 of 450 pts.", i.latest[PlanPart.BUDGET])
        // the first week of points has no real budget to be held to
        assertNull(i.on(today.minusDays(42)).kept[PlanPart.BUDGET])
        assertNull(i.on(today.minusDays(36)).kept[PlanPart.BUDGET])
    }

    @Test fun lateNightsReachTheScreenAsAnEffect() {
        val late = (1L..42).filter { it % 3 == 0L }.map(today::minusDays).toSet()
        val ui = PlanCheckBuilder.build(planCheckInput(model(late), emptyMap(), emptyList(), emptyList()))
        assertEquals(PlanCheckKind.HELPS, ui.kind)
        assertEquals("On nights you were in bed by the plan, you slept 1h 50 longer and HRV was 10 ms higher.", ui.line)
        assertEquals("Bed by 23:00 tonight.", ui.next)
    }
}
