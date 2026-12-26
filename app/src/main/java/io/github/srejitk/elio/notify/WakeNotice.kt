package io.github.srejitk.elio.notify

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.ui.theme.Format
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** What the "Last night is in" notification says. */
data class WakeNotice(val title: String, val text: String) {
    companion object {
        private val AFTER_WAKE = Duration.ofHours(4)
        private val BEFORE_TARGET = Duration.ofHours(1)

        /**
         * The notice for [m] when today's main sleep has just arrived, else null. Needs: a wake recorded today; not yet
         * settled for today ([notified]); the switch on; now within 4 h after the wake and not before an hour ahead of
         * the wake target (a night Zepp splits in two would otherwise fire at the end of the first half).
         */
        fun check(m: DayModel, now: Instant, notified: LocalDate?, nudgesOff: Set<String>): WakeNotice? {
            if (NudgeKind.LAST_NIGHT_IN.name in nudgesOff) return null
            val wake = m.wake ?: return null
            val zone = m.snapshot.zone
            val today = now.atZone(zone).toLocalDate()
            if (m.snapshot.date != today || notified == today) return null
            if (now.isBefore(wake) || now.isAfter(wake.plus(AFTER_WAKE))) return null
            val earliest = today.atTime(earliestClock(m.wakeTarget)).atZone(zone).toInstant()
            if (now.isBefore(earliest)) return null
            val tst = m.lastNight?.tstMin?.takeIf { it > 0 } ?: return null
            return WakeNotice("Last night is in", "Slept ${Format.duration(tst)}. Today's plan is ready.")
        }

        private fun earliestClock(target: LocalTime): LocalTime = target.minus(BEFORE_TARGET)
    }
}

/**
 * Runs after a background sync: publishes Today, sets the day's nudges, and posts the notice once per wake date.
 * [publish] returns the fresh model (null when it could not be read); [plan] sets the nudges for it, so a day the app is
 * never opened still gets them; [post] shows the notification and returns false when it was not shown.
 */
class WakeNotifier(
    private val publish: suspend () -> DayModel?,
    private val now: () -> Instant,
    private val notified: () -> LocalDate?,
    private val saveNotified: (LocalDate) -> Unit,
    private val nudgesOff: () -> Set<String>,
    private val plan: (DayModel) -> Unit = {},
    private val post: (WakeNotice) -> Boolean,
) {
    suspend fun run() {
        val m = publish() ?: return
        plan(m)
        val notice = WakeNotice.check(m, now(), notified(), nudgesOff()) ?: return
        if (post(notice)) saveNotified(m.snapshot.date)
    }
}
