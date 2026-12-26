package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.ZoneRun
import io.github.srejitk.elio.engine.HrParams
import io.github.srejitk.elio.engine.HrSample
import io.github.srejitk.elio.engine.LoadEngine
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.roundToInt

/** One stretch of the live ribbon: [pts] of the session spent in [zone] (1..5). */
data class RibbonSlice(val zone: Int, val pts: Float)

/**
 * The live ribbon: the session's spent pts drawn as slices, each as wide as the pts it cost and shaded by its zone.
 * Pure, so it is tested without Compose.
 */
object Ribbon {
    /** A slice narrower than this share of the plan joins the one before it: a 3 s flicker into zone 3 is not a slice. */
    const val MIN_SHARE = 0.012f

    /** Seconds of recent pace the ease-off forecast reads. */
    const val PACE_WINDOW_SEC = 120.0

    /** Under this much recent data the pace is a guess, so no forecast. */
    const val MIN_PACE_SEC = 60.0

    /** Past this the forecast says nothing useful mid-session. */
    const val MAX_FORECAST_MIN = 120

    /**
     * Splits [spentPts] across [runs] by their share of the load. Slices under [MIN_SHARE] of [planPts] merge into the
     * slice before them (the first one into the next), so the ribbon reads as a few bands, not noise.
     */
    fun slices(runs: List<ZoneRun>, spentPts: Int, planPts: Int): List<RibbonSlice> {
        val total = runs.sumOf { it.load }
        if (spentPts <= 0 || total <= 0.0) return emptyList()
        val raw = runs.filter { it.load > 0.0 }.map { RibbonSlice(it.zone, (spentPts * it.load / total).toFloat()) }
        val min = MIN_SHARE * planPts.coerceAtLeast(1)
        val out = mutableListOf<RibbonSlice>()
        var carry = 0f // narrow slices at the very start wait for the first wide one
        raw.forEach { s ->
            val last = out.lastOrNull()
            when {
                s.pts >= min -> {
                    if (last != null && last.zone == s.zone) out[out.size - 1] = last.copy(pts = last.pts + s.pts + carry)
                    else out += s.copy(pts = s.pts + carry)
                    carry = 0f
                }
                last != null -> out[out.size - 1] = last.copy(pts = last.pts + s.pts)
                else -> carry += s.pts
            }
        }
        // everything was narrow: one slice in the zone that carried the most load
        if (out.isEmpty()) out += RibbonSlice(runs.maxBy { it.load }.zone, spentPts.toFloat())
        return out
    }

    /**
     * Whole minutes until [easeOffPts] at the pace of the last [PACE_WINDOW_SEC] of [runs], which end at active time
     * [nowSec]. 0 once there; null without enough recent data, at no pace, or when it is further than [MAX_FORECAST_MIN].
     */
    fun minutesToEaseOff(runs: List<ZoneRun>, spentPts: Int, easeOffPts: Int, nowSec: Double): Int? {
        if (spentPts >= easeOffPts) return 0
        val total = runs.sumOf { it.load }
        if (total <= 0.0 || spentPts <= 0) return null
        val from = nowSec - PACE_WINDOW_SEC
        var load = 0.0; var sec = 0.0
        runs.forEach { r ->
            val end = r.startSec + r.sec
            val overlap = minOf(end, nowSec) - maxOf(r.startSec, from)
            if (overlap > 0 && r.sec > 0) { load += r.load * overlap / r.sec; sec += overlap }
        }
        if (sec < MIN_PACE_SEC || load <= 0.0) return null
        val ptsPerMin = spentPts * (load / total) / (sec / 60.0)
        val min = ((easeOffPts - spentPts) / ptsPerMin).roundToInt().coerceAtLeast(1)
        return min.takeIf { it <= MAX_FORECAST_MIN }
    }

    /** LoadEngine.zone's bounds as heart rate reserve, zone 2 to zone 5. */
    private val ZONE_BOUNDS = listOf(0.5, 0.6, 0.7, 0.8)

    /** Highest bpm the zone 5 range is drawn to; the range itself is open-ended. */
    const val ZONE5_TOP = 230

    /** The user's bpm for zones 1..5, matching LoadEngine.zone exactly; null on nonsense params. */
    fun zoneRanges(p: HrParams): List<IntRange>? {
        if (p.max <= p.rest) return null
        // the lowest whole bpm in each zone: LoadEngine.zone puts reserve x < bound in the zone below
        val starts = ZONE_BOUNDS.map { b -> ceil(p.rest + b * (p.max - p.rest) - 1e-9).toInt() }
        return listOf(0 until starts[0], starts[0] until starts[1], starts[1] until starts[2], starts[2] until starts[3],
            starts[3]..ZONE5_TOP)
    }

    /** Longest stretch one recorded sample stands for, as LoadEngine.zoneSeconds counts it. */
    private const val MAX_SAMPLE_GAP_SEC = 60L

    /**
     * Recorded [hr] inside [start]..[end] as zone runs, the way the live session builds them: each sample holds its zone
     * until the next one (at most a minute), so the summary's slices match what the live dial drew.
     */
    fun runsFrom(hr: List<HrSample>, p: HrParams, start: Instant, end: Instant): List<ZoneRun> {
        val inWin = hr.filter { !it.at.isBefore(start) && !it.at.isAfter(end) }.sortedBy { it.at }
        val out = mutableListOf<ZoneRun>()
        inWin.forEachIndexed { i, h ->
            val until = inWin.getOrNull(i + 1)?.at ?: end
            val sec = (until.epochSecond - h.at.epochSecond).coerceIn(0L, MAX_SAMPLE_GAP_SEC).toDouble()
            if (sec <= 0.0) return@forEachIndexed
            val zone = LoadEngine.zone(h.bpm, p)
            val load = LoadEngine.load(h.bpm, p) * sec / 60.0
            val at = (h.at.epochSecond - start.epochSecond).toDouble()
            val last = out.lastOrNull()
            if (last != null && last.zone == zone && at - (last.startSec + last.sec) < 1.0) out[out.size - 1] = last.copy(sec = last.sec + sec, load = last.load + load)
            else out += ZoneRun(zone, at, sec, load)
        }
        return out
    }

    /** The trace never averages over less than this: beat-to-beat swings read as noise on a whole-session chart. */
    const val TRACE_MIN_WINDOW_SEC = 20

    /** At most this many points across the session, whatever its length. */
    const val TRACE_MAX_POINTS = 80

    /**
     * [hr] across [start]..[end] as at most [TRACE_MAX_POINTS] averaged points. A window with no sample, and no sample in
     * the minute before it, is a gap (null): the strap or watch was not reading, and the chart says so.
     */
    fun trace(hr: List<HrSample>, start: Instant, end: Instant): List<TracePoint> {
        val total = (end.epochSecond - start.epochSecond).toInt()
        if (total <= 0) return emptyList()
        val inWin = hr.filter { !it.at.isBefore(start) && !it.at.isAfter(end) }.sortedBy { it.at }
        if (inWin.isEmpty()) return emptyList()
        val window = maxOf(TRACE_MIN_WINDOW_SEC, ceil(total / TRACE_MAX_POINTS.toDouble()).toInt())
        val secs = inWin.map { (it.at.epochSecond - start.epochSecond).toInt() to it.bpm }
        val out = mutableListOf<TracePoint>()
        var from = 0; var i = 0
        while (from < total) {
            val to = minOf(from + window, total)
            while (i < secs.size && secs[i].first < from) i++
            var j = i; var sum = 0; var n = 0
            while (j < secs.size && secs[j].first < to) { sum += secs[j].second; n++; j++ }
            val bpm = when {
                n > 0 -> (sum.toDouble() / n).roundToInt()
                // a sparse source (a watch every minute) still counts until a minute has passed with nothing
                i > 0 && from - secs[i - 1].first <= MAX_SAMPLE_GAP_SEC -> secs[i - 1].second
                else -> null
            }
            out += TracePoint((from + to) / 2, bpm)
            from = to
        }
        return out
    }
}
