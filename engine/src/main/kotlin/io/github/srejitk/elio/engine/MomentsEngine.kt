package io.github.srejitk.elio.engine

import java.time.Instant

object MomentsEngine {
    const val MOVING_STEPS = 300
    const val STILL_MAX_STEPS = 30
    const val STILL_HRR = 0.30
    const val STILL_MIN_SAMPLES = 5
    private const val SLOT_SEC = 600L
    private const val ACTIVE_MIN_RATE = 3.0

    private data class Cand(val start: Instant, val end: Instant, val kind: MomentKind)

    fun moments(hr: List<HrSample>, buckets: List<StepBucket>, p: HrParams, busy: List<Pair<Instant, Instant>>, until: Instant): List<Moment> {
        val samples = hr.filter { it.at <= until }.sortedBy { it.at }
        if (samples.isEmpty()) return emptyList()
        fun floor(i: Instant) = Math.floorDiv(i.epochSecond, SLOT_SEC) * SLOT_SEC
        fun inst(s: Long) = Instant.ofEpochSecond(s)
        fun inBusy(a: Instant, b: Instant) = busy.any { it.first < b && it.second > a }

        val stepsBySlot = HashMap<Long, Int>()
        buckets.forEach { stepsBySlot.merge(floor(it.start), it.steps, Int::plus) }
        val slots = generateSequence(floor(samples.first().at)) { it + SLOT_SEC }.takeWhile { inst(it) < until }.toList()
        val threshold = p.rest + STILL_HRR * (p.max - p.rest)

        val moving = mutableListOf<Cand>()
        val still = mutableListOf<Cand>()
        for (s in slots) {
            val a = inst(s)
            val b = inst(s + SLOT_SEC)
            if (inBusy(a, b)) continue
            val steps = stepsBySlot[s] ?: 0
            val inSlot = samples.filter { it.at >= a && it.at < b }
            if (steps >= MOVING_STEPS) moving += Cand(a, b, MomentKind.MOVING)
            else if (steps < STILL_MAX_STEPS && inSlot.size >= STILL_MIN_SAMPLES && inSlot.map { it.bpm }.average() >= threshold) {
                still += Cand(a, b, MomentKind.STILL)
            }
        }
        val active = mutableListOf<Cand>()
        for (bout in EverydayEngine.bouts(samples, p, busy)) {
            val over = slots.filter { inst(it) < bout.end && inst(it + SLOT_SEC) > bout.start }
            val steps = over.sumOf { stepsBySlot[it] ?: 0 }
            val rate = if (over.isEmpty()) 0.0 else steps / (over.size * SLOT_SEC / 60.0)
            if (rate < ACTIVE_MIN_RATE) still += Cand(bout.start, bout.end, MomentKind.STILL)
            else active += Cand(bout.start, bout.end, MomentKind.ACTIVE)
        }

        val upper = merge(moving + active) { c -> if (c.any { it.kind == MomentKind.ACTIVE }) MomentKind.ACTIVE else MomentKind.MOVING }
        val lower = merge(still.filter { s -> upper.none { it.start < s.end && it.end > s.start } }) { MomentKind.STILL }

        return (upper + lower).sortedBy { it.start }.map { c ->
            val steps = slots.filter { inst(it) < c.end && inst(it + SLOT_SEC) > c.start }.sumOf { stepsBySlot[it] ?: 0 }
            val inside = samples.filter { it.at >= c.start && it.at < c.end }
            val avg = if (inside.isEmpty()) 0 else Math.round(inside.map { it.bpm }.average()).toInt()
            Moment(c.start, c.end, c.kind, steps, avg)
        }
    }

    private fun merge(list: List<Cand>, kindOf: (List<Cand>) -> MomentKind): List<Cand> {
        val out = mutableListOf<Cand>()
        var group = mutableListOf<Cand>()
        var end: Instant? = null
        fun flush() {
            if (group.isNotEmpty()) out += Cand(group.minOf { it.start }, group.maxOf { it.end }, kindOf(group))
            group = mutableListOf()
        }
        for (c in list.sortedBy { it.start }) {
            val e = end
            if (e != null && c.start > e) flush()
            group += c
            end = if (end == null || group.size == 1 || c.end > (end ?: c.end)) c.end else end
        }
        flush()
        return out
    }
}
