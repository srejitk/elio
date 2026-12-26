package io.github.srejitk.elio.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How a screen tells the user something happened. One snackbar at a time (a new one replaces the old), above the
 * nav bar: about 5 s, 8 s when it carries an action. Haptics are sparing: [confirm] on save/log, [reject] on an
 * error, [toggle] on a switch. Every method is safe to call with the default [NoopFeedback].
 */
interface Feedback {
    /** Shows [message]; [actionLabel] adds one action (Undo, Retry) that runs [onAction] when tapped. */
    fun show(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {}
    fun confirm() {}
    fun reject() {}
    fun toggle(on: Boolean = true) {}
    fun cue(c: Cue) {}

    /** Light tick when the user switches tab. */
    fun tick() {}
}

/** Does nothing: the default, so previews and screen tests compile and run without a host. */
object NoopFeedback : Feedback

val LocalFeedback = staticCompositionLocalOf<Feedback> { NoopFeedback }

internal const val SNACKBAR_MS = 5_000L
internal const val SNACKBAR_ACTION_MS = 8_000L

internal class SnackbarFeedback(
    private val host: SnackbarHostState,
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback,
    private val sounds: (Cue) -> Unit = {},
) : Feedback {
    private var job: Job? = null

    override fun show(message: String, actionLabel: String?, onAction: (() -> Unit)?) {
        job?.cancel()
        host.currentSnackbarData?.dismiss()
        job = scope.launch {
            val ms = if (actionLabel != null) SNACKBAR_ACTION_MS else SNACKBAR_MS
            // Indefinite plus our own timeout: M3's Short/Long are 4 s/10 s, not the 5 s/8 s the design asks for.
            val result = withTimeoutOrNull(ms) {
                host.showSnackbar(message, actionLabel, withDismissAction = false, duration = SnackbarDuration.Indefinite)
            }
            if (result == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }

    override fun cue(c: Cue) = sounds(c)
    override fun confirm() = haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    override fun reject() = haptics.performHapticFeedback(HapticFeedbackType.Reject)
    override fun tick() = haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    override fun toggle(on: Boolean) =
        haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
}

/** A [Feedback] that shows its snackbars on [host]. Provide it with `CompositionLocalProvider(LocalFeedback provides it)`. */
@Composable
fun rememberFeedback(host: SnackbarHostState, scope: CoroutineScope, haptics: HapticFeedback = LocalHapticFeedback.current, sounds: (Cue) -> Unit = {}): Feedback =
    remember(host, scope, haptics, sounds) { SnackbarFeedback(host, scope, haptics, sounds) }

private const val GENERIC_ERROR = "Something went wrong. Try again."

/** Words safe to show a person: short plain messages pass; anything that looks like exception or stack text is replaced. */
fun plainError(raw: String?): String {
    val m = raw?.trim().orEmpty()
    val technical = m.isEmpty() || m.length > 80 || m.contains("Exception") || m.contains("java.") ||
        m.contains("kotlin") || m.contains("android.") || m.contains("com.") || m.contains("\n") || m.contains(" at ")
    return if (technical) GENERIC_ERROR else m
}
