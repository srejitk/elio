package io.github.srejitk.elio.engine

import kotlin.math.ceil

/**
 * Weekly active minutes against the WHO adult guideline: 150-300 minutes of moderate activity a week, or half that of
 * vigorous, or a mix (vigorous minutes count double), and muscle strengthening on 2 or more days.
 *
 * Effort is read from points per minute, which already follow heart rate: about 2.5 pts/min is the bottom of moderate
 * (roughly 40% of heart-rate reserve) and about 5 pts/min the bottom of vigorous (roughly 60%). Sessions without heart
 * rate use the default points per activity, so a walk without HR counts as light. It is an estimate, not a measurement.
 */
object ActivityMinutes {
    const val WEEKLY_GOAL = 150
    const val WEEKLY_UPPER = 300
    const val STRENGTH_DAYS_GOAL = 2
    const val MODERATE_PTS_PER_MIN = 2.5
    const val VIGOROUS_PTS_PER_MIN = 5.0

    /** A strength session needs at least this long to count as a muscle-strengthening day. */
    const val MIN_STRENGTH_MIN = 10

    /** Moderate-equivalent minutes of one session: 0 when light, [minutes] when moderate, double when vigorous. */
    fun moderateEquivalent(minutes: Int, pts: Int): Int {
        if (minutes <= 0) return 0
        val perMin = pts.toDouble() / minutes
        return when {
            perMin >= VIGOROUS_PTS_PER_MIN -> minutes * 2
            perMin >= MODERATE_PTS_PER_MIN -> minutes
            else -> 0
        }
    }

    /** Minutes a day over [daysLeft] days (today included) that reach the goal from [have], or null when already there. */
    fun perDayToGo(have: Int, daysLeft: Int): Int? {
        val left = WEEKLY_GOAL - have
        return if (left <= 0 || daysLeft <= 0) null else ceil(left.toDouble() / daysLeft).toInt()
    }
}
