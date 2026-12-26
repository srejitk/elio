package io.github.srejitk.elio.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.Motion
import io.github.srejitk.elio.ui.theme.MotionTokens

/**
 * Primary action (D2): 56dp, radius = height / 2, `button` type. [tall] is the live/night screens' 60dp pill
 * with `buttonLarge`. Default fill is `pill`; pass [activity] to use that activity's fill. Press scales to 0.97
 * over PRESS_MS on PRESS_EASING, and snaps under Reduce Motion.
 */
@Composable
fun ActionPill(
    label: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activity: Activity? = null,
    enabled: Boolean = true,
    tall: Boolean = false,
) {
    val c = ElioTheme.colors
    val ac = activity?.let { c.activity(it) }
    val bg = ac?.fill ?: c.pill
    val fg = ac?.pillInk ?: c.pillInk
    val src = remember { MutableInteractionSource() }
    val pressed = src.collectIsPressedAsState().value
    val off = LocalAnimationsOff.current
    val scale by animateFloatAsState(
        pressScaleTarget(pressed, off, MotionTokens.PRESS_SCALE_PILL),
        tween(MotionTokens.PRESS_MS, easing = MotionTokens.PRESS_EASING), label = "press",
    )
    Row(
        modifier.fillMaxWidth().heightIn(min = if (tall) 60.dp else 56.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.4f }
            .clip(RoundedCornerShape(50)).background(bg)
            .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
            Box(Modifier.size(10.dp))
        }
        Text(label, style = if (tall) EbType.buttonLarge else EbType.button, color = fg, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
    }
}

/** Outlined secondary pill, only ever beside a primary. */
@Composable
fun SecondaryPill(label: String, icon: ImageVector? = null, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Row(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(999.dp))
            .border(BorderStroke(1.5.dp, c.reserveStrong), RoundedCornerShape(999.dp))
            .pressClickable(scale = MotionTokens.PRESS_SCALE_PILL, role = Role.Button, onClick = onClick).padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = c.text1, modifier = Modifier.size(20.dp))
            Box(Modifier.size(8.dp))
        }
        Text(label, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1, softWrap = false)
    }
}

/** Small pill: 40dp visual inside a 48dp hit area. Use only inside a card. */
@Composable
fun SmallPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Box(modifier.heightIn(min = 48.dp).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(999.dp)).background(c.pill).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Text(label, style = EbType.caption.copy(fontWeight = FontWeight.Bold), color = c.pillInk, softWrap = false)
        }
    }
}

/** Outlined small pill (`.pill-sm.is-outline`): 40dp visual in a 48dp target, 1.5dp reserveStrong ring. */
@Composable
fun OutlinePillSmall(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Box(modifier.heightIn(min = 48.dp).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(999.dp))
                .border(BorderStroke(1.5.dp, c.reserveStrong), RoundedCornerShape(999.dp)).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text1, softWrap = false) }
    }
}

/** Tinted small pill with an icon (e.g. Log coffee): [colors] tint, 1dp fill ring, ink label. 40dp visual in a 48dp target. */
@Composable
fun TintPill(label: String, icon: ImageVector?, colors: ActivityColors, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(999.dp)
    Box(modifier.heightIn(min = 48.dp).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Row(
            Modifier.heightIn(min = 40.dp).clip(shape).background(colors.tint).border(BorderStroke(1.dp, colors.fill), shape)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = colors.ink, modifier = Modifier.size(18.dp))
            Text(label, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
        }
    }
}

/** Quiet text link, text2 14/500, 48dp target. */
@Composable
fun TextLink(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.heightIn(min = 48.dp).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(label, style = EbType.caption, color = ElioTheme.colors.text2, softWrap = false)
    }
}

/** "Back to Today" action pill with home icon. */
@Composable
fun BackToTodayPill(onClick: () -> Unit, modifier: Modifier = Modifier) =
    ActionPill(stringResource(R.string.back_to_today), Icons.Filled.Home, onClick, modifier)

@Preview @Composable private fun PillsLight() = ElioTheme(false) { PreviewPills() }

@Preview @Composable private fun PillsDark() = ElioTheme(true) { PreviewPills() }

@Composable
private fun PreviewPills() {
    androidx.compose.foundation.layout.Column(Modifier.background(ElioTheme.colors.base).padding(20.dp)) {
        ActionPill("Start run", null, {}, activity = Activity.RUN)
        Row(Modifier.padding(top = 12.dp)) { SecondaryPill("End", null, {}); SmallPill("Open Zepp", {}); TextLink("Not now", {}) }
    }
}
