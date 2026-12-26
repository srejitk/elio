package io.github.srejitk.elio.engine

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.sqrt

/** Morning recovery read: flags from nightly signals, no score. Research 08 section 4. */
object RecoveryEngine {
    private const val LEARNING_NIGHTS = 14
    private const val FULL_NIGHTS = 28

    /** A night this far under need is short. */
    private const val SHORT_BY_MIN = 60

    /** Several short nights: at least [RUN_SHORT] of the last [RUN_NIGHTS]. One good night after three is not enough, two are. */
    const val RUN_NIGHTS = 4
    private const val RUN_SHORT = 3

    /** The read for the morning of [date], from the body signals of [nights] up to it and the [sleep] of each day. */
    fun read(nights: List<NightSignals>, needMin: Int, sleep: List<SleepDay>, date: LocalDate): RecoveryRead {
        val n = nights.size
        val hrvNights = nights.mapNotNull { it.hrvMs }
        val baseline = nights.dropLast(7).mapNotNull { it.hrvMs }.ifEmpty { hrvNights }
        val range = if (hrvNights.size >= LEARNING_NIGHTS && baseline.size >= 2) {
            val m = mean(baseline)
            val sd = sd(baseline, m)
            (m - 0.75 * sd)..(m + 0.75 * sd)
        } else null

        if (n < LEARNING_NIGHTS) {
            return RecoveryRead(emptySet(), Level.NORMAL, 1.0, range)
        }
        val full = n >= FULL_NIGHTS
        val flags = linkedSetOf<Flag>()

        if (hrvLow(nights, baseline, range)) flags += Flag.HRV_LOW
        if (rhrHigh(nights)) flags += Flag.RHR_HIGH
        if (full && rrHigh(nights)) flags += Flag.RR_HIGH
        // sleep is measured against need, not a learned range, so it does not wait for the full baseline
        if (shortSleep(sleep, needMin, date)) flags += Flag.SHORT_SLEEP
        val run = shortNights(sleep, needMin, date)
        if (run >= RUN_SHORT) flags += Flag.SHORT_NIGHTS

        val k = flags.size
        val level = when { k >= 2 -> Level.LIGHTER_PLUS; k == 1 -> Level.LIGHTER; else -> Level.NORMAL }
        val floor = if (full) 0.7 else 0.9
        val mult = (1.0 - 0.1 * k).coerceIn(floor, 1.0)
        return RecoveryRead(flags, level, Math.round(mult * 100) / 100.0, range, if (run >= RUN_SHORT) run else 0)
    }

    private fun hrvLow(nights: List<NightSignals>, baseline: List<Double>, range: ClosedFloatingPointRange<Double>?): Boolean {
        if (range == null) return false
        val m = mean(baseline)
        val sd = sd(baseline, m)
        val lastWeek = nights.takeLast(7).mapNotNull { it.hrvMs }
        val weekLow = lastWeek.size >= 4 && mean(lastWeek) < m - 0.75 * sd
        val lastTwo = nights.takeLast(2).map { it.hrvMs }
        val twoLow = lastTwo.all { it != null && it < m - 1.5 * sd }
        return weekLow || twoLow
    }

    private fun rhrHigh(nights: List<NightSignals>): Boolean {
        val base = nights.dropLast(3).takeLast(28).mapNotNull { it.rhrBpm }
        if (base.size < 7) return false
        val b = median(base)
        val d = nights.takeLast(3).map { n -> n.rhrBpm?.let { it - b } }
        val two = d.takeLast(2).all { it != null && it >= 5.0 }
        val three = d.all { it != null && it >= 3.0 }
        return two || three
    }

    private fun rrHigh(nights: List<NightSignals>): Boolean {
        val base = nights.dropLast(2).takeLast(28).mapNotNull { it.respRate }
        if (base.size < 7) return false
        val b = median(base)
        val d = nights.takeLast(2).map { n -> n.respRate?.let { it - b } }
        return d.all { it != null && it >= 1.0 }
    }

    /** A night Elio knows about: recorded, or counted anyway because the user was awake. A day with only naps is a gap. */
    private fun known(d: SleepDay) = d.main != null || d.missed

    private fun shortSleep(sleep: List<SleepDay>, needMin: Int, date: LocalDate): Boolean {
        val a = sleep.firstOrNull { it.date == date && known(it) }?.tstMin ?: return false
        return a < needMin - SHORT_BY_MIN
    }

    /** Short nights among the [RUN_NIGHTS] ending on [date], with naps paying part of a night back as they do in the sleep debt. */
    private fun shortNights(sleep: List<SleepDay>, needMin: Int, date: LocalDate): Int {
        val from = date.minusDays(RUN_NIGHTS - 1L)
        return sleep.count { d ->
            known(d) && !d.date.isBefore(from) && !d.date.isAfter(date) &&
                d.tstMin + SleepProcessor.napCreditHours(d) * 60 < needMin - SHORT_BY_MIN
        }
    }

    private fun mean(v: List<Double>) = v.sum() / v.size
    private fun sd(v: List<Double>, m: Double) = sqrt(v.sumOf { (it - m) * (it - m) } / max(1, v.size - 1))
    private fun median(v: List<Double>): Double {
        val s = v.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}
