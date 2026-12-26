package io.github.srejitk.elio.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.Motion
import io.github.srejitk.elio.ui.theme.MotionTokens

/** Smooth resize for containers whose content expands, collapses or reflows. Plain modifier under Reduce Motion. */
@Composable
fun Modifier.elioContentSize(): Modifier =
    if (LocalAnimationsOff.current) this
    else this.animateContentSize(tween(MotionTokens.EXPAND_MS, easing = Motion.EaseInOut))
