package io.github.srejitk.elio.engine

import java.time.Duration
import java.time.Instant
import kotlin.math.floor

/** Mean rating of the check-ins [fromH] to [fromH] + 0.5 hours after wake. */
data class FeltBucket(val fromH: Double, val mean: Double, val n: Int)

/** Where the user says they dip, in hours after wake ([feltDipH], null when unclear), from [samples] check-ins 3 to 9 h after wake. */
data class DipTuning(val feltDipH: Double?, val samples: Int, val buckets: List<FeltBucket>)

/** Learns the dip hour from past check-ins: ratings bucketed by hours since that day's wake. Pure; instants only, so DST-safe. */
object DipTuner {
    /** Check-ins this close together count as one: the latest is the answer. */
    val MERGE: Duration = Duration.ofMinutes(30)

    /** Check-ins 3 to 9 h after wake needed before the dip moves at all. */
    const val MIN_TOTAL = 12
    const val MIN_PER_BUCKET = 2

    /** Samples at which the tuning counts in full. */
    const val FULL_AT = 30
    const val MAX_SHIFT_MIN = 90L
    private val MAX_AFTER_WAKE: Duration = Duration.ofHours(18)
    private const val LO_H = 3.0
    private const val HI_H = 9.0

    /** [all] sorted, a tap within [MERGE] of the next folded into it. */
    fun distinct(all: List<EnergyCheckIn>): List<EnergyCheckIn> {
        val s = all.sortedBy { it.at }
        return s.indices.filter { i -> i == s.lastIndex || Duration.between(s[i].at, s[i + 1].at) > MERGE }.map { s[it] }
    }

    fun tune(checkIns: List<EnergyCheckIn>, days: List<SleepDay>, before: Instant): DipTuning {
        val wakes = days.mapNotNull { it.main?.end }
        val pts = distinct(checkIns).filter { it.at < before }.mapNotNull { c ->
            val wake = wakes.filter { it <= c.at }.maxOrNull() ?: return@mapNotNull null
            val d = Duration.between(wake, c.at)
            if (d >= MAX_AFTER_WAKE) null else d.seconds / 3600.0 to c.rating
        }
        val buckets = pts.groupBy { floor(it.first * 2) / 2 }.toSortedMap()
            .map { (h, v) -> FeltBucket(h, v.sumOf { it.second } / v.size.toDouble(), v.size) }
        val inRange = buckets.filter { it.fromH >= LO_H && it.fromH < HI_H }
        val samples = inRange.sumOf { it.n }
        if (samples < MIN_TOTAL) return DipTuning(null, samples, buckets)
        val mean = inRange.sumOf { it.mean * it.n } / samples
        val usable = inRange.filter { it.n >= MIN_PER_BUCKET }.associateBy { it.fromH }
        val smooth = usable.keys.map { h ->
            var sum = 0.0
            var w = 0.0
            for ((off, wt) in listOf(-0.5 to 1.0, 0.0 to 2.0, 0.5 to 1.0)) {
                val b = usable[h + off] ?: continue
                sum += b.mean * wt; w += wt
            }
            h to sum / w
        }
        val low = smooth.minByOrNull { it.second }
        val felt = if (low != null && low.second <= mean - 0.25) low.first + 0.25 else null
        return DipTuning(felt, samples, buckets)
    }
}
