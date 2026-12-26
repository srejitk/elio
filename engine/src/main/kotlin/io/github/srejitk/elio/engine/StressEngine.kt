package io.github.srejitk.elio.engine

import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * A 0..100 stress score for the day so far: how long the heart ran well above resting level while you barely moved
 * ([MomentKind.STILL] moments). Minutes you labelled as a walk, workout, private or ignored do not count; minutes
 * you labelled as stress, or left unlabelled, do.
 *
 * The curve is [SCALE_MIN] minutes to reach about 63 and saturates toward 100. It is a first guess, not tuned on
 * your days yet.
 */
object StressEngine {
    const val SCALE_MIN = 120.0

    private val NOT_STRESS = setOf(MomentLabel.WALK, MomentLabel.WORKOUT, MomentLabel.PRIVATE, MomentLabel.IGNORE)

    fun minutes(moments: List<Moment>, labels: List<MomentLabelRecord>): Int {
        val skip = labels.filter { it.label in NOT_STRESS }.map { it.start }.toSet()
        val sec = moments.filter { it.kind == MomentKind.STILL && it.start !in skip }.sumOf { it.end.epochSecond - it.start.epochSecond }
        return (sec / 60).toInt()
    }

    fun score(minutes: Int): Int = (100 * (1 - exp(-minutes / SCALE_MIN))).roundToInt().coerceIn(0, 100)
}
