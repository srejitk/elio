package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.data.Hydration
import io.github.srejitk.elio.data.WaterEntry
import io.github.srejitk.elio.ui.state.WATER_NOT_SYNCED
import io.github.srejitk.elio.ui.state.WaterLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant

/** Logging water: the store first, the screen at once, then Health Connect. */
internal class WaterActions(private val state: DayState, private val loader: DayLoader) {
    /**
     * Logs [ml] of water at [at] (now by default, never later than now). Saved to the store and shown at once, then
     * written to Health Connect; [onResult] hears the outcome ([WaterLog.Saved] carries `synced = false` when only the
     * Health Connect write failed). Without [onResult], a failure goes to [error].
     */
    fun logWater(ml: Int, at: Instant = state.container.clock.instant(), onResult: ((WaterLog) -> Unit)? = null) {
        val now = state.container.clock.instant()
        fun report(r: WaterLog) {
            if (onResult != null) onResult(r)
            else if (r is WaterLog.Failed) state.error.value = r.message
            else if (r is WaterLog.Saved && !r.synced) state.error.value = WATER_NOT_SYNCED
        }
        if (ml !in Hydration.CUSTOM_RANGE) { report(WaterLog.Failed("Pick an amount from 1 to ${Hydration.CUSTOM_RANGE.last} ml.")); return }
        val entry = WaterEntry(minOf(at, now), ml)
        try {
            state.container.store.addWater(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            report(WaterLog.Failed("Couldn't save that. Try again.")); return
        }
        showWater { it + entry }
        state.scope.launch {
            val synced = try {
                if (!state.container.health.available()) false else { state.container.health.writeWater(entry); true }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
            if (!synced) state.unsyncedWater.value += entry
            report(WaterLog.Saved(entry, "Added $ml ml", synced))
            loader.refreshLocal()
        }
    }

    /** Removes [entry] (Undo of a log): out of the store and the model at once, then out of Health Connect as far as it will go. */
    fun removeWater(entry: WaterEntry): Boolean {
        try {
            state.container.store.removeWater(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = "Couldn't remove that entry. Try again."
            return false
        }
        showWater { list -> list.indexOfFirst { it == entry }.let { i -> if (i < 0) list else list.filterIndexed { j, _ -> j != i } } }
        state.unsyncedWater.value -= entry
        state.scope.launch {
            // best effort: the entry may never have reached Health Connect
            try { if (state.container.health.available()) state.container.health.deleteWater(entry) } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("Health Connect water delete", e) }
            loader.refreshLocal()
        }
        return true
    }

    /**
     * Changes [old] to [ml] at [at] (never later than now, never before the day began): the old entry goes out of the
     * store and Health Connect, the new one goes in. False, with [error] set, when the store refused it.
     */
    fun editWater(old: WaterEntry, ml: Int, at: Instant): Boolean {
        if (ml !in Hydration.CUSTOM_RANGE) { state.error.value = "Pick an amount from 1 to ${Hydration.CUSTOM_RANGE.last} ml."; return false }
        val now = state.container.clock.instant()
        val day = state.model.value?.snapshot?.date ?: now.atZone(state.container.clock.zone).toLocalDate()
        val entry = WaterEntry(at.coerceIn(day.atStartOfDay(state.container.clock.zone).toInstant(), now), ml)
        if (entry == old) return true
        try {
            state.container.store.removeWater(old)
            state.container.store.addWater(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = "Couldn't save that change. Try again."
            return false
        }
        showWater { list -> list.indexOfFirst { it == old }.let { i -> if (i < 0) list + entry else list.filterIndexed { j, _ -> j != i } + entry } }
        state.unsyncedWater.value -= old
        state.scope.launch {
            val synced = try {
                if (!state.container.health.available()) false else {
                    try { state.container.health.deleteWater(old) } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("Health Connect water delete", e) }
                    state.container.health.writeWater(entry); true
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
            if (!synced) state.unsyncedWater.value += entry
            loader.refreshLocal()
        }
        return true
    }

    /** Rebuilds the model with the water changed by [f]. */
    private fun showWater(f: (List<WaterEntry>) -> List<WaterEntry>) {
        val m = state.model.value ?: return
        try {
            val next = DayModelFactory.build(m.snapshot.copy(water = f(m.snapshot.water)))
            state.show(next)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Diag.failed("model rebuild", e) // the refresh that follows reads the store
        }
    }
}
