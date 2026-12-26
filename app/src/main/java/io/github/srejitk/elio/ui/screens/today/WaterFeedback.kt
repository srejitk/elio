package io.github.srejitk.elio.ui.screens.today

import io.github.srejitk.elio.data.WaterEntry
import io.github.srejitk.elio.ui.components.Cue
import io.github.srejitk.elio.ui.components.Feedback
import io.github.srejitk.elio.ui.state.WATER_NOT_SYNCED
import io.github.srejitk.elio.ui.state.WaterLog

/** Says what a water log did: "Added 250 ml" with Undo (plus that Health Connect missed it, when it did), or why nothing was saved. */
fun Feedback.waterLogged(r: WaterLog, undo: (WaterEntry) -> Unit) {
    when (r) {
        is WaterLog.Saved -> {
            confirm()
            cue(Cue.LOG)
            show(if (r.synced) r.message else "${r.message}. $WATER_NOT_SYNCED", "Undo") { cue(Cue.UNDO); undo(r.entry) }
        }
        is WaterLog.Failed -> { reject(); show(r.message) }
    }
}

/** "Removed 250 ml" with Undo, which logs it again. */
fun Feedback.waterRemoved(e: WaterEntry, restore: (WaterEntry) -> Unit) {
    confirm()
    show("Removed ${io.github.srejitk.elio.ui.theme.Format.ml(e.ml)}", "Undo") { restore(e) }
}
