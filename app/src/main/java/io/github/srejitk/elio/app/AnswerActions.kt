package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.MissedNight
import io.github.srejitk.elio.engine.DipTuner
import io.github.srejitk.elio.engine.EnergyCheckIn
import kotlinx.coroutines.CancellationException

/** What the user tells Elio about the day: how they feel, and what a night with no record was. */
internal class AnswerActions(private val state: DayState, private val loader: DayLoader) {
    /**
     * Saves today's energy [rating] (1 to 5): a re-tap within [DipTuner.MERGE] changes the answer rather
     * than adding a reading. Shown at once; a store failure sets [error]. True when saved.
     */
    fun checkIn(rating: Int): Boolean {
        if (rating !in 1..5) return false
        val now = state.container.clock.instant()
        val c = EnergyCheckIn(now, rating)
        val from = now.minus(DipTuner.MERGE)
        try {
            state.container.store.replaceCheckIn(c, from)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = "Couldn't save your check-in. Try again."
            return false
        }
        // Show the pick right away; the full refresh reads Health Connect and can take seconds.
        state.model.value?.let { m ->
            val next = m.copy(snapshot = m.snapshot.copy(checkIns = m.snapshot.checkIns.filter { it.at < from } + c))
            state.show(next)
        }
        loader.refreshLocal()
        return true
    }

    // ---- screen state helpers for the nav layer ----

    /**
     * Answers "No sleep recorded last night": [asleepMin] is 0 for "Stayed up", or the hours the user says they slept.
     * Saved as confirmed (so it is never guessed again) and counted in Elio only, then the model is rebuilt from the
     * store at once. False, with [error] set, when the store write failed or there is no such night to answer.
     */
    fun answerSleepCheck(asleepMin: Int): Boolean {
        val m = state.model.value ?: return false
        if (m.missedNight == null) { loader.refreshLocal(); return false }
        try {
            state.container.store.saveMissedNight(MissedNight(m.snapshot.date, asleepMin.coerceIn(0, MAX_ENTERED_SLEEP_MIN), confirmed = true))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = CHANGE_NOT_SAVED
            return false
        }
        loader.refreshLocal()
        return true
    }
}

/** The most sleep a night can be entered as: 10 h. */
private const val MAX_ENTERED_SLEEP_MIN = 600
