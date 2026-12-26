package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.*

class DetailHeroTest {
    private val today = LocalDate.of(2026, 10, 21)
    private val now = Instant.parse("2026-10-21T08:00:00Z")
    private fun at(d: LocalDate, h: Int, min: Int = 0): Instant = d.atTime(h, min).toInstant(ZoneOffset.UTC)

    private fun night(date: LocalDate, asleep: Int, bedH: Int = 23, bedMin: Int = 0, wakeH: Int = 7, wakeMin: Int = 0): SleepDay {
        val rec = SleepRecord(at(date.minusDays(1), bedH, bedMin), at(date, wakeH, wakeMin), asleep, emptyList())
        return SleepDay(date, rec, emptyList(), asleep, 3.0)
    }

    private fun nights(hrv: Double? = 58.0, n: Int = 30) = (0 until n).map {
        NightSignals(today.minusDays((n - 1 - it).toLong()), hrv, 54.0, 14.5, 96.0, 440)
    }

    private fun model(
        sleepDays: List<SleepDay> = steady(),
        sigs: List<NightSignals> = nights(),
        range: ClosedFloatingPointRange<Double>? = 52.0..66.0,
        vo2: Double? = 47.0,
    ): DayModel {
        val snap = DaySnapshot(today, ZoneOffset.UTC, now, Profile(40, true, 75.0), emptyList(), sigs, emptyList(), emptyList(),
            listOf(100, 200, 300, 400, 500, 600), emptyList(), emptyList(), vo2, 7420, now)
        return DayModel(snap, sleepDays, sleepDays.lastOrNull(), 7.75, 1.083, RecoveryRead(emptySet(), Level.NORMAL, 1.0, range),
            HrParams(54.0, 180.0, true), 900, false, emptyList(), 250, at(today, 6, 50), at(today, 22, 45),
            emptyList(), emptyList(), null, 0.0, DayPlan(Directive.PUSH, 0, emptyList(), emptyList()), 30,
            wakeTarget = LocalTime.of(7, 0))
    }

    private fun steady() = (0 until 14).map { night(today.minusDays((13 - it).toLong()), 440) }

    private fun swingy(step: Int) = (0 until 14).map {
        val off = if (it % 2 == 0) 0 else step
        val d = today.minusDays((13 - it).toLong())
        val bed = at(d.minusDays(1), 22).plusSeconds(off * 60L)
        SleepDay(d, SleepRecord(bed, at(d, 7), 440, emptyList()), emptyList(), 440, 3.0)
    }

    @Test fun sleepDebtTiers() {
        fun h(min: Int) = BodyBuilder.sleep(model().copy(debtH = min / 60.0)).hero!!
        assertEquals(DetailHeroUi("Sleep debt", "7h 58", null, "Well behind on sleep.", "Bed by 22:45."), h(478))
        assertEquals("Well behind on sleep.", h(300).title1)
        assertEquals("Behind on sleep.", h(299).title1)
        assertEquals("Behind on sleep.", h(120).title1)
        assertEquals("A little behind.", h(119).title1)
        assertEquals("A little behind.", h(45).title1)
        assertEquals("Well rested.", h(44).title1)
        assertEquals("None", h(4).key)
        assertEquals("5 min", h(5).key)
        assertNull(h(478).learning)
    }

    @Test fun hrvTitles() {
        fun h(sigs: List<NightSignals>, range: ClosedFloatingPointRange<Double>? = 52.0..66.0) = BodyBuilder.hrv(model(sigs = sigs, range = range)).hero!!
        fun withTail(vararg tail: Double) = nights().let { n -> n.mapIndexed { i, x -> if (i >= n.size - tail.size) x.copy(hrvMs = tail[i - (n.size - tail.size)]) else x } }
        val early = h(nights(n = 5), null)
        assertEquals("Still learning your normal.", early.title1)
        assertEquals("Train as you feel for now.", early.title2)
        assertEquals("Below your range 2 nights running.", h(withTail(50.0, 49.0)).title1)
        assertEquals("Keep today easy, sleep early.", h(withTail(50.0, 49.0)).title2)
        assertEquals("A little below your range.", h(withTail(58.0, 50.0)).title1)
        assertEquals("Above your range.", h(withTail(58.0, 70.0)).title1)
        assertEquals("Fine to train today.", h(withTail(58.0, 70.0)).title2)
        assertEquals("In range, drifting down.", h(withTail(62.0, 62.0, 62.0, 62.0, 62.0, 62.0, 62.0, 62.0, 62.0, 62.0, 56.0, 55.0, 54.0)).title1)
        assertEquals("In range and climbing.", h(withTail(55.0, 55.0, 55.0, 55.0, 55.0, 55.0, 55.0, 55.0, 55.0, 55.0, 64.0, 64.0, 64.0)).title1)
        val steady = h(nights())
        assertEquals("Steady and in your range.", steady.title1)
        assertEquals("Fine to train hard today.", steady.title2)
        assertEquals("Last night", steady.eyebrow)
        assertEquals("58", steady.key)
        assertEquals("ms", steady.unit)
        val none = h(nights(hrv = null))
        assertEquals("HRV", none.eyebrow)
    }

    @Test fun regularityTitles() {
        val both = BodyBuilder.regularity(model()).hero!!
        assertEquals("Bed and wake are steady.", both.title1)
        assertEquals("Keep it up.", both.title2)
        assertEquals("Bedtime swing", both.eyebrow)
        val moving = BodyBuilder.regularity(model(sleepDays = swingy(120))).hero!!
        assertEquals("Wake is steady.".let { moving.title1 }, moving.title1)
        assertNotNull(moving.title2)
        assertEquals("Still learning.", BodyBuilder.regularity(model(sleepDays = emptyList())).hero!!.title1)
    }

    @Test fun swingRounding() {
        assertEquals("±5 min", BodyBuilder.swingText(2))
        assertEquals("±50 min", BodyBuilder.swingText(52))
        assertEquals("±1 h", BodyBuilder.swingText(53))
        assertEquals("±1h 15", BodyBuilder.swingText(70))
        val hero = BodyBuilder.regularity(model(sleepDays = swingy(120))).hero!!
        assertEquals(true, hero.key.startsWith("±"))
    }

    @Test fun vo2NoEstimate() {
        val none = BodyBuilder.vo2(model(vo2 = null)).hero!!
        assertEquals(DetailHeroUi("Estimate", "—", null, "No estimate yet.", "Run outdoors with the strap."), none)
        val one = BodyBuilder.vo2(model(vo2 = 47.0)).hero!!
        assertEquals(DetailHeroUi("Latest estimate", "47", "ml/kg/min", "One reading so far.", "Run outdoors to add more."), one)
    }

    @Test fun energyHero() {
        val h = TodayBuilder.energy(model()).hero!!
        assertEquals("Caffeine at bed", h.eyebrow)
        assertEquals("mg", h.unit)
        assertNotNull(h.title1)
    }

    @Test fun learningLineOnlyWhileLearning() {
        val m = model()
        assertNull(BodyBuilder.stages(m).hero!!.learning)
    }
}
