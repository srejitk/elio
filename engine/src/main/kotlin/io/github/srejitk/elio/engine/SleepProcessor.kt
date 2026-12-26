package io.github.srejitk.elio.engine

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object SleepProcessor {
    private const val MIN_ASLEEP = 10
    private const val MAIN_MIN_SPAN_MIN = 180

    /** Hours of sleep assumed before any night is known: the middle of the 7 to 9 h recommended for adults (Hirshkowitz et al. 2015). */
    const val PRIOR_NEED = 8.0
    private const val WINDOW = 14
    private const val MIN_NIGHTS = 3
    private const val MISSED_MIDSLEEP = 3.0
    private const val BIN_MIN = 15
    private const val WORN_SHARE = 0.6

    fun days(records: List<SleepRecord>, zone: ZoneId): List<SleepDay> {
        val valid = records.filter { it.asleepMin >= MIN_ASLEEP && it.end.isAfter(it.start) }
        fun endDate(r: SleepRecord) = r.endIn(zone).toLocalDate()
        return valid.groupBy(::endDate).toSortedMap().map { (date, recs) ->
            val main = recs.filter { isMainCandidate(it, it.zone ?: zone) }.maxByOrNull { it.asleepMin }
            val naps = recs.filter { it !== main }.sortedBy { it.start }
            val mid = main?.let { midsleepHour(it, it.zone ?: zone) } ?: 3.0
            SleepDay(date, main, naps, main?.asleepMin ?: 0, mid)
        }
    }

    /**
     * [days] with each night in [missed] that has no main sleep counted as [MissedNightInput.asleepMin] of sleep: that
     * date's day (or a new one) keeps its naps, has no main night, and is marked [SleepDay.missed]. A real main night
     * always wins, so a late Zepp sync replaces an override.
     */
    fun withMissed(days: List<SleepDay>, missed: List<MissedNightInput>): List<SleepDay> {
        if (missed.isEmpty()) return days
        val byDate = days.associateBy { it.date }
        val overrides = missed.filter { byDate[it.date]?.main == null }.associateBy { it.date }.map { (date, m) ->
            SleepDay(date, null, byDate[date]?.naps.orEmpty(), m.asleepMin.coerceAtLeast(0), MISSED_MIDSLEEP, missed = true)
        }
        return (days.filter { d -> overrides.none { it.date == d.date } } + overrides).sortedBy { it.date }
    }

    /**
     * True when [date] looks like a night with no sleep at all: Zepp has no main night for it, it is past [wakeTarget] on
     * [date], the watch has synced past the night ([lastHrAt] at or after that wake time; Zepp syncs sleep with HR, so
     * before that the sleep may simply not have arrived), and the watch was worn through the night (at least
     * [WORN_SHARE] of the 15-minute bins from midnight to the wake time hold an HR sample). An unworn watch is no evidence.
     */
    fun isSleepless(
        date: LocalDate, zone: ZoneId, hr: List<HrSample>, sleepDays: List<SleepDay>, wakeTarget: LocalTime,
        lastHrAt: Instant?, now: Instant,
    ): Boolean {
        if (sleepDays.any { it.date == date && it.main != null }) return false
        val wakeAt = date.atTime(wakeTarget).atZone(zone).toInstant()
        if (now.isBefore(wakeAt)) return false
        if (lastHrAt == null || lastHrAt.isBefore(wakeAt)) return false
        val midnight = date.atStartOfDay(zone).toInstant()
        val bins = (Duration.between(midnight, wakeAt).toMinutes() / BIN_MIN).toInt()
        if (bins <= 0) return false
        val worn = hr.filter { !it.at.isBefore(midnight) && it.at.isBefore(wakeAt) }
            .map { (Duration.between(midnight, it.at).toMinutes() / BIN_MIN).toInt() }.toSet().size
        return worn >= WORN_SHARE * bins
    }

    /** Long enough, and ending in the morning on the clock it was slept on ([zone] when that is not known). */
    internal fun isMainCandidate(r: SleepRecord, zone: ZoneId): Boolean {
        val span = Duration.between(r.start, r.end).toMinutes()
        if (span < MAIN_MIN_SPAN_MIN) return false
        val endMin = minuteOfDay(r.end, zone)
        return endMin >= 180.0 && endMin <= 840.0
    }

    private fun minuteOfDay(t: Instant, zone: ZoneId): Double {
        val lt = t.atZone(zone).toLocalTime()
        return lt.hour * 60.0 + lt.minute + lt.second / 60.0
    }

    /** The middle of [r] on [zone]'s clock, whatever clock it was slept on. */
    fun midsleepHour(r: SleepRecord, zone: ZoneId): Double {
        val mid = r.start.plusMillis(Duration.between(r.start, r.end).toMillis() / 2)
        return minuteOfDay(mid, zone) / 60.0
    }

    private fun recent(days: List<SleepDay>): List<SleepDay> =
        days.filter { it.main != null }.sortedByDescending { it.date }.take(WINDOW)

    private fun median(v: List<Double>): Double {
        val s = v.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }

    fun needHours(days: List<SleepDay>): Double {
        val nights = days.filter { it.main != null }.sortedByDescending { it.date }.take(28)
        if (nights.size < MIN_NIGHTS) return PRIOR_NEED
        val medianH = median(nights.map { it.tstMin / 60.0 })
        return (0.5 * PRIOR_NEED + 0.5 * medianH).coerceIn(7.0, 9.0)
    }

    /** Hours of night sleep a day's naps stand in for. */
    fun napCreditHours(d: SleepDay): Double = min(1.5, 0.75 * d.naps.sumOf { it.asleepMin } / 60.0)

    /** Debt counts a missed night as a night; need, timing and regularity do not ([recent]) learn from it. */
    fun debtHours(days: List<SleepDay>, need: Double): Double {
        val nights = days.filter { it.main != null || it.missed }.sortedByDescending { it.date }.take(WINDOW)
        if (nights.isEmpty()) return 0.0
        val latest = nights.first().date
        var sum = 0.0
        for (d in nights) {
            val k = java.time.temporal.ChronoUnit.DAYS.between(d.date, latest).toInt()
            if (k >= WINDOW) continue
            val shortfall = need - d.tstMin / 60.0 - napCreditHours(d)
            val w = 0.5.pow(k / 7.0)
            sum += w * if (shortfall > 0) shortfall else 0.5 * shortfall
        }
        return sum.coerceIn(0.0, 10.0)
    }

    /** Circular mean in minutes of day, and signed offsets (-720..720] from it. */
    private fun circular(minutes: List<Double>): Pair<Double, List<Double>> {
        val ang = minutes.map { it / 1440.0 * 2 * PI }
        val mean = atan2(ang.sumOf { sin(it) }, ang.sumOf { cos(it) })
        val meanMin = ((mean / (2 * PI) * 1440.0) % 1440.0 + 1440.0) % 1440.0
        val offs = minutes.map {
            var d = (it - meanMin) % 1440.0
            if (d > 720.0) d -= 1440.0
            if (d <= -720.0) d += 1440.0
            d
        }
        return meanMin to offs
    }

    private fun wrap(m: Double): Double = ((m % 1440.0) + 1440.0) % 1440.0

    /** Each bed on the clock it was slept on; with none known the spread is the same in any zone, so UTC will do. */
    fun bedVarianceMin(days: List<SleepDay>): Int? {
        val beds = recent(days).map { it.main!!.let { r -> minuteOfDay(r.start, r.zone ?: java.time.ZoneOffset.UTC) } }
        if (beds.size < MIN_NIGHTS) return null
        val (_, offs) = circular(beds)
        val sd = sqrt(offs.sumOf { it * it } / offs.size)
        return if (sd.isNaN()) null else sd.roundToInt()
    }

    /** Circular mean plus median of offsets: robust "median" on a clock. Null when no history. */
    private fun circularMedian(minutes: List<Double>): Double? {
        if (minutes.isEmpty()) return null
        val (mean, offs) = circular(minutes)
        return wrap(mean + median(offs))
    }

    private fun toTime(min: Double): LocalTime {
        val m = wrap(min).roundToInt() % 1440
        return LocalTime.of(m / 60, m % 60)
    }

    /** The usual wake time over the recent nights, or [unknown] ([Defaults.wake]) with none recorded. */
    fun wakeTarget(days: List<SleepDay>, zone: ZoneId, unknown: LocalTime): LocalTime {
        val m = circularMedian(recent(days).map { it.main!!.let { r -> minuteOfDay(r.end, r.zone ?: zone) } }) ?: return unknown
        return toTime(m)
    }

    fun lightsOut(days: List<SleepDay>, date: LocalDate, zone: ZoneId, need: Double, debt: Double, wakeAt: LocalTime): Instant {
        val wake = date.atTime(wakeAt).atZone(zone)
        val raw = idealLightsOut(date, zone, need, debt, wakeAt)
        val bedMin = circularMedian(recent(days).map { it.main!!.let { r -> minuteOfDay(r.start, r.zone ?: zone) } }) ?: return raw
        var bed = date.atTime(toTime(bedMin)).atZone(zone)
        if (!bed.isBefore(wake)) bed = bed.minusDays(1)
        val floor = bed.minusMinutes(45).toInstant()
        return if (raw.isBefore(floor)) floor else raw
    }

    /**
     * Lights-out with a sleep goal: the [goalBed] occurrence just before the wake at [date]'s [goalWake]. A bed at or
     * after the wake time of day is the evening before. History plays no part.
     */
    fun goalLightsOut(date: LocalDate, zone: ZoneId, goalBed: LocalTime, goalWake: LocalTime): Instant {
        val wake = date.atTime(goalWake).atZone(zone)
        var bed = date.atTime(goalBed).atZone(zone)
        if (!bed.isBefore(wake)) bed = bed.minusDays(1)
        return bed.toInstant()
    }

    fun idealLightsOut(date: LocalDate, zone: ZoneId, need: Double, debt: Double, wakeAt: LocalTime): Instant {
        val needMin = ((need + min(1.0, 0.25 * debt)) * 60.0).roundToInt()
        return date.atTime(wakeAt).atZone(zone).minusMinutes(needMin.toLong() + 15).toInstant()
    }
}
