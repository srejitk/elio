package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.ui.theme.Format
import kotlin.math.roundToInt

/**
 * The first two weeks, said plainly. The engine already plans on thin data: sleep need is a standard 8h until
 * [NEED_NIGHTS] nights are in (SleepProcessor.needHours), points are estimated until a week of days
 * (LoadEngine.dailyBudget), and recovery signals start at [BASELINE_NIGHTS] (RecoveryEngine.read). This says which
 * of those still applies, so an early plan reads as a start, not as a verdict.
 */
object Baseline {
    const val BASELINE_NIGHTS = 14
    const val NEED_NIGHTS = 3

    /** Null once [BASELINE_NIGHTS] nights of sleep are in. */
    fun learning(m: DayModel): LearningUi? {
        val n = m.nightsAvailable
        if (n >= BASELINE_NIGHTS) return null
        val line = if (n == 0) "Learning your baseline · no nights yet" else "Learning your baseline · night $n of $BASELINE_NIGHTS"
        val need = if (n < NEED_NIGHTS) "Sleep need is a standard ${Format.duration((m.needH * 60).roundToInt())} until night $NEED_NIGHTS."
        else "Sleep need ${Format.duration((m.needH * 60).roundToInt())}, from your nights so far."
        val next = if (m.budgetEstimated) "Points are estimated for the first week."
        else "Recovery signals start at night $BASELINE_NIGHTS."
        return LearningUi(line, "$need $next")
    }
}
