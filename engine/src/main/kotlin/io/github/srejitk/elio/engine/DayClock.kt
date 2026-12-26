package io.github.srejitk.elio.engine

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Which day the app treats as "today": the evening before runs until you wake. */
object DayClock {
    /** Hours before the wake target at which a new day starts, if you have not logged waking yet. */
    private const val ROLLOVER_LEAD_MIN = 180

    fun logicalDate(now: Instant, zone: ZoneId, wakeTarget: LocalTime, wokeToday: Boolean): LocalDate {
        val date = now.atZone(zone).toLocalDate()
        if (wokeToday) return date
        val minute = maxOf(0, wakeTarget.hour * 60 + wakeTarget.minute - ROLLOVER_LEAD_MIN)
        return if (now < rolloverInstant(date, LocalTime.of(minute / 60, minute % 60), zone)) date.minusDays(1) else date
    }

    /**
     * The first instant of [date] whose wall clock reads [at] or later. Compared as instants, not wall-clock minutes,
     * so the day never steps back: in the hour repeated when clocks go back, the first pass of [at] counts; in the hour
     * skipped when they go forward, the day turns at the first instant after the gap.
     */
    private fun rolloverInstant(date: LocalDate, at: LocalTime, zone: ZoneId): Instant {
        val local = date.atTime(at)
        val transition = zone.rules.getTransition(local)
        if (transition != null && transition.isGap) return transition.instant
        // not in a gap: the earlier offset is the first time the wall clock shows `at`
        return local.atZone(zone).withEarlierOffsetAtOverlap().toInstant()
    }
}
