package io.github.srejitk.elio.app

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import io.github.srejitk.elio.ui.theme.Motion.EaseIn
import io.github.srejitk.elio.ui.theme.Motion.EaseInOut
import io.github.srejitk.elio.ui.theme.Motion.EaseOut
import io.github.srejitk.elio.ui.theme.MotionTokens as T

/**
 * Screen-to-screen motion, one language per relationship (see [Kind]); timings live in MotionTokens.
 * Nothing fades through to the window: screens beneath only move or scale. Animations off means None.
 */
object NavMotion {
    enum class Kind { Tab, Drill, Modal, Lateral, Instant }

    fun isTab(route: String?) = route in TABS_SET
    private val TABS_SET = setOf("today", "week", "body")
    private val MODALS = setOf("session", "review", "winddown", "meditation", "energy")

    fun kind(from: String?, to: String?): Kind = when {
        isTab(from) && isTab(to) -> Kind.Instant
        from == "firstrun" || to == "firstrun" -> Kind.Instant
        from == "day/{date}" && to == "day/{date}" -> Kind.Lateral
        to in MODALS -> Kind.Modal
        to?.startsWith("after/") == true -> Kind.Modal
        else -> Kind.Drill
    }

    /** +1 when [toDate] is later (ISO text compare), -1 when earlier, 0 when unknown or equal. */
    fun lateralDirection(fromDate: String?, toDate: String?): Int =
        if (fromDate == null || toDate == null) 0 else fromDate.compareTo(toDate).let { if (it < 0) 1 else if (it > 0) -1 else 0 }

    /** True when both ends are bottom tabs, or animations are off: the switch is instant. */
    fun instant(from: String?, to: String?, animationsOff: Boolean) =
        animationsOff || kind(from, to) == Kind.Instant

    fun enter(from: String?, to: String?, off: Boolean, dir: Int = 1): EnterTransition =
        if (instant(from, to, off)) EnterTransition.None
        else when (kind(from, to)) {
            Kind.Modal -> slideInVertically(tween(T.MODAL_ENTER_MS, easing = EaseOut)) { it }
            Kind.Lateral -> slideInHorizontally(tween(T.LATERAL_MS, easing = EaseInOut)) { dir * it }
            else -> slideInHorizontally(tween(T.DRILL_ENTER_MS, easing = EaseOut)) { (it * T.DRILL_TRAVEL).toInt() } +
                fadeIn(tween(T.DRILL_ENTER_MS / 2, easing = EaseOut))
        }

    fun exit(from: String?, to: String?, off: Boolean, dir: Int = 1): ExitTransition =
        if (instant(from, to, off)) ExitTransition.None
        else when (kind(from, to)) {
            Kind.Modal -> scaleOut(tween(T.MODAL_ENTER_MS, easing = EaseInOut), targetScale = T.MODAL_BEHIND_SCALE)
            Kind.Lateral -> slideOutHorizontally(tween(T.LATERAL_MS, easing = EaseInOut)) { -dir * it }
            else -> slideOutHorizontally(tween(T.DRILL_ENTER_MS, easing = EaseInOut)) { (-T.DRILL_RECEDE * it).toInt() } +
                scaleOut(tween(T.DRILL_ENTER_MS, easing = EaseInOut), targetScale = T.DRILL_RECEDE_SCALE)
        }

    /** NavHost pop: [from] is the screen being popped, [to] the one revealed; the kind is the forward one. */
    fun popEnter(from: String?, to: String?, off: Boolean): EnterTransition =
        if (instant(from, to, off)) EnterTransition.None
        else when (kind(to, from)) {
            Kind.Modal -> scaleIn(tween(T.MODAL_EXIT_MS, easing = EaseOut), initialScale = T.MODAL_BEHIND_SCALE)
            else -> slideInHorizontally(tween(T.DRILL_EXIT_MS, easing = EaseOut)) { (-T.DRILL_RECEDE * it).toInt() } +
                scaleIn(tween(T.DRILL_EXIT_MS, easing = EaseOut), initialScale = T.DRILL_RECEDE_SCALE)
        }

    fun popExit(from: String?, to: String?, off: Boolean): ExitTransition =
        if (instant(from, to, off)) ExitTransition.None
        else when (kind(to, from)) {
            Kind.Modal -> slideOutVertically(tween(T.MODAL_EXIT_MS, easing = EaseIn)) { it }
            else -> slideOutHorizontally(tween(T.DRILL_EXIT_MS, easing = EaseIn)) { it }
        }

    /** The developer-options / accessibility "remove animations" switch sets the animator duration scale to 0. */
    fun animationsOff(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}
