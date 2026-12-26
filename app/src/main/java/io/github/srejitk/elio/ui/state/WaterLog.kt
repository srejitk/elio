package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.WaterEntry

/** Said when the water is kept on this phone but Health Connect would not take it. */
const val WATER_NOT_SYNCED = "Saved on this phone, couldn't sync to Health Connect."

/** What happened to a water log, handed to the screen so it can say so in plain words. */
sealed interface WaterLog {
    /** The entry is in the store and shown at once; [synced] is false when Health Connect did not take it. [message] reads "Added 250 ml". */
    data class Saved(val entry: WaterEntry, val message: String, val synced: Boolean) : WaterLog

    /** Nothing was saved; [message] says why in plain words. */
    data class Failed(val message: String) : WaterLog
}
