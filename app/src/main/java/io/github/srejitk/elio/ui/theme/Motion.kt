package io.github.srejitk.elio.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.staticCompositionLocalOf

/** Shared motion curves: ease-out for anything arriving or responding to a touch, ease-in only for things leaving. */
object Motion {
    val EaseOut = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EaseIn = CubicBezierEasing(0.3f, 0f, 1f, 1f)
    val EaseInOut = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
}

/** Motion durations, distances and scales. Tune here. */
object MotionTokens {
    const val DRILL_ENTER_MS = 300
    const val DRILL_EXIT_MS = 220
    const val DRILL_TRAVEL = 0.30f
    const val DRILL_RECEDE = 0.10f
    const val DRILL_RECEDE_SCALE = 0.97f

    const val MODAL_ENTER_MS = 280
    const val MODAL_EXIT_MS = 210
    const val MODAL_BEHIND_SCALE = 0.98f

    const val LATERAL_MS = 260
    const val LATERAL_EXIT_MS = 200

    const val PRESS_IN_MS = 90
    const val PRESS_OUT_MS = 150
    const val PRESS_SCALE_ROW = 0.98f
    const val PRESS_SCALE_CARD = 0.985f
    const val PRESS_SCALE_SMALL = 0.96f
    const val PRESS_SCALE_PILL = 0.97f

    const val VALUE_MS = 220
    const val EXPAND_MS = 220
    const val ITEM_MS = 240
    const val CHART_REVEAL_MS = 420

    const val PRESS_MS = 300
    val PRESS_EASING = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    const val ENTER_MS = 500
    val ENTER_EASING = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.1f)
    const val ENTER_RISE_DP = 10
    const val STAGGER_MS = 60
    const val STAGGER_CAP = 6
    const val BAR_GROW_MS = 700
    val GROW_EASING = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.05f)
    const val BAR_STAGGER_MS = 30
    const val FILL_SWEEP_MS = 800
    const val POP_FROM = 0.6f
    const val POP_MS = 450
    val BREATHE_EASING = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)
    const val BELL_MS = 2400
    val BELL_EASING = CubicBezierEasing(0.2f, 0.7f, 0.3f, 1f)
    const val MARKER_MS = 900
    val MARKER_EASING = CubicBezierEasing(0.34f, 1.25f, 0.64f, 1f)
    const val PAGE_TINT_MS = 1200
}

/** True when the system "remove animations" setting is on; every motion must then snap. */
val LocalAnimationsOff = staticCompositionLocalOf { false }

/** Shared spring tokens. Every animation built from these must snap when [animationsOff] is true. */
object ElioMotion {
    fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 700f)
    fun <T> spatialFast(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 1400f)
    fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
    fun <T> effectsFast(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 3800f)

    fun animationsOff(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}
