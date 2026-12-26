package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

/** A past day's state, to the made-up Thu 10 Dec sample day. */
class PastDayBuilderTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 14)
    private val thu = LocalDate.of(2026, 12, 10)
    private val now = Instant.parse("2026-12-14T10:00:00Z")
    private val lightsOut = Instant.parse("2026-12-14T23:30:00Z")

    // need 442 min (7h 22)
    private fun model(): DayModel {
        val snap = DaySnapshot(today, zone, now, Profile(35, true, 70.0), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), null, null, null)
        return DayModel(snap, emptyList(), null, 442 / 60.0, 0.0,
            RecoveryRead(emptySet(), Level.NORMAL, 1.0, null), HrParams(60.0, 180.0, true), 900, false, emptyList(), 0,
            null, lightsOut, emptyList(), emptyList(), null, 0.0,
            DayPlan(Directive.PUSH, 292, emptyList(), emptyList()), 14)
    }

    private fun at(day: Int, h: Int, m: Int = 0) = Instant.parse("2026-12-%02dT%02d:%02d:00Z".format(day, h, m))
    private fun act(id: String, a: Activity, day: Int, h: Int, min: Int, pts: Int, m: Int = 0) =
        ActivitySession(id, a, at(day, h, m), at(day, h, m).plusSeconds(min * 60L), Source.ELIO, pts)
    private fun night(d: LocalDate, bed: Instant, wake: Instant, asleep: Int) = SleepDay(d, SleepRecord(bed, wake, asleep), emptyList(), asleep, 3.0)

    private val thuNight = night(thu, at(10, 0, 36), at(10, 4, 50), 232)
    private val thuSessions = listOf(act("w1", Activity.WALK, 10, 8, 30, 120, 45), act("w2", Activity.WALK, 10, 13, 30, 120, 15), act("b", Activity.BADMINTON, 10, 19, 60, 560))

    private fun day(date: LocalDate = thu, sleep: SleepDay? = thuNight, sessions: List<ActivitySession> = thuSessions, budget: Int? = 900,
        next: SleepDay? = night(date.plusDays(1), at(date.dayOfMonth, 23, 36), at(date.dayOfMonth + 1, 7), 400),
        stripPts: Map<LocalDate, Int> = emptyMap()) =
        WeekBuilder.day(model().copy(sleepDays = listOfNotNull(next)), date, sessions, sleep, null, budget, stripPts)

    @Test fun bigDayShortNight() {
        val d = day(sessions = thuSessions + act("e", Activity.EVERYDAY, 10, 8, 0, 110))
        assertEquals(DayTone.AMBER, d.tone)
        assertEquals("Thu 10 Dec · 910 pts · 3h 52 asleep", d.eyebrow)
        assertEquals("A big day, after a short night.", d.headline)
        assertEquals("The night before ran 3h 30 under your need.", d.sub)
        assertEquals(210, d.nightShortMin)
        assertEquals(442, d.needMin)
        assertEquals(232, d.asleepMin)
        assertEquals("10 over budget, on a short night. Elio would have said keep it easy.", d.pointsNote)
    }

    @Test fun steadyDay() {
        val d = day(sleep = night(thu, at(10, 0, 0), at(10, 7, 20), 440), sessions = listOf(act("b", Activity.BADMINTON, 10, 19, 60, 560)))
        assertEquals(DayTone.OK, d.tone)
        assertEquals("A steady day.", d.headline)
        assertEquals("After a night close to your need.", d.sub)
        assertEquals("340 left at bedtime.", d.pointsNote)
        // exactly half the budget is steady, just under is quiet
        assertEquals("A steady day.", day(sessions = listOf(act("x", Activity.RUN, 10, 9, 30, 450))).headline!!.replace(", after a short night", ""))
        assertTrue(day(sessions = listOf(act("x", Activity.RUN, 10, 9, 30, 449))).headline!!.startsWith("A quiet day"))
        // exactly the budget is a big day and amber; a short night with it stays amber
        assertEquals(DayTone.AMBER, day(sessions = listOf(act("x", Activity.RUN, 10, 9, 30, 900))).tone)
        assertTrue(day(sessions = listOf(act("x", Activity.RUN, 10, 9, 30, 899))).headline!!.startsWith("A steady day"))
        // a short night under budget is the sleep tone; 29 min short is not short
        assertEquals(DayTone.SLEEP, day().tone)
        assertEquals(DayTone.OK, day(sleep = night(thu, at(10, 0, 0), at(10, 7, 0), 413)).tone)
        assertEquals(DayTone.SLEEP, day(sleep = night(thu, at(10, 0, 0), at(10, 7, 0), 412)).tone)
    }

    @Test fun quietDayRoomToSpare() {
        val d = day(sleep = night(thu, at(10, 0, 0), at(10, 7, 20), 440), sessions = listOf(act("w", Activity.WALK, 10, 9, 30, 100)))
        assertEquals("A quiet day. Room to spare.", d.headline)
        assertEquals(DayTone.OK, d.tone)
        assertEquals("A quiet day, after a short night.", day(sessions = listOf(act("w", Activity.WALK, 10, 9, 30, 100))).headline)
    }

    @Test fun longestTagNeedsTwo() {
        val many = day()
        val tagged = many.blocks.filter { it.tag?.startsWith("Longest") == true }
        assertEquals(1, tagged.size)
        assertEquals("Longest badminton", tagged[0].tag)
        assertEquals("Longest: badminton, 1h 00 at 19:00. Taller blocks were harder going.", many.readingDefault)
        val one = day(sessions = listOf(thuSessions[2]))
        assertTrue(one.blocks.none { it.tag?.startsWith("Longest") == true })
        assertEquals("One session: badminton, 1h 00. Taller blocks were harder going.", one.readingDefault)
        assertEquals("No sessions.", day(sessions = emptyList()).readingDefault)
        val s = many.blocks.first { it.kind == DayBlockKind.SESSION && it.activity == Activity.BADMINTON }
        assertEquals("19:00 · Badminton · 1h 00 · 560 pts. Hard going for most of it.", s.reading)
        assertEquals(560f / 60f, s.ppm, 0.001f)
        assertEquals("b", s.sessionId)
        assertEquals(19f, s.startH, 0.001f)
        assertEquals(20f, s.endH, 0.001f)
    }

    @Test fun blocksSpanMidnightTo28h() {
        val b = day().blocks
        assertEquals(listOf(DayBlockKind.NIGHT, DayBlockKind.SESSION, DayBlockKind.SESSION, DayBlockKind.SESSION, DayBlockKind.BED), b.map { it.kind })
        assertEquals(0.6f, b[0].startH, 0.001f)
        assertEquals(4f + 50f / 60f, b[0].endH, 0.001f)
        assertEquals("Night into Thursday · in bed 00:36, up 04:50 · 3h 52 asleep, 3h 30 short.", b[0].reading)
        val bed = b.last()
        assertEquals(23.6f, bed.startH, 0.001f)
        assertEquals(28f, bed.endH, 0.001f)
        assertEquals("Bed 23:36", bed.tag)
        // a bed after midnight sits past 24, and a night begun the evening before starts at 0
        val late = day(next = night(thu.plusDays(1), at(11, 0, 54), at(11, 7, 0), 400)).blocks.last()
        assertEquals(24.9f, late.startH, 0.001f)
        assertEquals(0f, day(sleep = night(thu, at(9, 23, 0), at(10, 6, 0), 400)).blocks.first().startH, 0.001f)
    }

    @Test fun bedReadingLate() {
        fun reading(h: Int, m: Int, dayOff: Int = 0) = day(next = night(thu.plusDays(1), at(10 + dayOff, h, m), at(11 + dayOff, 7), 400)).blocks.last().reading
        assertEquals("Bed 23:30, on time.", reading(23, 30))
        assertEquals("Bed 23:45, on time.", reading(23, 45))
        assertEquals("Bed 23:50, a little late.", reading(23, 50))
        assertEquals("Bed 00:15, a little late.", reading(0, 15, 1))
        assertEquals("Bed 00:20, well after your 23:30 bedtime.", reading(0, 20, 1))
    }

    @Test fun stripFill() {
        val d = day(stripPts = mapOf(LocalDate.of(2026, 12, 8) to 820, LocalDate.of(2026, 12, 9) to 640, LocalDate.of(2026, 12, 11) to 1020))
        assertEquals((8..13).map { LocalDate.of(2026, 12, it) } + today, d.strip.map { it.date })
        assertEquals(listOf("Tue", "Wed", "Thu", "Fri", "Sat", "Sun", "Mon"), d.strip.map { it.dow })
        assertEquals("8", d.strip[0].day)
        assertEquals(820f / 900f, d.strip[0].fill, 0.001f)
        assertFalse(d.strip[0].over)
        assertEquals(1f, d.strip[3].fill, 0.001f)
        assertTrue(d.strip[3].over)
        assertEquals(0f, d.strip[4].fill, 0.001f)
        assertEquals(800f / 900f, d.strip[2].fill, 0.001f) // the open day uses its own spend
        assertEquals(listOf(false, false, false, false, false, false, true), d.strip.map { it.today })
    }

    @Test fun metricsFollowTheBoard() {
        val d = day()
        assertTrue(d.metrics.all { it.first in listOf("Steps", "HRV", "Resting heart") })
    }
}
