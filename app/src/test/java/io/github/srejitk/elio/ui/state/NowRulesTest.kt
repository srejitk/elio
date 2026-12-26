package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.Activity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NowRulesTest {
    private val tt = PlannedSession(Activity.TABLE_TENNIS, "Table tennis", 1200, 45, 280)
    private fun at(m: Int, phase: SessionPhase = SessionPhase.PLANNED, session: PlannedSession? = tt, last: Int? = 860, mg: Int? = 52, spare: Int = 120) =
        NowInput(nowMin = m, session = session, phase = phase, lastCallMin = last, coffeeNowMg = mg, spare = spare)

    @Test fun planned_example() {
        val h = NowRules.hero(NowInput(nowMin = 1190, session = tt, phase = SessionPhase.PLANNED))
        assertEquals("Starts at 20:00 · in 10 min", h.eyebrow)
        assertEquals("Table tennis · 45 min", h.title)
        assertEquals("280 pts set aside. Elio tells you when to ease off.", h.why)
        assertEquals("Start session", h.cta); assertEquals(NowAction.START_SESSION, h.action)
    }

    @Test fun sessionRunning() {
        val h = NowRules.hero(NowInput(nowMin = 1215, session = tt, phase = SessionPhase.RUNNING, runningMin = 15))
        assertEquals("Table tennis · 15 min in", h.eyebrow)
        assertEquals("Your session is running", h.title)
        assertEquals("Elio is reading your strap and will tell you when to ease off. Ends around 20:45.", h.why)
        assertEquals("Back to session", h.cta); assertEquals(NowAction.BACK_TO_SESSION, h.action)
        // running beats every band
        for (m in listOf(300, 700, 900, 1000, 1300, 1400)) {
            assertEquals("Your session is running", NowRules.hero(at(m, SessionPhase.RUNNING)).title)
        }
        assertEquals("Your session is running", NowRules.hero(NowInput(nowMin = 1215, phase = SessionPhase.RUNNING, runningMin = 15)).title)
    }

    @Test fun sessionDone() {
        val h = NowRules.hero(NowInput(nowMin = 1300, session = tt, phase = SessionPhase.DONE, donePts = 264))
        assertEquals("Wind-down at 22:45 · in 65 min", h.eyebrow)
        assertEquals("An easy evening", h.title)
        assertEquals("Table tennis is done, 264 pts. Lights low from 22:45 gets you to bed by 23:30.", h.why)
        assertEquals("See tonight’s plan", h.cta); assertEquals(NowTint.SLEEP, h.tint)
    }

    @Test fun missedStillTime() {
        val h = NowRules.hero(NowInput(nowMin = 1270, session = tt, phase = SessionPhase.MISSED))
        assertEquals("Planned for 20:00 · not started", h.eyebrow)
        assertEquals("Still time for table tennis", h.title)
        assertEquals("45 min from 21:15 ends at 22:00, before your 22:45 wind-down. After 22:00 it would run into it.", h.why)
        assertEquals("Start session", h.cta)
        assertNull(h.alt)
    }

    @Test fun missedTooLate() {
        val h = NowRules.hero(NowInput(nowMin = 1325, session = tt, phase = SessionPhase.MISSED))
        assertEquals("Table tennis didn’t happen", h.eyebrow)
        assertEquals("Too late for it tonight", h.title)
        assertEquals("45 min now would run into your 22:45 wind-down. The 280 pts went back to spare; tomorrow starts fresh.", h.why)
    }

    @Test fun missedOnlyBetween2100And2200() {
        assertEquals("Planned for 20:00 · not started", NowRules.hero(at(1260, SessionPhase.MISSED)).eyebrow)
        assertEquals("Planned for 20:00 · not started", NowRules.hero(at(1320, SessionPhase.MISSED)).eyebrow)
        assertEquals("Table tennis didn’t happen", NowRules.hero(at(1321, SessionPhase.MISSED)).eyebrow)
        // before 21:00 a missed flag does not show the missed copy
        assertNull(NowRules.hero(at(1259, SessionPhase.MISSED)).alt)
    }

    @Test fun windDownNow() {
        val h = NowRules.hero(NowInput(nowMin = 1370, session = tt, phase = SessionPhase.DONE))
        assertEquals("Bed in 40 min", h.eyebrow)
        assertEquals("Wind down now", h.title)
        assertEquals("Lights out at 23:30 gives you 7h 20 before your 06:50 alarm.", h.why)
        assertEquals("Open wind-down", h.cta)
    }

    @Test fun morningBandEdges() {
        val h = NowRules.hero(at(659))
        assertEquals("Morning light, until 11:00", h.eyebrow)
        assertEquals("Walk 10 min outside", h.title)
        assertEquals("Daylight before 11:00 moves your body clock earlier, so 23:30 comes easier tonight.", h.why)
        assertEquals("Start walk", h.cta); assertEquals(NowTint.ACTIVITY, h.tint)
        assertEquals("Coffee fits until 14:20", NowRules.hero(at(660)).title)
    }

    @Test fun middayCoffee() {
        val h = NowRules.hero(at(700))
        assertEquals("Room for one more cup", h.eyebrow)
        assertEquals("A filter coffee now leaves ~52 mg at 23:30. The sleep-safe line is 40 mg.", h.why)
        assertEquals("Log a coffee", h.cta); assertEquals(NowTint.CAFFEINE, h.tint)
        assertEquals("Walk 15 min", h.alt!!.title)
        val late = NowRules.hero(at(869, last = 860 + 40))
        assertEquals("Coffee is done for today", NowRules.hero(at(869, last = 800)).title)
        assertEquals("Today’s caffeine", NowRules.hero(at(869, last = 800)).eyebrow)
        assertEquals("Coffee fits until 15:00", late.title)
    }

    @Test fun dipWithLastCallPassed() {
        val h = NowRules.hero(at(930, last = 860, mg = 45))
        assertEquals("In the dip until 16:30 · 60 min", h.eyebrow)
        assertEquals("Walk 10 min", h.title)
        assertEquals("Lifts you for about an hour, with nothing left at bedtime. Coffee’s last call was 14:20: one now would leave ~45 mg at 23:30.", h.why)
        assertEquals("Nap 20 min, before 17:00", h.alt!!.title)
        assertNull(h.alt!!.cta)
        assertEquals("Lifts you for about an hour, with nothing left at bedtime. A coffee still fits until 16:00.", NowRules.hero(at(900, last = 960)).why)
    }

    @Test fun dipEndsAt990() {
        assertEquals("Walk 10 min", NowRules.hero(at(989)).title)
        val h = NowRules.hero(at(990))
        assertEquals("Tonight · in 3h 30", h.eyebrow)
        assertEquals("Table tennis at 20:00", h.title)
        assertEquals("280 pts are set aside for 45 min. Keep it in zones 2–4 and 120 stay spare.", h.why)
        assertNull(h.cta); assertEquals(NowAction.NONE, h.action)
    }

    @Test fun startsAtBandEdge1185() {
        assertEquals("Table tennis at 20:00", NowRules.hero(at(1184)).title)
        assertEquals("Starts at 20:00 · in 15 min", NowRules.hero(at(1185)).eyebrow)
    }

    @Test fun windDownEdge1365() {
        val before = NowRules.hero(at(1364, SessionPhase.DONE))
        assertEquals("Wind-down at 22:45 · in 1 min", before.eyebrow)
        assertEquals("Bed in 45 min", NowRules.hero(at(1365, SessionPhase.DONE)).eyebrow)
    }

    @Test fun noSessionToday() {
        val e = NowRules.hero(NowInput(nowMin = 1200))
        assertEquals("Wind-down at 22:45 · in 165 min", e.eyebrow)
        assertEquals("An easy evening", e.title)
        assertEquals("Lights low from 22:45 gets you to bed by 23:30.", e.why)
        assertEquals("Wind down now", NowRules.hero(NowInput(nowMin = 1400)).title)
        assertEquals("An easy evening", NowRules.hero(NowInput(nowMin = 1000)).title)
    }

    @Test fun momentTitles() {
        fun m(min: Int, phase: SessionPhase = SessionPhase.PLANNED, s: PlannedSession? = tt) = NowRules.moment(at(min, phase, s))
        assertEquals("Morning light", m(659))
        assertEquals("Midday", m(660))
        assertEquals("Midday", m(869))
        assertEquals("Afternoon dip", m(870))
        assertEquals("Afternoon dip", m(989))
        assertEquals("Late afternoon", m(990))
        assertEquals("Late afternoon", m(1184))
        assertEquals("Game time", m(1185))
        assertEquals("Game time", m(1215, SessionPhase.RUNNING))
        assertEquals("Evening", m(1270, SessionPhase.MISSED))
        assertEquals("Evening", m(1300, SessionPhase.DONE))
        assertEquals("Wind-down", m(1365, SessionPhase.DONE))
        assertEquals("Evening", m(1200, SessionPhase.NONE, null))
        assertEquals("Wind-down", m(1380, SessionPhase.NONE, null))
    }

    @Test fun noCoffeeReadingOmitsClause() {
        assertEquals("Lifts you for about an hour, with nothing left at bedtime.", NowRules.hero(at(930, mg = null)).why)
        assertEquals("The sleep-safe line is 40 mg.", NowRules.hero(at(700, mg = null)).why)
    }

    @Test fun roomForASessionHasAStartButtonAndNoSetTime() {
        val room = tt.copy(startMin = 1005, untilMin = 1290)
        for (m in listOf(1000, 1100, 1190, 1290)) {
            val h = NowRules.hero(at(m, session = room))
            assertEquals("Fits any time until 21:30", h.eyebrow)
            assertEquals("Room for table tennis", h.title)
            assertEquals("45 min uses about 280 pts and leaves 120 spare. Elio tells you when to ease off.", h.why)
            assertEquals("Start session", h.cta); assertEquals(NowAction.START_SESSION, h.action)
        }
        assertEquals("Room for a run", NowRules.hero(at(1000, session = room.copy(activity = Activity.RUN, title = "Run"))).title)
        assertEquals("An easy evening", NowRules.hero(at(1291, session = room)).title)
        // it is never "game time" or missed, only gone once it no longer fits
        assertEquals("Evening", NowRules.moment(at(1190, session = room)))
        assertEquals(SessionPhase.PLANNED, NowRules.at(at(1000, session = room), 1290).phase)
        assertEquals(SessionPhase.NONE, NowRules.at(at(1000, session = room), 1291).phase)
    }

    @Test fun aMorningWalkMovesOnToCoffee() {
        assertEquals("Walk 10 min outside", NowRules.hero(at(510)).title)
        val h = NowRules.hero(at(510).copy(walkEnds = listOf(505)))
        assertEquals("Coffee fits until 14:20", h.title)
        assertEquals("Morning walk done. A filter coffee now leaves ~52 mg at 23:30. The sleep-safe line is 40 mg.", h.why)
        assertNull(h.alt)
        // after 11:00 the morning is over, and the after-lunch walk is still worth offering until it is done
        assertEquals("Walk 15 min", NowRules.hero(at(700).copy(walkEnds = listOf(505))).alt!!.title)
        assertNull(NowRules.hero(at(800).copy(walkEnds = listOf(790))).alt)
    }

    @Test fun aWalkInTheDipMovesOn() {
        assertEquals("Walk 10 min", NowRules.hero(at(900).copy(walkEnds = listOf(800))).title)
        val done = at(900).copy(walkEnds = listOf(890))
        assertEquals("Afternoon dip", NowRules.moment(done))
        val h = NowRules.hero(done.copy(session = null, phase = SessionPhase.NONE))
        assertEquals("An easy afternoon", h.title)
        assertEquals("Walk done. Lights low from 22:45 gets you to bed by 23:30.", h.why)
        assertEquals("Room for table tennis", NowRules.hero(done.copy(session = tt.copy(untilMin = 1290))).title)
    }

    @Test fun theDipIsYourOwn() {
        val i = at(780).copy(dipStartMin = 765, dipEndMin = 855)
        assertEquals("In the dip until 14:15 · 75 min", NowRules.hero(i).eyebrow)
        assertEquals("In the dip until 14:15", NowRules.hero(i).alt!!.eyebrow)
        assertEquals("Takes the edge off the dip that starts around 12:45.", NowRules.hero(i.copy(nowMin = 700)).alt!!.why)
        assertEquals("Afternoon dip", NowRules.moment(i))
        assertEquals("Afternoon", NowRules.moment(i.copy(nowMin = 860)))
        // a late dip: coffee advice still stops at 14:30, and no nap is offered that would end after 17:00
        val late = at(1010).copy(dipStartMin = 930, dipEndMin = 1050)
        assertEquals("Walk 10 min", NowRules.hero(late).title)
        assertNull(NowRules.hero(late).alt)
        assertEquals("Afternoon", NowRules.moment(late.copy(nowMin = 900)))
    }

    @Test fun afterMidnightIsStillTheSameNight() {
        val h = NowRules.hero(at(1460, SessionPhase.NONE, null))
        assertEquals("Past your 23:30 bedtime", h.eyebrow)
        assertEquals("Lights out now", h.title)
        assertEquals("Phone down, lights low. That leaves 6h 30 before your 06:50 alarm.", h.why)
        assertEquals("Wind-down", NowRules.moment(at(1460, SessionPhase.NONE, null)))
        assertEquals("Phone down, lights low. Your alarm is at 06:50.", NowRules.hero(at(1460, SessionPhase.NONE, null), widget = true).why)
        // a 00:30 bed: at 00:10 it is still ahead
        val late = NowInput(nowMin = 1450, windDownMin = 1425, bedMin = 1470)
        assertEquals("Bed in 20 min", NowRules.hero(late).eyebrow)
        assertEquals("Lights out at 00:30 gives you 6h 20 before your 06:50 alarm.", NowRules.hero(late).why)
    }

    @Test fun theSafeLineIsTheUsersOwn() {
        assertEquals("A filter coffee now leaves ~52 mg at 23:30. The sleep-safe line is 30 mg.", NowRules.hero(at(700).copy(safeMg = 30)).why)
    }

    @Test fun aRunningSessionWithNoSetLengthNamesNoEnd() {
        val h = NowRules.hero(NowInput(nowMin = 1215, session = tt.copy(durMin = 0), phase = SessionPhase.RUNNING, runningMin = 15))
        assertEquals("Elio is reading your strap and will tell you when to ease off.", h.why)
    }

    @Test fun widgetWordsAreClockTimes() {
        fun w(i: NowInput) = NowRules.hero(i, widget = true)
        assertEquals("Starts at 20:00", w(NowInput(nowMin = 1190, session = tt, phase = SessionPhase.PLANNED)).eyebrow)
        assertEquals("Tonight at 20:00", w(at(1100)).eyebrow)
        assertEquals("Table tennis · 45 min", w(at(1100)).title)
        assertEquals("In the dip until 16:30", w(at(900)).eyebrow)
        assertEquals("Table tennis · since 20:00", w(NowInput(nowMin = 1215, session = tt, phase = SessionPhase.RUNNING, runningMin = 15)).eyebrow)
        assertEquals("Wind-down at 22:45", w(at(1300, SessionPhase.DONE)).eyebrow)
        assertEquals("Lights out at 23:30", w(at(1380, SessionPhase.DONE)).eyebrow)
        // the app keeps its countdowns
        assertEquals("Tonight · in 1h 40", NowRules.hero(at(1100)).eyebrow)
    }

    @Test fun movingOnAdvancesTheClockTheRunAndThePhase() {
        val running = NowRules.at(NowInput(nowMin = 1205, session = tt, phase = SessionPhase.RUNNING, runningMin = 5), 1224)
        assertEquals(1224, running.nowMin)
        assertEquals(24, running.runningMin)
        // a planned session not started: missed an hour after its start, and gone from 22:00
        assertEquals(SessionPhase.PLANNED, NowRules.at(at(1150), 1259).phase)
        assertEquals(SessionPhase.MISSED, NowRules.at(at(1150), 1260).phase)
        val late = NowRules.at(at(1150), 1320)
        assertEquals(SessionPhase.NONE, late.phase)
        assertNull(late.session)
        // never backwards
        assertEquals(1150, NowRules.at(at(1150), 1100).nowMin)
    }

    @Test fun nextChangeIsWhereTheWidgetsWordsChange() {
        assertEquals(660, NowRules.nextChange(at(600)))
        // last call (14:20) passes before the dip band starts at 14:30
        assertEquals(861, NowRules.nextChange(at(700)))
        assertEquals(990, NowRules.nextChange(at(900)))
        assertEquals(1185, NowRules.nextChange(at(1100)))
        assertEquals(1200, NowRules.nextChange(at(1190)))
    }
}
