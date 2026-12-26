package io.github.srejitk.elio.engine

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** One sustained stretch of zone 2+ heart rate outside any session. [zoneSeconds] has five entries (zones 1..5). */
data class EverydayBout(val start: Instant, val end: Instant, val zoneSeconds: List<Int>, val pts: Int) {
    /** Seconds in zone 2 or above (dips below zone 2 inside the bout are left out). */
    val activeSec: Int get() = zoneSeconds.drop(1).sum()
}

/**
 * Everyday activity: movement nobody recorded as a workout (an unplanned walk, a cycle to the shops), found in the
 * day's all-day heart rate. Only time outside every session counts, only in zone 2 or above ([LoadEngine.zone]), and
 * only in sustained bouts of at least [MIN_BOUT_SEC], so a flight of stairs or a brief spike adds nothing. A bout
 * tolerates short dips or missing samples: two zone 2+ samples up to [MAX_GAP_SEC] apart stay in one bout.
 * Each bout is scored like a session ([LoadEngine.sessionPts], the same per-minute zone weighting).
 *
 * Heart rate only, on purpose: a day with steps but no heart rate earns no everyday points. Steps cannot tell a
 * stroll from a brisk climb, and turning them into points would double count the walks a later HR sync scores.
 */
object EverydayEngine {
    const val MIN_BOUT_SEC = 180L
    const val MAX_GAP_SEC = 120L

    /**
     * Longest a bout's last sample holds its zone, as in [LoadEngine.zoneSeconds]; it holds no longer than the
     * interval before it, so dense samples do not add a whole minute at the end.
     */
    private const val MAX_HOLD_SEC = 60L
    const val ID_PREFIX = "everyday-"

    /**
     * Bouts in [hr] outside [busy] (session windows, start to end). A bout never spans a session: samples on either
     * side of one belong to separate bouts.
     */
    fun bouts(hr: List<HrSample>, p: HrParams, busy: List<Pair<Instant, Instant>>): List<EverydayBout> {
        fun inBusy(t: Instant) = busy.any { !t.isBefore(it.first) && !t.isAfter(it.second) }
        fun busyBetween(a: Instant, b: Instant) = busy.any { it.first < b && it.second > a }
        val free = hr.filter { !inBusy(it.at) }.sortedBy { it.at }
        val out = mutableListOf<EverydayBout>()
        var i = 0
        while (i < free.size) {
            if (LoadEngine.zone(free[i].bpm, p) < 2) { i++; continue }
            // grow a bout from free[i]: the last active index reachable within MAX_GAP_SEC of the previous active one
            val first = i
            var lastActive = i
            var j = i + 1
            while (j < free.size) {
                val gap = free[j].at.epochSecond - free[lastActive].at.epochSecond
                if (gap > MAX_GAP_SEC || busyBetween(free[j - 1].at, free[j].at)) break
                if (LoadEngine.zone(free[j].bpm, p) >= 2) lastActive = j
                j++
            }
            val samples = free.subList(first, lastActive + 1)
            val start = samples.first().at
            val last = samples.last().at
            val prevGap = samples.getOrNull(samples.size - 2)?.let { last.epochSecond - it.at.epochSecond } ?: MAX_HOLD_SEC
            var end = last.plusSeconds(minOf(MAX_HOLD_SEC, prevGap))
            free.getOrNull(lastActive + 1)?.let { if (it.at < end) end = it.at }
            busy.filter { it.first > last }.minOfOrNull { it.first }?.let { if (it < end) end = it }
            if (Duration.between(start, end).seconds >= MIN_BOUT_SEC) {
                val zs = LoadEngine.zoneSeconds(samples, p, start, end)
                val minutes = (Duration.between(start, end).seconds / 60).toInt()
                out += EverydayBout(start, end, zs, LoadEngine.sessionPts(samples, p, Activity.EVERYDAY, minutes))
            }
            i = lastActive + 1
        }
        return out
    }

    /**
     * The day's everyday activity as one synthetic session (id [ID_PREFIX] + [date]) spanning its first to last bout,
     * with the bouts' summed pts and zone 2+ seconds; null when no bout qualifies or it earns no points.
     * [sessions] are every recorded session that day (open ones run to [now]).
     */
    fun session(
        date: LocalDate, hr: List<HrSample>, p: HrParams, sessions: List<ActivitySession>, now: Instant,
    ): ActivitySession? {
        val busy = sessions.filter { !it.isEveryday }.map { it.start to (it.end ?: now) }
        val b = bouts(hr, p, busy)
        val pts = b.sumOf { it.pts }
        if (b.isEmpty() || pts <= 0) return null
        return ActivitySession(
            ID_PREFIX + date, Activity.EVERYDAY, b.first().start, b.last().end, Source.ELIO, pts,
            activeSec = b.sumOf { it.activeSec },
        )
    }
}
