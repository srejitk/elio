package io.github.srejitk.elio.engine

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class Focus { SLEEP_MORE, HIT_BEDTIME, STEADY_BEDTIME, MOVE_MORE, KEEP_GOING }

/**
 * [avgDeltaMin] is this week's average sleep minus the 7 days before (null under 3 nights in either). [bedMedianMin] and
 * [wakeMedianMin] are the typical bed and wake as minutes since midnight (median, not min..max); [wakeSdMin] the wake spread.
 */
data class WeekReview(val avgSleepMin: Int?, val needMin: Int, val bedOnTarget: Int?, val nightsCounted: Int,
    val bedSdMin: Int?, val rhrDelta: Double?, val hrvDelta: Double?, val workouts: Int, val focus: Focus,
    val avgDeltaMin: Int? = null, val bedMedianMin: Int? = null, val wakeMedianMin: Int? = null, val wakeSdMin: Int? = null)

/** A typical clock time: [medianMin] since midnight, and the night-to-night [spreadMin] (null under 3 values). */
data class ClockTypical(val medianMin: Int, val spreadMin: Int?)

object WeeklyCoach {
    private const val MIN_VALUES = 3
    private const val HIT_WINDOW_MIN = 15.0

    fun review(days: List<SleepDay>, nights: List<NightSignals>, needH: Double, idealBed: LocalTime?, workouts: Int,
        weekEnd: LocalDate, zone: ZoneId): WeekReview {
        val from = weekEnd.minusDays(6)
        val week = days.filter { it.main != null && !it.date.isBefore(from) && !it.date.isAfter(weekEnd) }
        val needMin = (needH * 60).roundToInt()
        val avg = if (week.isEmpty()) null else week.map { it.main!!.asleepMin }.average().roundToInt()
        val beds = week.map { val t = it.main!!.startIn(zone).toLocalTime(); t.hour * 60.0 + t.minute + t.second / 60.0 }
        val onTarget = idealBed?.let { ib ->
            val target = ib.hour * 60.0 + ib.minute
            beds.count { offset(it, target) <= HIT_WINDOW_MIN }
        }
        val sd = if (beds.size < MIN_VALUES) null else spread(beds)
        val wakes = week.map { val t = it.main!!.endIn(zone).toLocalTime(); t.hour * 60.0 + t.minute + t.second / 60.0 }
        val prev = days.filter { it.main != null && !it.date.isBefore(from.minusDays(7)) && it.date.isBefore(from) }
        val avgDelta = if (week.size < MIN_VALUES || prev.size < MIN_VALUES || avg == null) null
        else avg - prev.map { it.main!!.asleepMin }.average().roundToInt()
        val bedT = typical(beds)
        val wakeT = typical(wakes)
        val rhr = delta(nights, weekEnd) { it.rhrBpm }
        val hrv = delta(nights, weekEnd) { it.hrvMs }
        val focus = when {
            avg != null && avg < needMin - 30 -> Focus.SLEEP_MORE
            onTarget != null && onTarget < 4 -> Focus.HIT_BEDTIME
            sd != null && sd > 30 -> Focus.STEADY_BEDTIME
            workouts < 3 -> Focus.MOVE_MORE
            else -> Focus.KEEP_GOING
        }
        return WeekReview(avg, needMin, onTarget, week.size, sd, rhr, hrv, workouts, focus,
            avgDelta, bedT?.medianMin, wakeT?.medianMin, wakeT?.spreadMin)
    }

    /**
     * The median of clock times given as minutes since midnight, and their spread (std dev). It works around the
     * circular mean, so 23:50 and 00:10 give about 00:00 rather than noon. Null for no values.
     */
    fun typical(minutes: List<Double>): ClockTypical? {
        if (minutes.isEmpty()) return null
        val ang = minutes.map { it / 1440.0 * 2 * PI }
        val center = atan2(ang.sumOf { sin(it) }, ang.sumOf { cos(it) }) / (2 * PI) * 1440.0
        val off = minutes.map { offset(it, center) }.sorted()
        val mid = if (off.size % 2 == 1) off[off.size / 2] else (off[off.size / 2 - 1] + off[off.size / 2]) / 2.0
        val med = (((center + mid).roundToInt() % 1440) + 1440) % 1440
        return ClockTypical(med, if (minutes.size < MIN_VALUES) null else spread(minutes))
    }

    /** Signed offset of [a] from [b] on a clock, in -720..720. */
    private fun offset(a: Double, b: Double): Double {
        var d = (a - b) % 1440.0
        if (d > 720.0) d -= 1440.0
        if (d <= -720.0) d += 1440.0
        return d
    }

    private fun spread(minutes: List<Double>): Int? {
        val ang = minutes.map { it / 1440.0 * 2 * PI }
        val mean = atan2(ang.sumOf { sin(it) }, ang.sumOf { cos(it) }) / (2 * PI) * 1440.0
        val sd = sqrt(minutes.sumOf { val o = offset(it, mean); o * o } / minutes.size)
        return if (sd.isNaN()) null else sd.roundToInt()
    }

    private fun delta(nights: List<NightSignals>, weekEnd: LocalDate, pick: (NightSignals) -> Double?): Double? {
        val lastFrom = weekEnd.minusDays(6)
        val prevFrom = weekEnd.minusDays(13)
        val last = nights.filter { !it.date.isBefore(lastFrom) && !it.date.isAfter(weekEnd) }.mapNotNull(pick)
        val prev = nights.filter { !it.date.isBefore(prevFrom) && it.date.isBefore(lastFrom) }.mapNotNull(pick)
        if (last.size < MIN_VALUES || prev.size < MIN_VALUES) return null
        return last.average() - prev.average()
    }
}
