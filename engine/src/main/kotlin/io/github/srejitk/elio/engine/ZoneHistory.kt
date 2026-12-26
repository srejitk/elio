package io.github.srejitk.elio.engine

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The phone was in [zone] from [from] until the next span starts. */
data class ZoneSpan(val from: Instant, val zone: ZoneId)

/**
 * Which time zone the phone was in, and when, so a night slept at home at 23:00 still reads 23:00 after a flight.
 * [spans] are oldest first. Nothing is known about the time before the first one: it reads as that span's zone.
 */
data class ZoneHistory(val spans: List<ZoneSpan>) {
    val latest: ZoneId? get() = spans.lastOrNull()?.zone

    /** The zone in effect at [t], or null when [t] is before the first span, so nothing recorded it. */
    fun recordedAt(t: Instant): ZoneId? = spans.lastOrNull { !it.from.isAfter(t) }?.zone

    /** The zone to read [t] in; [fallback] only when there is no history at all. */
    fun zoneAt(t: Instant, fallback: ZoneId): ZoneId = recordedAt(t) ?: spans.firstOrNull()?.zone ?: fallback

    fun dateOf(t: Instant, fallback: ZoneId): LocalDate = t.atZone(zoneAt(t, fallback)).toLocalDate()

    /** The zone [date] was mostly lived in: the one in effect at its noon. */
    fun zoneOn(date: LocalDate, fallback: ZoneId): ZoneId =
        zoneAt(date.atTime(LocalTime.NOON).atZone(fallback).toInstant(), fallback)

    /** This history with the phone in [zone] from [at] on; itself when it already is. */
    fun moved(at: Instant, zone: ZoneId): ZoneHistory =
        if (latest == zone) this else ZoneHistory((spans.filter { it.from.isBefore(at) } + ZoneSpan(at, zone)).takeLast(MAX_SPANS))

    /** True when the zone changed within [NEAR] of [date], so a record's date can differ by one between the two clocks. */
    fun changedNear(date: LocalDate, fallback: ZoneId): Boolean {
        val noon = date.atTime(LocalTime.NOON).atZone(fallback).toInstant()
        return spans.drop(1).any { Duration.between(it.from, noon).abs() <= NEAR }
    }

    /** The instants [from]..[to] can span on any clock used around them: from the earliest start to the latest end. */
    fun range(from: LocalDate, to: LocalDate, fallback: ZoneId): Pair<Instant, Instant> {
        val zones = around(from, to, fallback)
        return zones.minOf { from.atStartOfDay(it).toInstant() } to zones.maxOf { to.plusDays(1).atStartOfDay(it).toInstant() }
    }

    private fun around(from: LocalDate, to: LocalDate, fallback: ZoneId): Set<ZoneId> {
        val lo = from.minusDays(1).atStartOfDay(fallback).toInstant()
        val hi = to.plusDays(2).atStartOfDay(fallback).toInstant()
        return (listOf(zoneAt(lo, fallback)) + spans.filter { it.from.isAfter(lo) && it.from.isBefore(hi) }.map { it.zone }).toSet()
    }

    /**
     * [r] with the zone it was slept in. A recorded zone wins over the one the record came with, which stands in only
     * for nights from before the history began. A night on a plane ends before the phone changes zone: when it is no
     * morning on the clock left behind but is one at the destination, it is read there.
     */
    fun stamp(r: SleepRecord, fallback: ZoneId): SleepRecord {
        val slept = recordedAt(r.end) ?: r.zone ?: zoneAt(r.end, fallback)
        val landed = spans.firstOrNull { it.from.isAfter(r.end) && Duration.between(r.end, it.from) <= LANDING && it !== spans.first() }?.zone
        val onPlane = landed != null && !SleepProcessor.isMainCandidate(r, slept) && SleepProcessor.isMainCandidate(r, landed)
        return r.copy(zone = if (onPlane) landed else slept)
    }

    companion object {
        val NONE = ZoneHistory(emptyList())
        private const val MAX_SPANS = 200
        private val NEAR = Duration.ofHours(60)

        /** Longest after a sleep on the way that the phone still picks up the zone it was flying to. */
        private val LANDING = Duration.ofHours(12)
    }
}
