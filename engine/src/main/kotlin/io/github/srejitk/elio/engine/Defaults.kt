package io.github.srejitk.elio.engine

import java.time.LocalTime

/**
 * What Elio assumes until the user sets it or enough days teach it. The set is saved with the profile, so changing
 * what new users start from never moves the plan of someone already using the app.
 */
enum class Defaults(
    /** Wake time with no sleep goal and no recorded nights. */
    val wake: LocalTime,
    /** The day's points until a week of days is in. */
    val startPts: Int,
    /** Activities in the order they are offered; what the user actually does still comes first. */
    val activities: List<Activity>,
    /** Longest suggestion, in minutes, for an activity the user has not done lately; null for no limit. */
    val newActivityMaxMin: Int?,
    /** From when a missing night reads as "not synced", as minutes after the wake time; null is 10:00 for everyone. */
    val nightDueAfterWakeMin: Int?,
) {
    /** What every install before 2026-12-24 runs on. A profile saved without a set reads as this one; never change it. */
    ORIGINAL(
        LocalTime.of(6, 45), 900,
        listOf(Activity.TABLE_TENNIS, Activity.RUN, Activity.STRENGTH, Activity.WALK, Activity.BADMINTON),
        null, null,
    ),

    /**
     * What a new user starts from.
     * - Wake 07:30: the median over 30,000 wearable users in 11 countries is 07:42 (Park et al. 2023, Sci Rep 13).
     * - 400 points: an active day by the WHO 2020 guideline, 30 min vigorous (about 8 pts/min at 75% of heart-rate
     *   reserve) plus about 100 from everyday walking, with the 15% [LoadEngine.dailyBudget] adds to a usual day.
     * - 30 min of something new: the same guideline's daily share, 150 min moderate over five days.
     */
    GENERAL(
        LocalTime.of(7, 30), 400,
        listOf(Activity.WALK, Activity.RUN, Activity.STRENGTH, Activity.BADMINTON, Activity.TABLE_TENNIS),
        30, 150,
    ),
    ;

    /** From when, on a day with wake time [wake], a night that has not arrived is called not synced. */
    fun nightDue(wake: LocalTime): LocalTime {
        val after = nightDueAfterWakeMin ?: return LocalTime.of(10, 0)
        // a wake late in the evening must not wrap round to early that same day
        val min = (wake.hour * 60 + wake.minute + after).coerceAtMost(24 * 60 - 1)
        return LocalTime.of(min / 60, min % 60)
    }
}
