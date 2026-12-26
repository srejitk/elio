package io.github.srejitk.elio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff

/** Share of a [totalMs] bar still filled after [elapsedMs]: linear, clamped to 0..1. */
fun drainFraction(elapsedMs: Long, totalMs: Int): Float {
    if (totalMs <= 0) return 0f
    return ((totalMs - elapsedMs).toDouble() / totalMs).coerceIn(0.0, 1.0).toFloat()
}

/** Quantises an animation fraction to whole-second steps. */
private class SteppedEasing(private val steps: Long) : Easing {
    override fun transform(fraction: Float): Float {
        if (fraction >= 1f) return 1f
        val done = (fraction * steps).toLong()
        return done.toFloat() / steps.toFloat()
    }
}

/** 3dp bar that drains linearly from full to empty over [totalMs] starting at [startedAtMs]. Reduced motion steps it once per second. */
@Composable
fun DrainLine(startedAtMs: Long, totalMs: Int, color: Color, modifier: Modifier = Modifier) {
    val off = LocalAnimationsOff.current
    val anim = remember(startedAtMs, totalMs, off) { Animatable(drainFraction(0, totalMs)) }
    LaunchedEffect(startedAtMs, totalMs, off) {
        val now = withFrameMillis { it }
        val elapsed = (now - startedAtMs).coerceAtLeast(0L)
        if (totalMs <= 0) {
            anim.snapTo(0f)
            return@LaunchedEffect
        }
        // Reduced motion keeps whole-second steps rather than continuous movement.
        val e = if (off) elapsed / 1000L * 1000L else elapsed
        val remaining = (totalMs - e).coerceAtLeast(0L)
        anim.snapTo(drainFraction(e, totalMs))
        if (remaining <= 0L) return@LaunchedEffect
        val easing = if (off) SteppedEasing((remaining + 999L) / 1000L) else LinearEasing
        anim.animateTo(0f, tween(durationMillis = remaining.toInt(), easing = easing))
    }
    Box(modifier.fillMaxWidth(anim.value.coerceIn(0f, 1f)).height(3.dp).background(color))
}
