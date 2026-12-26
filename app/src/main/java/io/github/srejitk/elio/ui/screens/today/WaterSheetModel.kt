package io.github.srejitk.elio.ui.screens.today

import io.github.srejitk.elio.ui.state.WaterEntryUi
import io.github.srejitk.elio.ui.theme.Format

/** The water sheet's draft: amount in ml, the drink's time, and the original time while editing (null when adding). */
data class WaterDraft(val ml: Int, val atMs: Long, val editingAtMs: Long?) {
    val editing: Boolean get() = editingAtMs != null
}

/** Pure state for the one-screen water sheet. */
object WaterSheetModel {
    const val DEFAULT_ML = 250
    val ML_RANGE = 50..2000
    val PRESETS = listOf(150, 250, 500, 750)

    fun start(nowMs: Long): WaterDraft = WaterDraft(DEFAULT_ML, nowMs, null)

    fun edit(e: WaterEntryUi): WaterDraft = WaterDraft(e.ml, e.atMs, e.atMs)

    fun primaryLabel(d: WaterDraft): String = if (d.editing) "Save" else "Add ${Format.ml(d.ml)}"

    /** Presets set the amount only; time and editing state stay as they are. */
    fun preset(d: WaterDraft, ml: Int): WaterDraft = d.copy(ml = ml.coerceIn(ML_RANGE))
}
