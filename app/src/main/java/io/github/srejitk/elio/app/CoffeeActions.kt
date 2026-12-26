package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.DEFAULT_DRINKS
import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.ui.state.COFFEE_NOT_SYNCED
import io.github.srejitk.elio.ui.state.CoffeeLog
import io.github.srejitk.elio.ui.state.LogCoffeeState
import io.github.srejitk.elio.ui.state.TodayBuilder
import io.github.srejitk.elio.ui.theme.Format
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** Logging coffee: the store first, the screen at once, then Health Connect. */
internal class CoffeeActions(private val state: DayState, private val loader: DayLoader) {
    /**
     * Logs a dose taken at [at] (now by default), clamped to the logical day and never later than now. The dose is
     * saved to the store and shown at once (the model is rebuilt locally, so it appears even when Health Connect is
     * off), then written to Health Connect; [onResult] hears the outcome ([CoffeeLog.Saved] carries `synced = false`
     * when only the Health Connect write failed). A repeat of the same log within 2 s is [CoffeeLog.Ignored]. Without
     * [onResult], a failure goes to [error].
     */
    fun logCoffee(mg: Int, at: Instant = state.container.clock.instant(), onResult: ((CoffeeLog) -> Unit)? = null) {
        val now = state.container.clock.instant()
        val zone = state.container.clock.zone
        fun report(r: CoffeeLog) {
            if (onResult != null) onResult(r)
            else if (r is CoffeeLog.Failed) state.error.value = r.message
            else if (r is CoffeeLog.Saved && !r.synced) state.error.value = COFFEE_NOT_SYNCED
        }
        if (mg !in 1..500) { report(CoffeeLog.Failed("Pick an amount from 1 to 500 mg.")); return }
        val day = state.model.value?.snapshot?.date ?: now.atZone(zone).toLocalDate()
        val dayStart = day.atStartOfDay(zone).toInstant()
        val dose = CaffeineDose(at.coerceIn(dayStart, now), mg.toDouble())
        val last = lastCoffeeLog
        if (last != null && last.first == dose.mg && Duration.between(last.second, now).abs().toMillis() < DOUBLE_TAP_MS) {
            report(CoffeeLog.Ignored); return
        }
        if (!storeDose(dose)) { report(CoffeeLog.Failed(COFFEE_NOT_SAVED)); return }
        lastCoffeeLog = dose.mg to now
        val message = "Logged $mg mg at ${Format.time(dose.at, zone)}"
        state.scope.launch {
            val synced = writeDoseToHealth(dose)
            report(CoffeeLog.Saved(dose, message, synced))
            loader.refreshLocal()
        }
    }

    /**
     * Removes [dose] (Undo of a log, or delete from the list): out of the store and the model at once, then out of
     * Health Connect as far as it will go. False, with [error] set, when the store write failed.
     */
    fun removeCoffee(dose: CaffeineDose): Boolean {
        try {
            state.container.store.removeDose(dose)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = "Couldn't remove that entry. Try again."
            return false
        }
        lastCoffeeLog = null
        showDoses { list -> list.indexOfFirst { it.at == dose.at && it.mg == dose.mg }.let { i -> if (i < 0) list else list.filterIndexed { j, _ -> j != i } } }
        state.scope.launch {
            // best effort: the entry may never have reached Health Connect
            try { if (state.container.health.available()) state.container.health.deleteCaffeine(dose) } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("Health Connect caffeine delete", e) }
            loader.refreshLocal()
        }
        return true
    }

    /** Puts back a removed [dose] (Undo of a delete). False, with [error] set, when the store write failed. */
    fun restoreCoffee(dose: CaffeineDose): Boolean {
        if (!storeDose(dose)) { state.error.value = COFFEE_NOT_SAVED; return false }
        state.scope.launch { writeDoseToHealth(dose); loader.refreshLocal() }
        return true
    }

    /**
     * Changes the dose logged at [oldAtMs] to [mg] at [at] (never later than now, never before the day began): the new
     * dose goes into the store first, then the old one comes out, and Health Connect follows the logCoffee path.
     * False, with [error] set, when the old dose is gone or the store refused it.
     */
    fun editCoffee(oldAtMs: Long, mg: Int, at: Instant): Boolean {
        if (mg !in 1..500) { state.error.value = "Pick an amount from 1 to 500 mg."; return false }
        val old = try {
            state.container.store.doses(Instant.EPOCH).firstOrNull { it.at.toEpochMilli() == oldAtMs }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = CHANGE_NOT_SAVED
            return false
        } ?: return false
        val now = state.container.clock.instant()
        val zone = state.container.clock.zone
        val day = state.model.value?.snapshot?.date ?: now.atZone(zone).toLocalDate()
        val dose = CaffeineDose(at.coerceIn(day.atStartOfDay(zone).toInstant(), now), mg.toDouble())
        if (dose == old) return true
        var added = false
        try {
            state.container.store.addDose(dose)
            added = true
            state.container.store.removeDose(old)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (added) try { state.container.store.removeDose(dose) } catch (c: CancellationException) { throw c } catch (r: Exception) { Diag.failed("coffee edit rollback", r) }
            state.error.value = CHANGE_NOT_SAVED
            return false
        }
        lastCoffeeLog = null
        showDoses { list -> list.filterNot { it.at == old.at && it.mg == old.mg } + dose }
        state.scope.launch {
            val synced = try {
                if (!state.container.health.available()) false else {
                    try { state.container.health.deleteCaffeine(old) } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("Health Connect caffeine delete", e) }
                    writeDoseToHealth(dose)
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
            if (!synced) state.error.value = COFFEE_NOT_SYNCED
            loader.refreshLocal()
        }
        return true
    }

    private var lastCoffeeLog: Pair<Double, Instant>? = null

    /** Store write guarded, then the model shows the dose without waiting for a refresh. */
    private fun storeDose(dose: CaffeineDose): Boolean {
        try {
            state.container.store.addDose(dose)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        }
        showDoses { it + dose }
        return true
    }

    /** Rebuilds the model with the doses changed by [f]: Health Connect being down must not hide a logged dose. */
    private fun showDoses(f: (List<CaffeineDose>) -> List<CaffeineDose>) {
        val m = state.model.value ?: return
        try {
            val next = DayModelFactory.build(m.snapshot.copy(doses = f(m.snapshot.doses)))
            state.show(next)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Diag.failed("model rebuild", e) // the refresh that follows reads the store
        }
    }

    private suspend fun writeDoseToHealth(dose: CaffeineDose): Boolean {
        return try {
            if (!state.container.health.available()) return false
            state.container.health.writeCaffeine(dose); true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /** Available before the day model has loaded, so a tap on Log coffee while Today shows from the cache is not lost. */
    fun logCoffeeState(): LogCoffeeState = state.model.value?.let { TodayBuilder.logCoffee(it) }
        ?: TodayBuilder.logCoffee(
            state.container.clock.instant().atZone(state.container.clock.zone), (state.profile.value ?: state.container.store.profile())?.drinks ?: DEFAULT_DRINKS,
        )
}

private const val DOUBLE_TAP_MS = 2_000L
private const val COFFEE_NOT_SAVED = "Couldn't save that coffee. Try again."
