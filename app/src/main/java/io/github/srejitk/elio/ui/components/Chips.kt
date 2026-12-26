package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.MotionTokens

fun activityIcon(a: Activity): ImageVector = when (a) {
    Activity.WALK -> Icons.Filled.DirectionsWalk
    Activity.RUN -> Icons.Filled.DirectionsRun
    Activity.TABLE_TENNIS -> Icons.Filled.SportsTennis
    Activity.BADMINTON -> Glyphs.shuttle
    Activity.MEDITATION -> Icons.Filled.SelfImprovement
    Activity.STRENGTH -> Icons.Filled.FitnessCenter
    Activity.OTHER -> Icons.Filled.Bolt
    Activity.EVERYDAY -> Icons.Filled.MonitorHeart
}

/** 36dp icon chip, radius 12, activity tint with ink icon. */
@Composable
fun ActivityChip(activity: Activity, modifier: Modifier = Modifier) {
    val ac = ElioTheme.colors.activity(activity)
    Box(modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(ac.tint), contentAlignment = Alignment.Center) {
        Icon(activityIcon(activity), contentDescription = null, tint = ac.ink, modifier = Modifier.size(22.dp))
    }
}

/** Dashed "forecast" chip: 12/500 text2, 1dp dashed border, radius 999. */
@Composable
fun ForecastChip(modifier: Modifier = Modifier, label: String = "forecast") {
    val c = ElioTheme.colors
    val border = c.forecastChipBorder
    Box(
        modifier
            .drawBehind {
                drawRoundRect(
                    color = border,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) { Text(label, style = EbType.label, color = c.text2) }
}

/**
 * Select chip: 36dp visual in a 48dp target, radius 18, `chip` type. Unselected = card + inset 1dp chipRing + text1.
 * Selected = pill / pillInk, or [accent] / card when an accent is given.
 */
@Composable
fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Color? = null) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val bg = if (!selected) c.card else accent ?: c.pill
    val fg = if (!selected) c.text1 else if (accent != null) c.card else c.pillInk
    Box(
        modifier.heightIn(min = 48.dp).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.heightIn(min = 36.dp).clip(shape).background(bg)
                .then(if (selected) Modifier else Modifier.border(1.dp, c.chipRing, shape))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, style = EbType.chip, color = fg, softWrap = false) }
    }
}

/** Horizontally scrolling chip row (8dp gap, 16dp side padding) that brings the selected chip into view. */
@Composable
fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, accent: Color? = null) {
    val state = rememberLazyListState()
    val off = LocalAnimationsOff.current
    LaunchedEffect(selected) {
        if (selected !in labels.indices) return@LaunchedEffect
        val visible = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == selected }
        val vp = state.layoutInfo
        val inView = visible != null && visible.offset >= vp.viewportStartOffset && visible.offset + visible.size <= vp.viewportEndOffset
        if (inView) return@LaunchedEffect
        if (off) state.scrollToItem(selected) else state.animateScrollToItem(selected)
    }
    LazyRow(
        modifier, state = state, contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(labels) { i, l -> SelectChip(l, i == selected, { onSelect(i) }, accent = accent) }
    }
}

@Preview @Composable private fun ChipsLight() = ElioTheme(false) { PreviewChips() }

@Preview @Composable private fun ChipsDark() = ElioTheme(true) { PreviewChips() }

@Composable
private fun PreviewChips() {
    Row(Modifier.background(ElioTheme.colors.base).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Activity.values().forEach { ActivityChip(it, Modifier.padding(end = 8.dp)) }
        ForecastChip()
    }
}
