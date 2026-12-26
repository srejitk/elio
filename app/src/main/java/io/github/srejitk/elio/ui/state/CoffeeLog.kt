package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.CaffeineDose

/** Said when the dose is kept on this phone but Health Connect would not take it. */
const val COFFEE_NOT_SYNCED = "Saved on this phone, couldn't sync to Health Connect."

/** What happened to a coffee log, handed to the screen so it can say so in plain words. */
sealed interface CoffeeLog {
    /**
     * The dose is in the store and shown at once. [synced] is false when Health Connect did not take it
     * (off, denied or failed): the entry is still kept on this phone. [message] reads "Logged 95 mg at 14:10".
     */
    data class Saved(val dose: CaffeineDose, val message: String, val synced: Boolean) : CoffeeLog

    /** Nothing was saved; [message] says why in plain words. */
    data class Failed(val message: String) : CoffeeLog

    /** A repeat of the log just made (double tap): nothing was saved a second time. */
    data object Ignored : CoffeeLog
}

/** The dose a "Logged today" row stands for. */
fun LoggedDoseUi.toDose() = CaffeineDose(java.time.Instant.ofEpochMilli(atMs), mg.toDouble())
