package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.MotionTokens

/** Steps [current] by [delta] and clamps the result to [range]. */
fun stepAmount(current: Int, delta: Int, range: IntRange): Int =
    (current + delta).coerceIn(range.first, range.last)

/** Amount hero: 56/600 value with unit, flanked by 48dp round minus and plus in `sunk`. */
@Composable
fun AmountStepper(name: String?, value: Int, unit: String, step: Int, range: IntRange, onChange: (Int) -> Unit) {
    val c = ElioTheme.colors
    val downDesc = if (name.isNullOrEmpty()) "Decrease" else "Decrease $name"
    val upDesc = if (name.isNullOrEmpty()) "Increase" else "Increase $name"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        StepCircle("−", downDesc, enabled = value > range.first) { onChange(stepAmount(value, -step, range)) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            Text(
                value.toString(), modifier = Modifier.alignByBaseline(), color = c.text1,
                style = EbType.numeralHero.copy(fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                unit, modifier = Modifier.alignByBaseline(), color = c.text2,
                style = EbType.rowTitle.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
            )
        }
        StepCircle("+", upDesc, enabled = value < range.last) { onChange(stepAmount(value, step, range)) }
    }
}

@Composable
private fun StepCircle(glyph: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(c.sunk)
            .pressClickable(enabled = enabled, scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            glyph, color = if (enabled) c.text1 else c.text3, softWrap = false,
            style = EbType.rowTitle.copy(fontSize = 24.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
        )
    }
}

/** Centered row of 36dp choice chips (radius 18); selected is `pill` / `pillInk`, each in a 48dp target. */
@Composable
fun ChoiceChips(labels: List<String>, selected: Int?, onPick: (Int) -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.heightIn(min = 48.dp)
                    .pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Tab, onClick = { onPick(i) })
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.height(36.dp).clip(shape).background(if (on) c.pill else androidx.compose.ui.graphics.Color.Transparent)
                        .then(if (on) Modifier else Modifier.border(1.dp, c.chipRing, shape))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = if (on) c.pillInk else c.text1, softWrap = false)
                }
            }
        }
    }
}

/** 48dp row between hairlines: "Time" on the left, the value and a chevron on the right. */
@Composable
fun TimeRow(text: String, onClick: () -> Unit) {
    val c = ElioTheme.colors
    val style = EbType.rowTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawLine(c.divider, Offset(0f, 0f), Offset(size.width, 0f), stroke)
                drawLine(c.divider, Offset(0f, size.height), Offset(size.width, size.height), stroke)
            }
            .pressClickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.time), style = style, color = c.text1)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text, style = style, color = c.text2)
            Icon(Glyphs.chevron, contentDescription = null, tint = c.text2, modifier = Modifier.size(16.dp))
        }
    }
}

/** Primary 56dp pill (radius 28, 17/600). With [deleteLabel], delete is an amber-ringed outline pill beside it, half width each. */
@Composable
fun LogSheetButtons(primary: String, onPrimary: () -> Unit, deleteLabel: String? = null, onDelete: () -> Unit = {}) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (deleteLabel != null) {
            val ring = c.caffeine.fill.copy(alpha = 0.6f)
            Box(
                Modifier.weight(1f).height(56.dp)
                    .pressClickable(scale = MotionTokens.PRESS_SCALE_PILL, role = Role.Button, onClick = onDelete)
                    .clip(shape).border(1.dp, ring, shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(deleteLabel, style = EbType.buttonLarge, color = c.caffeine.ink, textAlign = TextAlign.Center)
            }
        }
        Box(
            Modifier.weight(1f).height(56.dp)
                .pressClickable(scale = MotionTokens.PRESS_SCALE_PILL, role = Role.Button, onClick = onPrimary)
                .clip(shape).background(c.pill),
            contentAlignment = Alignment.Center,
        ) {
            Text(primary, style = EbType.buttonLarge, color = c.pillInk, textAlign = TextAlign.Center)
        }
    }
}
