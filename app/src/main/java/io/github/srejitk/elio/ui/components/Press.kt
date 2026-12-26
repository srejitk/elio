package io.github.srejitk.elio.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.Motion
import io.github.srejitk.elio.ui.theme.MotionTokens

internal fun pressScaleTarget(pressed: Boolean, off: Boolean, scale: Float): Float =
    if (pressed && !off) scale else 1f

/** Clickable that keeps the default ripple and scales what follows it in the chain while pressed (snaps off under Reduce Motion). */
fun Modifier.pressClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    scale: Float = MotionTokens.PRESS_SCALE_ROW,
    onClick: () -> Unit,
): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val off = LocalAnimationsOff.current
    val ms = if (pressed) MotionTokens.PRESS_IN_MS else MotionTokens.PRESS_OUT_MS
    val s by animateFloatAsState(pressScaleTarget(pressed, off, scale), tween(ms, easing = Motion.EaseOut), label = "press")
    this.graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = LocalIndication.current, enabled = enabled, onClickLabel = onClickLabel, role = role, onClick = onClick)
}
