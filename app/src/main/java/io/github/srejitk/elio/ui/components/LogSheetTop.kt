package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.MotionTokens

private val SheetTitle = EbType.cardFigure.copy(letterSpacing = 0.sp)
private val HeaderRight = EbType.cardTitle.copy(fontWeight = FontWeight.Medium)
private val HeaderDetail = EbType.headerDetail
private val HeaderAction = EbType.eyebrow
private val ChipText = EbType.chartLabel.copy(fontWeight = FontWeight.Normal)

/** Sheet header: 22/600 title on the left, a detail or an edit status with a 48dp Cancel action on the right. */
@Composable
fun LogSheetHeader(title: String, right: String, rightAction: String? = null, onRightAction: () -> Unit = {}) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = SheetTitle, color = c.text1)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (rightAction == null) {
                Text(right, style = HeaderRight, color = c.text1)
            } else {
                Text(right, style = HeaderDetail, color = c.text2)
                Box(
                    Modifier.heightIn(min = 48.dp)
                        .pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onRightAction),
                    contentAlignment = Alignment.Center,
                ) { Text(rightAction, style = HeaderAction, color = c.text2, softWrap = false) }
            }
        }
    }
}

data class LogChip(val key: Long, val text: String, val localOnly: Boolean)

private fun Modifier.leftEdgeFade(scroll: ScrollState, color: Color): Modifier = drawWithContent {
    drawContent()
    if (scroll.value > 0) {
        val fw = 24.dp.toPx()
        drawRect(
            Brush.horizontalGradient(listOf(color, Color.Transparent), startX = 0f, endX = fw),
            Offset(0f, 0f),
            Size(fw, size.height),
        )
    }
}

/** Today's drinks as left-aligned 36dp chips, newest last and scrolled into view; the left edge fades only when scrolled back. */
@Composable
fun TodayChips(chips: List<LogChip>, selectedKey: Long?, emptyText: String, onTap: (Long) -> Unit) {
    val c = ElioTheme.colors
    if (chips.isEmpty()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            Text(emptyText, style = HeaderDetail, color = c.text3)
        }
        return
    }
    val scroll = rememberScrollState()
    LaunchedEffect(chips.size, scroll.maxValue) {
        if (scroll.maxValue > 0) scroll.scrollTo(scroll.maxValue)
    }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).leftEdgeFade(scroll, c.card),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            chips.forEach { chip ->
                TodayChip(chip, chip.key == selectedKey, onClick = { onTap(chip.key) })
            }
        }
    }
}

@Composable
private fun TodayChip(chip: LogChip, selected: Boolean, onClick: () -> Unit) {
    val c = ElioTheme.colors
    val fg = if (selected) c.pillInk else c.text1
    Box(
        Modifier.heightIn(min = 48.dp)
            .pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                .background(if (selected) c.pill else c.sunk),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                chip.text,
                style = ChipText,
                color = fg,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            if (chip.localOnly) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 9.dp)
                        .size(4.dp).clip(CircleShape).background(if (selected) c.pillInk else c.text3),
                )
            }
        }
    }
}
