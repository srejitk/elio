package io.github.srejitk.elio.ui.screens.energy

import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.ui.components.Cue
import io.github.srejitk.elio.ui.components.Feedback
import io.github.srejitk.elio.ui.state.COFFEE_NOT_SYNCED
import io.github.srejitk.elio.ui.state.CoffeeLog
import io.github.srejitk.elio.ui.state.LoggedDoseUi

/**
 * Says what a coffee log did: "Logged 95 mg at 14:10" with Undo (plus that Health Connect missed it, when it did),
 * or why nothing was saved. A repeated tap says nothing.
 */
fun Feedback.coffeeLogged(r: CoffeeLog, undo: (CaffeineDose) -> Unit) {
    when (r) {
        is CoffeeLog.Saved -> {
            confirm()
            cue(Cue.LOG)
            show(if (r.synced) r.message else "${r.message}. $COFFEE_NOT_SYNCED", "Undo") { cue(Cue.UNDO); undo(r.dose) }
        }
        is CoffeeLog.Failed -> { reject(); show(r.message) }
        CoffeeLog.Ignored -> Unit
    }
}

/** After a row of "Logged today" is deleted: "Removed 95 mg from 14:10" with Undo. */
fun Feedback.coffeeRemoved(d: LoggedDoseUi, restore: (LoggedDoseUi) -> Unit) {
    confirm()
    show("Removed ${d.mg} mg from ${d.timeLabel}", "Undo") { restore(d) }
}
