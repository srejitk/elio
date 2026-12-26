package io.github.srejitk.elio.notify

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.WaterEntry
import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class NudgePlannerTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 10, 23)
    private fun at(h: Int, m: Int = 0, d: LocalDate = date): Instant = d.atTime(h, m).atZone(zone).toInstant()
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    private fun model(
        now: Instant = at(10), left: Int = 600, windDown: Boolean = true, off: Set<String> = emptySet(),
        wakeTarget: LocalTime = t(7), lastCall: Instant? = at(13),
        waterMl: Int = 0, waterGoalMl: Int? = null, lightsOut: Instant = at(22, 45),
        leadMin: Int = 45, action: String? = null, nights: Int = 20, level: Level = Level.NORMAL,
    ): DayModel {
        val snap = DaySnapshot(date, zone, now, Profile(30, true, 75.0, windDownReminder = windDown, eveningReview = false, nudgesOff = off, waterGoalMl = waterGoalMl,
            windDownLeadMin = leadMin, windDownAction = action),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, null, null,
            water = if (waterMl > 0) listOf(WaterEntry(at(8), waterMl)) else emptyList())
        val night = SleepDay(date, SleepRecord(at(0).minusSeconds(40 * 60), at(6, 40), 440), emptyList(), 440, 3.0)
        return DayModel(snap, emptyList(), if (nights > 0) night else null, 7.75, 0.4, RecoveryRead(emptySet(), level, 1.0, null),
            HrParams(54.0, 190.0, true), 900, false, emptyList(), 900 - left, at(7), lightsOut, emptyList(),
            listOf(Window(WindowKind.SHARP, t(9), t(12))), lastCall, 33.0,
            DayPlan(Directive.PUSH, left, emptyList(), emptyList()), nights, wakeTarget)
    }

    private fun Collection<Nudge>.of(k: NudgeKind) = firstOrNull { it.kind == k }

    @Test fun windDownFollowsTheChosenLeadAndNamesTheFirstMove() {
        val p = NudgePlanner.plan(model(leadMin = 60, action = "PHONE"), at(10))
        val n = p.of(NudgeKind.WIND_DOWN)!!
        assertEquals(at(21, 45), n.at)
        assertEquals("Put your phone down. Bed by 22:45", n.text)
        // no first move: the old text; a lead that is not a choice reads as 45
        val plain = NudgePlanner.plan(model(leadMin = 20), at(10)).of(NudgeKind.WIND_DOWN)!!
        assertEquals(at(22), plain.at); assertEquals("Bed by 22:45", plain.text)
    }

    @Test fun example() {
        val p = NudgePlanner.plan(model(), at(10))
        assertEquals(at(22), p.of(NudgeKind.WIND_DOWN)!!.at)
        assertEquals(at(13), p.of(NudgeKind.LAST_CALL)!!.at)
        assertEquals(at(23, 15), p.of(NudgeKind.STILL_UP)!!.at)
        assertEquals(p.map { it.at }.sorted(), p.map { it.at })
    }

    @Test fun onlyFuture() {
        val p = NudgePlanner.plan(model(now = at(14)), at(14))
        assertNull(p.of(NudgeKind.LAST_CALL))
    }

    @Test fun strapReminderComesOnlyWhenAskedFor() {
        assertNull(NudgePlanner.plan(model(), at(10)).of(NudgeKind.STRAP))
        val m = model().let { it.copy(snapshot = it.snapshot.copy(strapReminder = true)) }
        val n = NudgePlanner.plan(m, at(10)).of(NudgeKind.STRAP)!!
        assertEquals(at(22, 30), n.at)
        assertEquals("Put your strap on", n.title)
    }

    @Test fun windDownToggle() {
        assertNull(NudgePlanner.plan(model(windDown = false), at(10)).of(NudgeKind.WIND_DOWN))
    }

    @Test fun nudgesOff() {
        val p = NudgePlanner.plan(model(now = at(8), off = setOf("PEAK", "STILL_UP")), at(8))
        assertNull(p.of(NudgeKind.PEAK)); assertNull(p.of(NudgeKind.STILL_UP))
    }

    @Test fun peakOnlyWithBudget() {
        val p = NudgePlanner.plan(model(now = at(8)), at(8)).of(NudgeKind.PEAK)!!
        assertEquals(at(9), p.at); assertEquals("Sharp window now", p.title)
        assertEquals("Good time for a session, 09:00–12:00.", p.text)
        assertNull(NudgePlanner.plan(model(now = at(8), left = 300), at(8)).of(NudgeKind.PEAK))
    }

    @Test fun peakStaysQuietWhenTheAppDoesNotKnow() {
        assertNotNull(NudgePlanner.plan(model(now = at(8), nights = 14), at(8)).of(NudgeKind.PEAK))
        assertNull(NudgePlanner.plan(model(now = at(8), nights = 13), at(8)).of(NudgeKind.PEAK))
        assertNull(NudgePlanner.plan(model(now = at(8), nights = 0), at(8)).of(NudgeKind.PEAK))
        assertNull(NudgePlanner.plan(model(now = at(8), level = Level.LIGHTER), at(8)).of(NudgeKind.PEAK))
    }

    @Test fun peakStaysQuietAfterAHardDay() {
        assertNull(NudgePlanner.plan(model(now = at(8)).copy(easePts = 90), at(8)).of(NudgeKind.PEAK))
    }

    @Test fun morningLightNext() {
        assertEquals(at(7, 20, date.plusDays(1)), NudgePlanner.plan(model(), at(10)).of(NudgeKind.MORNING_LIGHT)!!.at)
        assertEquals(at(7, 20), NudgePlanner.plan(model(now = at(5)), at(5)).of(NudgeKind.MORNING_LIGHT)!!.at)
    }

    @Test fun weeklyNextMonday() {
        val mon = LocalDate.of(2026, 10, 26)
        assertEquals(at(9, 0, mon), NudgePlanner.plan(model(), at(10)).of(NudgeKind.WEEKLY)!!.at)
        assertEquals(at(9, 0, mon.plusDays(7)), NudgePlanner.plan(model(now = at(9, 0, mon)), at(9, 0, mon)).of(NudgeKind.WEEKLY)!!.at)
    }

    @Test fun weeklyOpensWeekTab() {
        // a tap on "Your week in Elio" must land on the Week tab, not just front the app
        assertEquals("week", NudgePlanner.plan(model(), at(10)).of(NudgeKind.WEEKLY)!!.route)
    }

    @Test fun texts() {
        val p = NudgePlanner.plan(model(), at(10))
        assertEquals("Coffee after this is still in your system at bedtime, 22:45.", p.of(NudgeKind.LAST_CALL)!!.text)
        assertEquals("Last call for coffee", p.of(NudgeKind.LAST_CALL)!!.title)
        assertEquals("Still up?", p.of(NudgeKind.STILL_UP)!!.title)
        assertEquals("Bed by 22:45 has passed. Phone down, lights low.", p.of(NudgeKind.STILL_UP)!!.text)
        assertEquals("Start winding down", p.of(NudgeKind.WIND_DOWN)!!.title)
        assertEquals("Bed by 22:45", p.of(NudgeKind.WIND_DOWN)!!.text)
    }

    private fun Collection<Nudge>.all(k: NudgeKind) = filter { it.kind == k }

    @Test fun hydrateKindHasItsOwnId() {
        assertEquals(2608, NudgeKind.HYDRATE.id)
        assertEquals(NudgeKind.values().size, NudgeKind.values().map { it.id }.toSet().size)
    }

    @Test fun hydrateBehindPaceGetsThreeDaytimeNudges() {
        val w = NudgePlanner.plan(model(now = at(10)), at(10)).all(NudgeKind.HYDRATE)
        assertEquals(listOf(at(10, 30), at(13), at(15, 30)), w.map { it.at })
        assertEquals("Water break", w.first().title)
        assertEquals("A glass now keeps you on pace.", w.first().text)
    }

    @Test fun hydrateSkipsSlotsYouAreAlreadyAheadOf() {
        // 1,000 ml by 08:00 beats the pace at 10:30 and 13:00 but not at 15:30 or 18:00
        val w = NudgePlanner.plan(model(waterMl = 1000), at(10)).all(NudgeKind.HYDRATE)
        assertEquals(listOf(at(15, 30), at(18)), w.map { it.at })
    }

    @Test fun hydrateNoneOnceGoalIsMet() {
        assertTrue(NudgePlanner.plan(model(waterMl = 2400), at(10)).all(NudgeKind.HYDRATE).isEmpty())
        assertTrue(NudgePlanner.plan(model(waterMl = 1500, waterGoalMl = 1500), at(10)).all(NudgeKind.HYDRATE).isEmpty())
    }

    @Test fun hydrateNoneAfterEveningCutoff() {
        assertTrue(NudgePlanner.plan(model(now = at(18, 30)), at(18, 30)).all(NudgeKind.HYDRATE).isEmpty())
        // an early bed pulls the cutoff in: bed 21:00 means nothing at or after 18:00
        val w = NudgePlanner.plan(model(now = at(14), lightsOut = at(21)), at(14)).all(NudgeKind.HYDRATE)
        assertEquals(listOf(at(15, 30)), w.map { it.at })
    }

    @Test fun hydrateHonoursNudgesOff() {
        assertTrue(NudgePlanner.plan(model(off = setOf("HYDRATE")), at(10)).all(NudgeKind.HYDRATE).isEmpty())
    }
}
