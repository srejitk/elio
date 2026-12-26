package io.github.srejitk.elio.data

import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

/** Daily water goal and the pace toward it. Pure. */
object Hydration {
    /** ml per kg of body weight when the user has set no goal of their own. */
    const val ML_PER_KG = 32.0
    val GOAL_RANGE = 500..6000
    val QUICK_ADD_ML = listOf(250, 500)
    val CUSTOM_RANGE = 1..2000

    /** The goal in ml: the user's own, else about 32 ml per kg rounded to 50 (never under 1 L). */
    fun goalMl(profile: Profile, weightKg: Double = profile.weightKg): Int =
        profile.waterGoalMl ?: defaultGoalMl(weightKg)

    fun defaultGoalMl(weightKg: Double): Int = ((weightKg * ML_PER_KG / 50).roundToInt() * 50).coerceIn(1000, 4000)

    /** Drinking is paced from wake to this long before bed; after it nothing is due and no reminder is sent. */
    val CUTOFF_BEFORE_BED: Duration = Duration.ofHours(3)

    /** Less than this behind pace is not worth a reminder. */
    const val SLACK_ML = 250

    /** How much of [goal] is due by [at] if drinking is spread evenly from [from] to [until]. */
    fun expectedMl(goal: Int, from: Instant, until: Instant, at: Instant): Int {
        val span = Duration.between(from, until).toMillis()
        if (span <= 0) return goal
        val f = Duration.between(from, at).toMillis().toDouble() / span
        return (goal * f.coerceIn(0.0, 1.0)).roundToInt()
    }
}
