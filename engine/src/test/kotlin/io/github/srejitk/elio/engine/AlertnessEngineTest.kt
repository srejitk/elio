package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class AlertnessEngineTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val date: LocalDate = LocalDate.of(2026, 10, 22)

    private fun at(h: Int, m: Int = 0): Instant = date.atTime(h, m).atZone(zone).toInstant()
    private fun night(d: Int, hours: Double) =
        SleepDay(date.minusDays(d.toLong()), null, emptyList(), (hours * 60).toInt(), 3.0)

    private val wake = at(6, 40)
    private val bed = at(22, 45)

    private fun curve(
        debtH: Double = 0.0,
        naps: List<SleepRecord> = emptyList(),
        doses: List<CaffeineDose> = emptyList(),
    ) = AlertnessEngine.curve(wake, bed, 0.107, 3.0, debtH, naps, doses, 70.0, zone)

    private fun valueAt(c: List<CurvePoint>, t: Instant) = c.minByOrNull { Math.abs(Duration.between(it.at, t).toMinutes()) }!!.alertness

    @Test fun sAtWakeSevenNights() {
        val s = AlertnessEngine.sAtWake((1..7).map { night(it, 7.5) })
        assertEquals(0.107, s, 0.02)
    }

    @Test fun sAtWakeShortSleepHigher() {
        val s6 = AlertnessEngine.sAtWake((1..7).map { night(it, 6.0) })
        assertEquals(0.165, s6, 0.02)
    }

    @Test fun curveStep15() {
        val c = curve()
        val minutes = Duration.between(wake, bed).toMinutes().toInt()
        assertEquals(minutes / 15 + 1, c.size)
        assertEquals(wake, c.first().at)
        assertEquals(Duration.ofMinutes(15), Duration.between(c[0].at, c[1].at))
    }

    @Test fun caffeineLifts() {
        val base = curve()
        val with = curve(doses = listOf(CaffeineDose(at(13), 95.0)))
        assertTrue(valueAt(with, at(14)) > valueAt(base, at(14)))
        assertEquals(valueAt(base, at(12)), valueAt(with, at(12)), 1e-9)
    }

    @Test fun napLifts() {
        val nap = SleepRecord(at(13), at(14, 30), 90)
        val base = curve()
        val with = curve(naps = listOf(nap))
        assertTrue(valueAt(with, at(16)) > valueAt(base, at(16)))
    }

    @Test fun debtLowers() {
        val base = curve()
        val debt = curve(debtH = 4.0)
        assertEquals(valueAt(base, at(10)) - 0.6, valueAt(debt, at(10)), 1e-9)
    }

    @Test fun emptyCurveNoWindows() {
        assertTrue(AlertnessEngine.windows(emptyList(), zone).isEmpty())
    }

    @Test fun defaultDayWindows() {
        val w = AlertnessEngine.windows(curve(), zone)
        assertEquals(
            listOf(WindowKind.WARMING_UP, WindowKind.SHARP, WindowKind.DIP, WindowKind.SECOND_WIND, WindowKind.WIND_DOWN),
            w.map { it.kind },
        )
        val sharp = w[1].start
        assertTrue("sharp $sharp", sharp >= LocalTime.of(8, 30) && sharp <= LocalTime.of(10, 30))
        val dip = w[2].start
        assertTrue("dip $dip", dip >= LocalTime.of(12, 30) && dip <= LocalTime.of(15, 30))
        assertEquals(LocalTime.of(6, 40), w[0].start)
        assertEquals(LocalTime.of(22, 40), w[4].end) // last curve point
    }

    @Test fun curveStaysFiniteWithZeroWeight() {
        val doses = listOf(CaffeineDose(at(8), 200.0))
        val zero = AlertnessEngine.curve(at(6, 40), at(22, 40), 0.107, 3.0, 0.0, emptyList(), doses, 0.0, zone)
        assertTrue(zero.all { it.alertness.isFinite() })
        // a weight under 30 kg reads as 30 kg, so it can not blow the effect up
        val thirty = AlertnessEngine.curve(at(6, 40), at(22, 40), 0.107, 3.0, 0.0, emptyList(), doses, 30.0, zone)
        assertEquals(thirty, zero)
    }

    // ---- caffeine: WRAIR model (Ramakrishnan 2016, mean-RT fit) ----

    private val doseAt = at(13, 10) // 6.5 h after wake, so a 15-minute step falls on the dose and on its peak an hour later
    private val peakAt = at(14, 10)
    private val spanOfImpairment = 11.6

    /** Sleep pressure at [t] on a curve that wakes at [wake] with [sWake]: the awake recursion, no naps. */
    private fun sAt(sWake: Double, t: Instant) =
        1 - (1 - sWake) * Math.exp(-(Duration.between(wake, t).toMillis() / 3_600_000.0) / 18.2)

    /** The [sWake] that leaves sleep pressure at [s] at [peakAt], the hour the lift peaks. */
    private fun sWakeFor(s: Double) = 1 - (1 - s) * Math.exp((Duration.between(wake, peakAt).toMillis() / 3_600_000.0) / 18.2)

    private fun run(sWake: Double, doses: List<CaffeineDose>, kg: Double = 75.0, naps: List<SleepRecord> = emptyList()) =
        AlertnessEngine.curve(wake, bed, sWake, 3.0, 0.0, naps, doses, kg, zone)

    /** Lift from caffeine at each step: the curve with [doses] minus the same curve with none. */
    private fun lift(sWake: Double, doses: List<CaffeineDose>, kg: Double = 75.0): List<Pair<Instant, Double>> {
        val with = run(sWake, doses, kg)
        val without = run(sWake, emptyList(), kg)
        return with.zip(without).map { (a, b) -> a.at to a.alertness - b.alertness }
    }

    /**
     * The lift the findings doc and its script tabulate: sleep pressure held at [s] while the dose acts. The curve's own s
     * creeps up through the day, so divide it out: lift = SPAN * s(t) * E/(1+E), and E/(1+E) is what the model sets.
     */
    private fun liftAtFixedS(s: Double, doses: List<CaffeineDose>, kg: Double = 75.0): List<Pair<Instant, Double>> {
        val sWake = sWakeFor(s)
        return lift(sWake, doses, kg).map { (t, l) -> t to l / (spanOfImpairment * sAt(sWake, t)) * spanOfImpairment * s }
    }

    private fun peak(l: List<Pair<Instant, Double>>) = l.maxByOrNull { it.second }!!

    private fun cup(mg: Double = 95.0) = listOf(CaffeineDose(doseAt, mg))

    @Test fun cupOf95mgLiftsByTheFindingsDocNumbersAtThreeSleepPressures() {
        // peak lift, 95 mg at 75 kg, with sleep pressure s held at the peak: 0.54 rested, 0.82 early afternoon, 1.72 after no sleep
        for ((s, expected) in listOf(0.25 to 0.54, 0.38 to 0.82, 0.8 to 1.72)) {
            val (at, v) = peak(liftAtFixedS(s, cup()))
            assertEquals("s=$s", expected, v, 0.01)
            assertEquals("peak about an hour after the dose", peakAt, at)
        }
    }

    @Test fun cupOf200mgLiftsByTheFindingsDocNumbers() {
        assertEquals(1.47, peak(liftAtFixedS(0.38, cup(200.0))).second, 0.01)
        assertEquals(3.09, peak(liftAtFixedS(0.8, cup(200.0))).second, 0.01)
        assertEquals(0.96, peak(liftAtFixedS(0.25, cup(200.0))).second, 0.01)
    }

    @Test fun liftIsBiggerAtHighSleepPressureThanLow() {
        // on the real curve, where s also creeps up through the day
        val low = peak(lift(sWakeFor(0.25), cup())).second
        val mid = peak(lift(sWakeFor(0.38), cup())).second
        val high = peak(lift(sWakeFor(0.8), cup())).second
        assertTrue("$low < $mid < $high", low < mid && mid < high)
        // and with s held fixed the lift is proportional to it
        assertEquals(0.8 / 0.25, peak(liftAtFixedS(0.8, cup())).second / peak(liftAtFixedS(0.25, cup())).second, 1e-6)
    }

    @Test fun liftStaysAboveHalfItsPeakForAboutThreeHours() {
        val l = liftAtFixedS(0.38, cup())
        val half = peak(l).second / 2
        val hours = l.count { it.second >= half } * 0.25
        assertEquals(3.1, hours, 0.3) // the script: 0.2 to 3.3 h after the dose
        // and, unlike the old model (8 h), it is gone by the evening
        val raw = lift(sWakeFor(0.38), cup())
        val eve = raw.first { it.first == at(20, 10) }.second
        assertTrue("evening $eve of peak ${peak(raw).second}", eve < 0.25 * peak(raw).second)
    }

    @Test fun heavierPeopleFeelLessFromTheSameMilligrams() {
        val light = peak(lift(sWakeFor(0.38), cup(), kg = 55.0)).second
        val ref = peak(lift(sWakeFor(0.38), cup(), kg = 75.0)).second
        val heavy = peak(lift(sWakeFor(0.38), cup(), kg = 100.0)).second
        assertTrue("$light > $ref > $heavy", light > ref && ref > heavy)
    }

    @Test fun caffeineNeverLowersTheCurveAnywhereOnTheDay() {
        val doseSets = listOf(
            cup(), cup(200.0), cup(400.0), listOf(CaffeineDose(at(7), 95.0), CaffeineDose(at(10), 95.0), CaffeineDose(at(15), 200.0)),
            listOf(CaffeineDose(at(22), 95.0)), listOf(CaffeineDose(wake.minus(Duration.ofHours(8)), 300.0)),
        )
        for (doses in doseSets) {
            for (s in listOf(0.05, 0.25, 0.8)) {
                for (kg in listOf(30.0, 75.0, 140.0)) {
                    val with = run(s, doses, kg)
                    val without = run(s, emptyList(), kg)
                    with.zip(without).forEach { (a, b) -> assertTrue("$doses s=$s ${a.at}", a.alertness >= b.alertness) }
                }
            }
        }
        // no dip below the no-caffeine line after the effect fades either: it just returns to it
        val l = lift(sWakeFor(0.38), cup())
        assertTrue(l.last().second < 0.1 * peak(l).second)
        assertTrue(l.all { it.second >= 0.0 })
    }

    @Test fun noDosesOrNoDoseInTheDayGivesTheNoCaffeineCurve() {
        val none = run(0.3, emptyList())
        assertEquals(none, run(0.3, listOf(CaffeineDose(doseAt, 0.0))))
        assertEquals("a dose after the curve has ended", none, run(0.3, listOf(CaffeineDose(bed.plusSeconds(60), 200.0))))
        // before the dose the two curves are the same point for point
        val with = run(0.3, cup())
        with.zip(none).filter { it.first.at < doseAt }.forEach { (a, b) -> assertEquals(b.alertness, a.alertness, 1e-12) }
    }

    @Test fun severalDosesAddTheirEffectsBeforeTheMultiplier() {
        val sWake = sWakeFor(0.5)
        val doses = listOf(CaffeineDose(at(8, 10), 95.0), CaffeineDose(at(12, 10), 200.0), CaffeineDose(at(13, 10), 95.0))

        // the per-dose effect e from each lift L = SPAN*s*e/(1+e), so e = L / (SPAN*s - L)
        fun effects(d: List<CaffeineDose>) = lift(sWake, d).map { (t, l) -> val span = spanOfImpairment * sAt(sWake, t); l / (span - l) }
        val each = doses.map { effects(listOf(it)) }
        val sum = each.first().indices.map { i -> each.sumOf { it[i] } }
        val together = effects(doses)
        sum.indices.forEach { i -> assertEquals("step $i", sum[i], together[i], 1e-9) }
        // so two cups lift less than twice one cup, and more than one
        val two = peak(lift(sWake, listOf(CaffeineDose(doseAt, 95.0), CaffeineDose(doseAt, 95.0)))).second
        val one = peak(lift(sWake, cup())).second
        assertTrue("one $one, two $two", two > one && two < 2 * one)
    }

    @Test fun biggerDoseLiftsMoreAndLastsLonger() {
        val small = lift(sWakeFor(0.38), cup(95.0))
        val big = lift(sWakeFor(0.38), cup(200.0))
        assertTrue(peak(big).second > peak(small).second)
        fun halfHours(l: List<Pair<Instant, Double>>) = l.count { it.second >= peak(l).second / 2 } * 0.25
        assertTrue(halfHours(big) > halfHours(small))
    }

    @Test fun aMorningCupIsGoneByEveningUnlikeCaffeineInTheBlood() {
        // the effect decays at about 0.42/h, three times faster than the 5 h plasma half-life that CaffeineEngine tracks
        val l = lift(sWakeFor(0.38), listOf(CaffeineDose(at(8, 10), 95.0)))
        assertTrue(l.first { it.first == at(20, 10) }.second < 0.02)
    }

    // ---- personal dip ----

    private fun minOfDay(t: LocalTime) = t.hour * 60 + t.minute
    private fun dip(w: List<Window>) = w.first { it.kind == WindowKind.DIP }
    private fun r15(t: Instant): LocalTime {
        val q = 900L
        return Instant.ofEpochSecond(Math.floorDiv(t.epochSecond + q / 2, q) * q).atZone(zone).toLocalTime()
    }
    private fun tuning(feltH: Double?, samples: Int) = DipTuning(feltH, samples, emptyList())

    /** A 16 h day with one clean valley [valleyH] after wake, high everywhere else. */
    private fun valley(valleyH: Double) = (0..64).map { i ->
        val h = i / 4.0
        CurvePoint(wake.plusSeconds(i * 900L), if (h < 3) 90.0 else 20.0 + 8 * Math.abs(h - valleyH))
    }

    @Test fun nullTuningIsTheSameAsNone() {
        val c = curve()
        assertEquals(AlertnessEngine.windows(c, zone), AlertnessEngine.windows(c, zone, null))
        assertEquals(AlertnessEngine.windows(c, zone), AlertnessEngine.windows(c, zone, tuning(null, 40)))
    }

    @Test fun fullTuningMovesTheDipNoMoreThan90MinEarlier() {
        val c = curve()
        val base = dip(AlertnessEngine.windows(c, zone))
        val moved = dip(AlertnessEngine.windows(c, zone, tuning(3.5, 30)))
        assertEquals(minOfDay(base.start) - 90, minOfDay(moved.start))
        assertEquals(minOfDay(base.end) - 90, minOfDay(moved.end))
    }

    @Test fun partialTuningIsFadedIn() {
        val c = curve()
        val base = dip(AlertnessEngine.windows(c, zone))
        // the dip centre is the lowest point from 3 h to 9 h after wake
        val centre = c.filter { it.at >= wake.plus(Duration.ofHours(3)) && it.at <= wake.plus(Duration.ofHours(9)) }.minByOrNull { it.alertness }!!.at
        assertEquals(r15(centre.minusSeconds(45 * 60)), base.start)
        val predH = Duration.between(wake, centre).toMinutes() / 60.0
        val moved = dip(AlertnessEngine.windows(c, zone, tuning(predH - 1.0, 12)))
        assertEquals(r15(centre.minusSeconds(45 * 60 + 24 * 60)), moved.start)
        assertEquals(r15(centre.plusSeconds(45 * 60 - 24 * 60)), moved.end)
    }

    @Test fun dipNeverMovesBeforeThreeHoursAfterWake() {
        val c = valley(3.5)
        val moved = dip(AlertnessEngine.windows(c, zone, tuning(0.0, 30)))
        assertEquals(r15(wake.plusSeconds(3 * 3600 - 45 * 60)), moved.start)
        assertEquals(r15(wake.plusSeconds(3 * 3600 + 45 * 60)), moved.end)
    }

    @Test fun noDipRunStaysWithoutADipEvenWhenTuned() {
        val flat = (0..64).map { CurvePoint(wake.plusSeconds(it * 900L), 50.0) }
        assertTrue(AlertnessEngine.windows(flat, zone, tuning(6.0, 30)).none { it.kind == WindowKind.DIP })
    }

    @Test fun secondWindStartsAfterAShiftedDip() {
        val c = curve()
        val base = AlertnessEngine.windows(c, zone)
        val moved = AlertnessEngine.windows(c, zone, tuning(12.0, 30))
        val d = dip(moved)
        val sw = moved.firstOrNull { it.kind == WindowKind.SECOND_WIND }
        assertTrue("$base -> $moved", sw == null || minOfDay(sw.start) >= minOfDay(d.end))
        assertTrue(minOfDay(d.start) > minOfDay(dip(base).start))
    }

    @Test fun sAtWakeAfterAMissedNightIsClearlyHigher() {
        val normal = (1..7).map { night(it, 7.5) }
        val missed = (2..7).map { night(it, 7.5) } + SleepDay(date.minusDays(1), null, emptyList(), 0, 3.0, missed = true)
        val after = AlertnessEngine.sAtWake(missed)
        val before = AlertnessEngine.sAtWake(normal)
        assertTrue("$before vs $after", after > before + 0.5)
        // 3 hours of entered sleep is in between
        val three = (2..7).map { night(it, 7.5) } + SleepDay(date.minusDays(1), null, emptyList(), 180, 3.0, missed = true)
        assertTrue(AlertnessEngine.sAtWake(three) in before..after)
    }

    @Test fun noInertiaLiftsTheMorningOnly() {
        val with = AlertnessEngine.curve(wake, bed, 0.5, 3.0, 0.0, emptyList(), emptyList(), 70.0, zone)
        val without = AlertnessEngine.curve(wake, bed, 0.5, 3.0, 0.0, emptyList(), emptyList(), 70.0, zone, inertia = false)
        assertEquals(with.size, without.size)
        // the inertia term is 5.7 * 0.5 at wake and fades within a few hours
        assertEquals(5.7 * 0.5, without.first().alertness - with.first().alertness, 1e-9)
        assertEquals(with.last().alertness, without.last().alertness, 0.05)
        assertTrue(without.zip(with).all { (a, b) -> a.alertness >= b.alertness - 1e-9 })
    }

    @Test fun noInertiaStillHasInertiaAfterANap() {
        val nap = SleepRecord(at(13, 0), at(13, 20), 20)
        val with = AlertnessEngine.curve(wake, bed, 0.5, 3.0, 0.0, listOf(nap), emptyList(), 70.0, zone)
        val without = AlertnessEngine.curve(wake, bed, 0.5, 3.0, 0.0, listOf(nap), emptyList(), 70.0, zone, inertia = false)
        // identical once the nap has set the wake time
        assertEquals(valueAt(with, at(13, 30)), valueAt(without, at(13, 30)), 1e-9)
        assertTrue(valueAt(without, at(7, 0)) > valueAt(with, at(7, 0)))
    }

    @Test fun curveRunsPastBedtimeWhenAsked() {
        val c = AlertnessEngine.curve(wake, at(23, 0).plusSeconds(3 * 3600), 0.5, 3.0, 0.0, emptyList(), emptyList(), 70.0, zone)
        val cut = c.filter { !it.at.isAfter(bed) }
        assertEquals(curve().map { it.at }, cut.map { it.at })
        // the day up to bed is the same curve
        assertEquals(AlertnessEngine.curve(wake, bed, 0.5, 3.0, 0.0, emptyList(), emptyList(), 70.0, zone), cut)
    }
}
