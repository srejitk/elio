package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.MotionTokens

private enum class NavTab(val label: String) { Now("Now"), Trends("Trends"), You("You") }

private fun navIcon(name: String, draw: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 22.dp, 22.dp, 24f, 24f).apply {
        path(
            fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, pathBuilder = draw,
        )
    }.build()

private val clockIcon = navIcon("clock") {
    moveTo(20f, 12f); arcToRelative(8f, 8f, 0f, true, true, -16f, 0f); arcToRelative(8f, 8f, 0f, true, true, 16f, 0f)
    moveTo(12f, 8f); verticalLineToRelative(4f); lineToRelative(3f, 2f)
}
private val barsIcon = navIcon("bars") {
    moveTo(4f, 20f); verticalLineTo(10f); moveTo(10f, 20f); verticalLineTo(4f); moveTo(16f, 20f); verticalLineToRelative(-7f); moveTo(22f, 20f); horizontalLineTo(2f)
}
private val personIcon = navIcon("person") {
    moveTo(12f, 12f); arcToRelative(4f, 4f, 0f, true, false, 0f, -8f); arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
    moveTo(4f, 21f); curveToRelative(1.5f, -4f, 4.5f, -6f, 8f, -6f); reflectiveCurveToRelative(6.5f, 2f, 8f, 6f)
}

private fun iconOf(t: NavTab) = when (t) { NavTab.Now -> clockIcon; NavTab.Trends -> barsIcon; NavTab.You -> personIcon }

/** Bottom bar: Now, Trends, You. 96dp buttons, 64x32 icon pill (radius 16), 1px top line; the whole button is the target. */
@Composable
fun ElioNavBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Column(modifier.fillMaxWidth().background(c.base)) {
        Box(Modifier.fillMaxWidth().size(width = 0.dp, height = 1.dp).background(c.divider))
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.Top,
        ) {
            NavTab.values().forEachIndexed { i, t -> NavCell(t, i == selected) { onSelect(i) } }
        }
    }
}

@Composable
private fun NavCell(tab: NavTab, active: Boolean, onClick: () -> Unit) {
    val c = ElioTheme.colors
    val fg = if (active) c.text1 else c.text2
    Column(
        Modifier.width(96.dp).heightIn(min = 48.dp).testTag("navTab_${tab.label}")
            .semantics(mergeDescendants = true) { selected = active }
            .pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(width = 64.dp, height = 32.dp).clip(RoundedCornerShape(16.dp)).then(if (active) Modifier.background(c.card2) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Icon(remember(tab) { iconOf(tab) }, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp)) }
        Text(tab.label, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = fg, textAlign = TextAlign.Center)
    }
}

@Preview @Composable private fun NavLight() = ElioTheme(false) { ElioNavBar(0, {}) }

@Preview @Composable private fun NavDark() = ElioTheme(true) { ElioNavBar(1, {}) }
