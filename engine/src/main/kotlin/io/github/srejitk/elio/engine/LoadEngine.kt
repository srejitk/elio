package io.github.srejitk.elio.engine

import java.time.Instant
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.roundToInt

/** A day's budget. [easePts] is what a day over budget the day before took off it, 0 when it took nothing. */
data class DayBudget(val pts: Int, val estimated: Boolean, val easePts: Int = 0)

object LoadEngine {
    val DEFAULT_PTS_PER_MIN: Map<Activity, Double> = mapOf(
        Activity.WALK to 1.0, Activity.RUN to 6.0, Activity.TABLE_TENNIS to 7.5,
        Activity.STRENGTH to 5.0, Activity.MEDITATION to 0.0, Activity.OTHER to 4.0, Activity.BADMINTON to 8.0,
        // everyday activity always comes from HR; without samples it earns nothing
        Activity.EVERYDAY to 0.0,
    )

    private const val TT_FLOOR_X = 0.35
    private const val PTS_PER_TRIMP = 4.0
    private const val STRENGTH_MIN_PTS_PER_MIN = 5.0

    fun hrParams(nightRhr: List<Double>, observedMax: Int?, age: Int, male: Boolean): HrParams {
        val recent = nightRhr.takeLast(14).sorted()
        val rest = if (recent.isEmpty()) 60.0 else {
            val n = recent.size
            (if (n % 2 == 1) recent[n / 2] else (recent[n / 2 - 1] + recent[n / 2]) / 2) + 3.0
        }
        val prior = 208 - 0.7 * age
        val max = observedMax?.toDouble()?.coerceIn(prior - 8, prior + 10) ?: prior
        return HrParams(rest.coerceIn(30.0, max - 40.0), max, male)
    }

    private fun reserve(bpm: Double, p: HrParams): Double =
        ((bpm - p.rest) / (p.max - p.rest)).coerceIn(0.0, 1.0)

    fun zone(bpm: Int, p: HrParams): Int {
        val x = (bpm - p.rest) / (p.max - p.rest)
        return when {
            x < 0.5 -> 1
            x < 0.6 -> 2
            x < 0.7 -> 3
            x < 0.8 -> 4
            else -> 5
        }
    }

    /** Longest stretch one recorded sample stands for; a longer gap is missing data, not time in that zone. */
    private const val MAX_SAMPLE_GAP_SEC = 60L

    /**
     * Seconds in zones 1..5 (five entries) from recorded HR samples inside [start]..[end]. Each sample holds its
     * zone until the next sample (or [end]), capped at [MAX_SAMPLE_GAP_SEC], as the live session does per beat.
     */
    fun zoneSeconds(hr: List<HrSample>, p: HrParams, start: Instant, end: Instant): List<Int> {
        val out = IntArray(5)
        val inWin = hr.filter { !it.at.isBefore(start) && !it.at.isAfter(end) }.sortedBy { it.at }
        inWin.forEachIndexed { i, s ->
            val until = inWin.getOrNull(i + 1)?.at ?: end
            val sec = (until.epochSecond - s.at.epochSecond).coerceIn(0L, MAX_SAMPLE_GAP_SEC)
            out[zone(s.bpm, p) - 1] += sec.toInt()
        }
        return out.toList()
    }

    /** Load per minute at [bpm]: the same TRIMP weight [sessionPts] sums, so shares of it split a session's pts fairly. */
    fun load(bpm: Int, p: HrParams): Double = weight(reserve(bpm.toDouble(), p), p.male)

    private fun weight(x: Double, male: Boolean): Double =
        if (male) x * 0.64 * exp(1.92 * x) else x * 0.86 * exp(1.67 * x)

    fun sessionPts(hr: List<HrSample>, p: HrParams, activity: Activity, minutes: Int): Int {
        if (activity == Activity.MEDITATION) return 0
        if (hr.isEmpty()) return (minutes * (DEFAULT_PTS_PER_MIN[activity] ?: 0.0)).roundToInt()
        val perMinute = hr.groupBy { it.at.epochSecond / 60 }.values.map { g -> g.map { it.bpm }.average() }
        var trimp = perMinute.sumOf { weight(reserve(it, p), p.male) }
        if (activity == Activity.TABLE_TENNIS) {
            trimp = maxOf(trimp, minutes * weight(TT_FLOOR_X, p.male))
        }
        var pts = (trimp * PTS_PER_TRIMP).roundToInt()
        if (activity == Activity.STRENGTH) {
            pts = maxOf(pts, (minutes * STRENGTH_MIN_PTS_PER_MIN).roundToInt())
        }
        return pts
    }

    /** The budget from the usual day in [history], or from [startPts] ([Defaults.startPts]) and marked estimated under a week of days. */
    fun dailyBudget(history: List<Int>, multiplier: Double, startPts: Int): Pair<Int, Boolean> {
        if (history.size < 7) return (startPts * multiplier).roundToInt().roundTo10().coerceIn(300, 2000) to true
        var num = 0.0
        var den = 0.0
        val last = history.size - 1
        history.forEachIndexed { i, v ->
            val w = exp(-(last - i) / 28.0)
            num += w * v
            den += w
        }
        val raw = num / den * 1.15 * multiplier
        return raw.roundToInt().roundTo10().coerceIn(300, 2000) to false
    }

    /** Days the budget looks back over. */
    const val BASELINE_DAYS = 28

    /** The points of the [BASELINE_DAYS] days before [date] in [pts], oldest first, skipping days with no record. */
    fun baseline(date: LocalDate, pts: Map<LocalDate, Int>): List<Int> =
        (BASELINE_DAYS downTo 1).mapNotNull { pts[date.minusDays(it.toLong())] }

    /** The least and most the morning after a day over budget is cut by; the most equals one recovery flag. */
    private const val EASE_MIN = 0.05
    private const val EASE_MAX = 0.10

    /** Recovery flags and a hard day together never take the budget below this share of usual. */
    private const val CUT_FLOOR = 0.7

    /** Days a budget is replayed back through: whether yesterday went over depends on the budget yesterday had. */
    private const val REPLAY_DAYS = 7

    /** [budget] for the day after one that spent [spent] of [spentOf]: cut by the share it went over, 5 to 10%. */
    fun eased(budget: Int, spent: Int, spentOf: Int, multiplier: Double = 1.0): Int {
        if (spent <= spentOf || multiplier <= CUT_FLOOR) return budget
        val cut = ((spent - spentOf) / spentOf.coerceAtLeast(1).toDouble()).coerceIn(EASE_MIN, EASE_MAX)
        return (budget * maxOf(1 - cut, CUT_FLOOR / multiplier)).roundToInt().roundTo10()
    }

    /**
     * The budget for [date]: [dailyBudget] over [history], and lower when the day before went past its own budget.
     * That hard day is also left out of the average for this one morning, so it cannot raise the plan it should ease.
     * [pts] holds the points of past days (a day with no record eases nothing) and [multiplier] each day's recovery.
     */
    fun budgetOn(
        date: LocalDate, history: List<Int>, pts: Map<LocalDate, Int>, startPts: Int, multiplier: (LocalDate) -> Double,
    ): DayBudget = budgetOn(date, history, pts, startPts, multiplier, REPLAY_DAYS)

    private fun budgetOn(
        date: LocalDate, history: List<Int>, pts: Map<LocalDate, Int>, startPts: Int, multiplier: (LocalDate) -> Double, replay: Int,
    ): DayBudget {
        val mult = multiplier(date)
        val (usual, estimated) = dailyBudget(history, mult, startPts)
        val plain = DayBudget(usual, estimated)
        val yesterday = date.minusDays(1)
        val spent = pts[yesterday] ?: return plain
        if (replay == 0) return plain
        val had = budgetOn(yesterday, baseline(yesterday, pts), pts, startPts, multiplier, replay - 1).pts
        if (spent <= had) return plain
        // under a week of days the budget is a fixed estimate, which one day more or less must not switch on or off
        val without = baseline(date, pts).dropLast(1)
        val base = if (estimated || without.size < 7) usual else minOf(usual, dailyBudget(without, mult, startPts).first)
        val today = eased(base, spent, had, mult)
        return DayBudget(today, estimated, usual - today)
    }

    private fun Int.roundTo10(): Int = ((this + 5) / 10) * 10
}
