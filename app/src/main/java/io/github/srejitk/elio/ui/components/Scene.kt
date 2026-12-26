package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlin.random.Random

val TAB_SCENE_H: Dp = 306.dp

/** Pager-driven overrides for [Scene]; the default draws exactly as a plain Scene. */
@Immutable
class SceneFrame(
    val height: Dp? = null,
    val fadeBottom: Boolean = false,
    val shiftX: () -> Float = { 0f },
    val reveal: () -> Float = { 1f },
)

val LocalSceneFrame: ProvidableCompositionLocal<SceneFrame> = staticCompositionLocalOf { SceneFrame() }

/** Translation that keeps a page's backdrop screen-anchored while the pager scrolls. */
fun sceneShift(page: Int, currentPage: Int, offsetFraction: Float, widthPx: Float): Float =
    -((page - currentPage) - offsetFraction) * widthPx

/** Full-bleed signature band: sky gradient, soft glow at the now point, ground shade, grain, hairline bottom edge. */
@Composable
fun Scene(height: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = ElioTheme.colors
    val s = c.scene
    val frame = LocalSceneFrame.current
    val base: Color = c.base
    Box(modifier.fillMaxWidth().height(frame.height ?: height).clipToBounds()) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer { translationX = frame.shiftX() }
                .background(Brush.verticalGradient(listOf(s.top, s.bottom)))
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    val center = Offset(w * 0.5f, h * 0.58f)
                    val rx = 250.dp.toPx()
                    drawRect(
                        Brush.radialGradient(listOf(s.glow, s.glowEdge), center = center, radius = rx),
                    )
                    drawRect(
                        Brush.verticalGradient(
                            listOf(c.text1.copy(alpha = 0f), s.ground, s.ground),
                            startY = h * 0.55f, endY = h,
                        ),
                        topLeft = Offset(0f, h * 0.55f), size = androidx.compose.ui.geometry.Size(w, h * 0.45f),
                    )
                    val rnd = Random(7)
                    val n = (w * h / 900f).toInt()
                    repeat(n) {
                        drawRect(
                            c.text1.copy(alpha = s.grain * 1.4f),
                            Offset(rnd.nextFloat() * w, rnd.nextFloat() * h), androidx.compose.ui.geometry.Size(1.5f, 1.5f),
                        )
                    }
                    if (!frame.fadeBottom) {
                        drawLine(s.hairline, Offset(0f, h - 0.5f), Offset(w, h - 0.5f), strokeWidth = 1.dp.toPx())
                    }
                },
        )
        if (frame.fadeBottom) {
            Box(
                Modifier.align(Alignment.TopStart).fillMaxWidth().height(40.dp)
                    .background(Brush.verticalGradient(listOf(s.top, s.top.copy(alpha = 0f)))),
            )
        }
        Box(
            Modifier.matchParentSize().drawWithContent {
                val r = frame.reveal()
                if (r >= 1f) drawContent() else clipRect(right = size.width * r) { this@drawWithContent.drawContent() }
            },
            content = content,
        )
        if (frame.fadeBottom) {
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(32.dp)
                    .background(Brush.verticalGradient(listOf(base.copy(alpha = 0f), base))),
            )
        }
    }
}

/** r5 callout: activity tint fill with a 1.5dp outline in the activity fill colour, ink text. */
@Composable
fun SceneCallout(title: String, sub: String?, colors: ActivityColors, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.background(colors.tint, shape).border(1.5.dp, colors.fill, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(title, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
        if (sub != null) Text(sub, style = EbType.label, color = colors.ink)
    }
}

/** Loading scene: the lit band stays, one flat dashed line at mid height, no markers. */
@Composable
fun SceneSkeleton(height: Dp) {
    val line = ElioTheme.colors.reserveStrong
    Scene(height) {
        Box(
            Modifier.fillMaxWidth().height(height).padding(horizontal = 20.dp).drawBehind {
                drawLine(
                    line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                )
            },
        )
    }
}
