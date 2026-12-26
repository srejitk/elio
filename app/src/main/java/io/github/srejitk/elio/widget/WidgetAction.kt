package io.github.srejitk.elio.widget

import io.github.srejitk.elio.engine.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What a widget button asks the app to do once it is open. */
sealed interface WidgetAction {
    data object Coffee : WidgetAction
    data class Start(val activity: Activity) : WidgetAction
}

/**
 * The last widget tap, waiting for the app to act on it. Process-local on purpose: only [WidgetActionActivity], which is
 * not exported, writes it, so no other app can start a session or open the coffee sheet through MainActivity's intent.
 * A tap older than [MAX_AGE_MS] is dropped, so one that was never handled cannot fire much later.
 */
object PendingWidgetAction {
    const val MAX_AGE_MS = 60_000L

    class Pending(val action: WidgetAction, val atMs: Long)

    private val state = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = state

    fun set(action: WidgetAction, nowMs: Long) { state.value = Pending(action, nowMs) }

    fun clear() { state.value = null }

    /** The waiting action, if it is fresh; clears it either way. */
    fun take(nowMs: Long): WidgetAction? {
        val p = state.value
        state.value = null
        return p?.takeIf { nowMs - it.atMs <= MAX_AGE_MS }?.action
    }
}
