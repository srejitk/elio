package io.github.srejitk.elio.engine

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Akerstedt-style alertness curve (research 08 section 1.4, 1.6, 1.7, 2.5, 7.2, 7.3). */
object AlertnessEngine {
    private const val TAU_R = 18.2
    private const val TAU_D = 4.2
    private const val A_MAX = 14.0
    private const val SPAN = 11.6
    private const val M = 2.5
    private const val U_AMP = 1.2
    private const val W_INIT = 5.7
    private const val W_DECAY = 0.65692
    private const val WK = 0.5
    private const val GAMMA = 0.15

    /** Effect amplitude per gram of caffeine, mean-RT fit (Ramakrishnan 2016, Table 3: M0 3.59 per g; the lapse fit, 9.86, is 2-3 times the subjective literature). */
    private const val WRAIR_M0 = 3.59

    /** Decay rate of the effect for a vanishing dose, per hour (Ramakrishnan 2016, Table 3: k0 0.49 per h). */
    private const val WRAIR_K0 = 0.49

    /** How much the decay slows with dose, per gram (Ramakrishnan 2016, Table 3: z 1.63 per g): 0.42/h for 95 mg, 0.35/h for 200 mg. */
    private const val WRAIR_Z = 1.63

    /**
     * Rise rate of the effect, per hour: the capsule fit (Ramakrishnan 2016, Table 3: 2.06 per h; gum was 3.21), so the effect
     * peaks about an hour after a drink. The findings doc and its comparison script use this value; it is not Elio's 4/h
     * plasma absorption in [CaffeineEngine], which is about caffeine in the blood.
     */
    private const val WRAIR_KA = 2.06

    /** The weight M0 is read at. The fitted amplitude is `F / (Vd * C50)` and Vd grows with weight, so it scales by this over the user's weight (findings doc, "Elio comparison"). */
    private const val WRAIR_REF_KG = 75.0
    private const val MIN_WEIGHT_KG = 30.0
    private const val NAP_BUMP = 0.5
    private const val NAP_BUMP_TAU = 2.0
    private const val PHASE_OFFSET = 13.55
    private const val S_INIT = 0.5
    private const val STEP_MIN = 15
    private const val DT_H = STEP_MIN / 60.0
    private const val MIN_RUN_MIN = 45

    private fun stepAwake(s: Double, dtH: Double) = 1 - (1 - s) * exp(-dtH / TAU_R)
    private fun stepAsleep(s: Double, dtH: Double) = s * exp(-dtH / TAU_D)

    /**
     * Sleep pressure at the end of the last night: simulate up to the last 7 days, S_init 0.5. A [SleepDay.missed] night
     * counts with its [SleepDay.tstMin]: 0 is a whole day awake, so pressure stays high.
     */
    fun sAtWake(days: List<SleepDay>): Double {
        val recent = days.sortedBy { it.date }.takeLast(7)
        var s = S_INIT
        for (d in recent) {
            val sleepH = (d.tstMin / 60.0).coerceIn(0.0, 24.0)
            s = stepAwake(s, 24.0 - sleepH)
            s = stepAsleep(s, sleepH)
        }
        return s
    }

    /**
     * Caffeine acts on alertness through the US Army (WRAIR) unified model of Ramakrishnan et al. 2016, Sleep 39(10):1827
     * (doi:10.5665/sleep.6164, eq. 6a-b, Table 3), fitted to mean reaction time: caffeine multiplies the impairment that
     * sleep pressure causes by `g = 1 / (1 + E)`, so it removes a share of the impairment rather than adding a fixed bonus.
     * This is E, the sum over [doses] at [t] of `Mc * ka / (ka - kc) * (e^(-kc h) - e^(-ka h))`, `h` hours since the dose,
     * `Mc = M0 * dose` and `kc = K0 * e^(-Z * dose)`, dose in grams, scaled by 75 kg over [weightKg]. Constants:
     * [WRAIR_M0], [WRAIR_K0], [WRAIR_Z], [WRAIR_KA]. Applying them to a rested
     * daytime coffee drinker is an extrapolation: the paper fitted them to sleep-deprived adults.
     *
     * 0 with no dose taken yet, and never negative, so the lift `SPAN * s * E / (1 + E)` is never below zero: there is no
     * crash term (no controlled trial we found shows one). Doses add up as the 2013 paper does (Ramakrishnan
     * et al., J Theor Biol 319:23): each keeps its own rise and decay, with no re-basing on the caffeine already present
     * (2014, eq. 7-8, not used).
     */
    private fun caffeineEffect(doses: List<CaffeineDose>, t: Instant, weightKg: Double): Double {
        val weightScale = WRAIR_REF_KG / weightKg.coerceAtLeast(MIN_WEIGHT_KG)
        var total = 0.0
        for (d in doses) {
            val h = Duration.between(d.at, t).toMillis() / 3_600_000.0
            if (h < 0 || d.mg <= 0.0) continue
            val g = d.mg / 1000.0
            val kc = WRAIR_K0 * exp(-WRAIR_Z * g)
            total += WRAIR_M0 * g * weightScale * WRAIR_KA / (WRAIR_KA - kc) * (exp(-kc * h) - exp(-WRAIR_KA * h))
        }
        return total
    }

    /**
     * Alertness at 15-minute steps from [wake] to [lightsOut] (inclusive).
     * [zone] resolves local hour of day for the circadian terms; defaults to the system zone.
     * Caffeine ([doses]) lifts the curve by the WRAIR effect scaled by [weightKg] (see [caffeineEffect]). The user's plasma
     * half-life setting does not enter: the effect wears off about three times faster than caffeine leaves the blood
     * (kc 0.42/h against ln2/5 h = 0.14/h), so it has its own decay; half-life and last call stay in [CaffeineEngine].
     * [inertia] false drops the sleep inertia that follows waking from a night (there is none after no sleep); naps still bring theirs.
     */
    fun curve(
        wake: Instant,
        lightsOut: Instant,
        sWake: Double,
        midsleepHour: Double,
        debtH: Double,
        naps: List<SleepRecord>,
        doses: List<CaffeineDose>,
        weightKg: Double,
        zone: ZoneId = ZoneId.systemDefault(),
        inertia: Boolean = true,
    ): List<CurvePoint> {
        val totalMin = Duration.between(wake, lightsOut).toMinutes()
        if (totalMin < 0) return emptyList()
        val steps = (totalMin / STEP_MIN).toInt()
        val p = ((midsleepHour + PHASE_OFFSET) % 24 + 24) % 24
        val debtTerm = -GAMMA * min(debtH, 10.0).coerceAtLeast(0.0)
        val sortedNaps = naps.sortedBy { it.start }

        var s = sWake
        var tWake = wake
        var wScale = if (inertia) 1.0 else 0.0
        var napEnd: Instant? = null
        var napBump = 0.0
        val out = ArrayList<CurvePoint>(steps + 1)
        for (i in 0..steps) {
            val t = wake.plusSeconds(i * STEP_MIN * 60L)
            if (i > 0) {
                val prev = t.minusSeconds(STEP_MIN * 60L)
                for (nap in sortedNaps) {
                    if (nap.start > prev && nap.start <= t && nap.asleepMin > 0) {
                        s = stepAsleep(s, nap.asleepMin / 60.0)
                        tWake = nap.end
                        wScale = if (nap.asleepMin < 10) 0.0 else min(1.0, nap.asleepMin / 30.0)
                        napEnd = nap.end
                        napBump = NAP_BUMP * min(nap.asleepMin, 20) / 20.0
                    }
                }
                s = stepAwake(s, DT_H)
            }
            val th = hourOf(t, zone)
            val c = M * cos(2 * PI * (th - p) / 24)
            val u = -U_AMP * cos(2 * PI / 12 * (th - (p - 3)))
            val hSinceWake = max(0.0, Duration.between(tWake, t).toMillis() / 3_600_000.0)
            val w = W_INIT * exp(-W_DECAY * hSinceWake) * WK * wScale
            // caffeine takes the share E/(1+E) off the impairment SPAN*s: SPAN*s becomes SPAN*s*g, g = 1/(1+E)
            val effect = caffeineEffect(doses, t, weightKg)
            val k = SPAN * s * effect / (1 + effect)
            val bump = napEnd?.let { e ->
                val h = Duration.between(e, t).toMillis() / 3_600_000.0
                if (h >= 0) napBump * exp(-h / NAP_BUMP_TAU) else 0.0
            } ?: 0.0
            out += CurvePoint(t, A_MAX - SPAN * s + c + u - w + debtTerm + k + bump)
        }
        return out
    }

    private fun hourOf(t: Instant, zone: ZoneId): Double {
        val lt = t.atZone(zone).toLocalTime()
        return lt.toSecondOfDay() / 3600.0
    }

    private fun percentile(sorted: List<Double>, q: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val pos = q * (sorted.size - 1)
        val lo = floor(pos).toInt()
        val hi = min(lo + 1, sorted.size - 1)
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (pos - lo)
    }

    private data class Run(val from: Int, val to: Int) // inclusive point indices

    private fun runs(curve: List<CurvePoint>, lo: Int, hi: Int, test: (Double) -> Boolean): List<Run> {
        val res = ArrayList<Run>()
        var start = -1
        for (i in lo..hi) {
            if (test(curve[i].alertness)) {
                if (start < 0) start = i
            } else if (start >= 0) {
                res += Run(start, i - 1); start = -1
            }
        }
        if (start >= 0) res += Run(start, hi)
        return res.filter { (it.to - it.from + 1) * STEP_MIN >= MIN_RUN_MIN }
    }

    /**
     * Named windows from one day's curve (research 1.7). Empty when the curve is too short to rank. The dip moves toward
     * the hour the user [personal]ly feels it, by at most [DipTuner.MAX_SHIFT_MIN] and in proportion to the samples behind it.
     */
    fun windows(curve: List<CurvePoint>, zone: ZoneId, personal: DipTuning? = null): List<Window> {
        if (curve.size < 2) return emptyList()
        val wake = curve.first().at
        val bed = curve.last().at
        fun idxAt(t: Instant): Int {
            val m = Duration.between(wake, t).toMinutes()
            return (m / STEP_MIN).toInt().coerceIn(0, curve.size - 1)
        }
        fun idxCeil(t: Instant): Int {
            val m = Duration.between(wake, t).toMinutes()
            return ((m + STEP_MIN - 1) / STEP_MIN).toInt().coerceIn(0, curve.size - 1)
        }
        val dayLo = idxCeil(wake.plus(Duration.ofMinutes(90)))
        val dayHi = idxAt(bed.minus(Duration.ofHours(1)))
        if (dayHi < dayLo) return emptyList()
        val sorted = (dayLo..dayHi).map { curve[it].alertness }.sorted()
        val p30 = percentile(sorted, 0.30)
        val p70 = percentile(sorted, 0.70)
        val p25 = percentile(sorted, 0.25)
        val last = curve.size - 1

        fun tod(t: Instant): LocalTime = t.atZone(zone).toLocalTime()
        fun r15(t: Instant): Instant {
            val q = STEP_MIN * 60L
            return Instant.ofEpochSecond(Math.floorDiv(t.epochSecond + q / 2, q) * q)
        }
        fun win(kind: WindowKind, from: Instant, to: Instant, exact: Boolean = false) =
            if (exact) Window(kind, tod(from), tod(to)) else Window(kind, tod(r15(from)), tod(r15(to)))
        fun endOf(i: Int): Instant = curve[i].at.plusSeconds(STEP_MIN * 60L)

        val out = ArrayList<Window>()
        val warmEnd = minOf(wake.plus(Duration.ofMinutes(90)), bed)
        out += win(WindowKind.WARMING_UP, wake, warmEnd, exact = true)

        val high = runs(curve, dayLo, dayHi) { it >= p70 }
        val sharp = high.firstOrNull()
        if (sharp != null) out += win(WindowKind.SHARP, curve[sharp.from].at, endOf(sharp.to))

        val dipLoT = wake.plus(Duration.ofHours(3))
        val dipHiT = wake.plus(Duration.ofHours(9))
        val dipRun = runs(curve, dayLo, dayHi) { it <= p30 }
            .firstOrNull { !curve[it.from].at.isBefore(dipLoT) && !curve[it.from].at.isAfter(dipHiT) }
        var dipEnd: Instant? = null
        if (dipRun != null) {
            // the minimum of the run +/- 45 min (research 1.7), at least 75 min wide, nudged toward the felt dip
            val minIdx = (dipRun.from..dipRun.to).minByOrNull { curve[it].alertness }!!
            var centre = curve[minIdx].at
            val felt = personal?.feltDipH
            if (felt != null) {
                val predH = Duration.between(wake, centre).toMinutes() / 60.0
                val w = (personal.samples / DipTuner.FULL_AT.toDouble()).coerceAtMost(1.0)
                val shiftMin = ((felt - predH) * 60 * w).roundToLong().coerceIn(-DipTuner.MAX_SHIFT_MIN, DipTuner.MAX_SHIFT_MIN)
                val lo = wake.plus(Duration.ofHours(3))
                val hi = maxOf(lo, minOf(dipHiT, curve[dayHi].at))
                centre = centre.plus(Duration.ofMinutes(shiftMin)).coerceIn(lo, hi)
            }
            dipEnd = centre.plus(Duration.ofMinutes(45))
            out += win(WindowKind.DIP, centre.minus(Duration.ofMinutes(45)), dipEnd)
        }

        if (dipRun != null) {
            val limit = bed.minus(Duration.ofHours(3))
            val from = maxOf(endOf(dipRun.to), dipEnd!!)
            val second = high.firstOrNull { !curve[it.from].at.isBefore(from) && curve[it.from].at.isBefore(limit) }
            if (second != null) {
                val end = minOf(endOf(second.to), limit)
                out += win(WindowKind.SECOND_WIND, curve[second.from].at, end)
            }
        }

        val lastPeakIdx = (dayLo..dayHi).lastOrNull { curve[it].alertness >= p70 } ?: dayLo
        val firstLow = (lastPeakIdx..last).firstOrNull { curve[it].alertness <= p25 }
        val twoBefore = bed.minus(Duration.ofHours(2))
        val windStart = if (firstLow != null) minOf(twoBefore, curve[firstLow].at) else twoBefore
        val ws = if (windStart.isBefore(wake)) wake else windStart
        out += Window(WindowKind.WIND_DOWN, tod(r15(ws)), tod(bed))
        return out
    }
}
