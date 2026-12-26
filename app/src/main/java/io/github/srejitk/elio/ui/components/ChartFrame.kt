package io.github.srejitk.elio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.MotionTokens

/** Chart card: radius 24, title, optional top-right hint, the chart, and one caption line saying what it means. */
@Composable
fun ChartFrame(
    title: String,
    caption: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    content: @Composable () -> Unit,
) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = EbType.cardTitle, color = c.text1, modifier = Modifier.weight(1f))
            if (hint != null) Text(hint, style = EbType.chartLabel, color = c.text3)
        }
        content()
        Text(caption, style = EbType.body, color = c.text2)
    }
}

/** A 2dp ring drawn 2dp outside the bounds; draws nothing when [on] is false. */
fun Modifier.selectedRing(on: Boolean, color: Color, radius: Dp = 6.dp): Modifier =
    if (!on) this else drawWithContent {
        drawContent()
        val w = 2.dp.toPx()
        val out = 2.dp.toPx()
        val inset = out + w / 2
        drawRoundRect(
            color = color,
            topLeft = Offset(-inset, -inset),
            size = Size(size.width + inset * 2, size.height + inset * 2),
            cornerRadius = CornerRadius(radius.toPx() + inset),
            style = Stroke(w),
        )
    }

/** Grows from the baseline (scaleY from the bottom), staggered by [index]; full height at once with reduced motion. */
fun Modifier.growFromBaseline(index: Int, play: Boolean = true): Modifier = composed {
    val off = LocalAnimationsOff.current
    val still = off || !play
    val p = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (still) p.snapTo(1f) else {
            p.snapTo(0f)
            p.animateTo(1f, tween(MotionTokens.BAR_GROW_MS, index * MotionTokens.BAR_STAGGER_MS, MotionTokens.GROW_EASING))
        }
    }
    graphicsLayer {
        scaleY = if (still) 1f else p.value
        transformOrigin = TransformOrigin(0.5f, 1f)
    }
}
