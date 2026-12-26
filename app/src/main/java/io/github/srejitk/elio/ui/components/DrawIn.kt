package io.github.srejitk.elio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import io.github.srejitk.elio.ui.theme.Motion
import io.github.srejitk.elio.ui.theme.MotionTokens

/** Remembers which tab drew in for which data, so a tab plays once per session unless its data changes. */
class DrawInGate {
    private val seen = mutableMapOf<Int, Any?>()

    /** Pure: true while this (tab, data) has not played yet. */
    fun pending(tab: Int, dataKey: Any?): Boolean = !(seen.containsKey(tab) && seen[tab] == dataKey)

    fun markPlayed(tab: Int, dataKey: Any?) { seen[tab] = dataKey }
}

/** Reveal progress 0..1. animationsOff reads 1f; hold reads 0f (pending page still sliding in); play draws 0..1; else 1f. */
@Composable
fun rememberReveal(play: Boolean, animationsOff: Boolean, hold: Boolean = false): State<Float> {
    val start = if (animationsOff) 1f else if (hold || play) 0f else 1f
    val anim = remember { Animatable(start) }
    val out = remember { mutableFloatStateOf(start) }
    LaunchedEffect(play, animationsOff, hold) {
        if (animationsOff) {
            anim.snapTo(1f)
        } else if (hold) {
            anim.snapTo(0f)
        } else if (play) {
            anim.snapTo(0f)
            out.floatValue = 0f
            anim.animateTo(1f, tween(MotionTokens.CHART_REVEAL_MS, easing = Motion.EaseOut)) { out.floatValue = value }
        } else {
            anim.snapTo(1f)
        }
        out.floatValue = anim.value
    }
    return out
}
