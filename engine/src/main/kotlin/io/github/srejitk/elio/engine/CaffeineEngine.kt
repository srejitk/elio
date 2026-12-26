package io.github.srejitk.elio.engine

import java.time.Duration
import java.time.Instant
import kotlin.math.exp
import kotlin.math.ln

/**
 * One-compartment Bateman caffeine model: absorption ka 4/h, elimination ln2/halfLife. [thresholdMg] is the most
 * caffeine that may still be in the body at bedtime ([THRESHOLD_CHOICES] are the settings offered, 40 the default);
 * no guideline gives this figure, so it is a per-person choice.
 */
class CaffeineEngine(halfLifeH: Double = DEFAULT_HALF_LIFE_H, thresholdMg: Double = DEFAULT_THRESHOLD_MG) {
    private val ka = 4.0
    private val ke = ln(2.0) / clampHalfLife(halfLifeH)
    private val theta = if (thresholdMg.isFinite()) thresholdMg.coerceIn(THRESHOLD_RANGE) else DEFAULT_THRESHOLD_MG

    private fun single(mg: Double, hours: Double): Double =
        if (hours <= 0.0) 0.0 else mg * ka / (ka - ke) * (exp(-ke * hours) - exp(-ka * hours))

    fun bodyMg(doses: List<CaffeineDose>, t: Instant): Double =
        doses.sumOf { single(it.mg, Duration.between(it.at, t).toMillis() / 3_600_000.0) }

    /**
     * Latest time a cup of [plannedMg] can start and leave, together with the caffeine already in [doses], at most the
     * threshold at [lightsOut]. With the threshold already used up it is 48 h before bed, that is, long past.
     */
    fun lastCall(plannedMg: Double, lightsOut: Instant, doses: List<CaffeineDose> = emptyList()): Instant {
        val room = (theta - bodyMg(doses, lightsOut)).coerceAtLeast(0.0)
        // Past the peak the curve decreases; bisect the elimination-phase delay.
        var lo = 1.0
        var hi = 48.0
        if (single(plannedMg, lo) <= room) return lightsOut.minusMillis((lo * 3_600_000).toLong())
        repeat(60) {
            val mid = (lo + hi) / 2
            if (single(plannedMg, mid) > room) lo = mid else hi = mid
        }
        return lightsOut.minusMillis((hi * 3_600_000).toLong())
    }

    /**
     * Whether [cups], one day's, broke last call for a night with lights out at [bed]: the last came after last call for a
     * [plannedMg] cup, and more than the sleep-safe amount was left at bedtime (or it came after bed). A weak tea late on is not late.
     */
    fun isLate(cups: List<CaffeineDose>, plannedMg: Double, bed: Instant): Boolean {
        val last = cups.maxOfOrNull { it.at } ?: return false
        return last.isAfter(lastCall(plannedMg, bed)) && (last.isAfter(bed) || residualAtBed(cups, bed) > theta)
    }

    fun residualAtBed(doses: List<CaffeineDose>, lightsOut: Instant): Double = bodyMg(doses, lightsOut)

    fun firstCup(wake: Instant): Pair<Instant, Instant> =
        wake.plus(Duration.ofMinutes(60)) to wake.plus(Duration.ofMinutes(90))

    companion object {
        const val DEFAULT_HALF_LIFE_H = 5.0

        /** Half-lives outside this are clamped: adults range from about 2 h to about 10 h, up to 16 h in late pregnancy. */
        val HALF_LIFE_RANGE = 2.0..12.0
        const val DEFAULT_THRESHOLD_MG = 40.0

        /** Sensitive, usual, relaxed. */
        val THRESHOLD_CHOICES = listOf(30, 40, 50)
        private val THRESHOLD_RANGE = 20.0..80.0

        fun clampHalfLife(h: Double): Double = if (h.isFinite()) h.coerceIn(HALF_LIFE_RANGE) else DEFAULT_HALF_LIFE_H
    }
}
