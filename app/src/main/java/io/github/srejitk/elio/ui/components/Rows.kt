package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.SessionRowUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format

/** Budget-card session row: 36dp chip, title + caption, pts in a 52dp right lane. Min height 48dp. */
@Composable
fun SessionRow(row: SessionRowUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).pressClickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ActivityChip(row.activity)
        Column(Modifier.weight(1f)) {
            Text(row.title, style = EbType.rowTitle, color = c.text1)
            Text(row.subtitle, style = EbType.caption, color = c.text2)
        }
        Text(
            Format.count(row.pts), style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
            color = if (row.pts == 0) c.text2 else c.text1, textAlign = TextAlign.End, modifier = Modifier.width(52.dp),
        )
    }
}

/**
 * Plain option row (radius 14, min 50dp). Selected: sleep tint + 1.5dp sleep fill inset + check badge
 * ([activity] swaps to that activity's colours, e.g. caffeine). Unselected: 1dp reserve outline + empty radio.
 */
@Composable
fun OptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    leading: (@Composable () -> Unit)? = null,
    colors: io.github.srejitk.elio.ui.theme.ActivityColors = ElioTheme.colors.sleep,
) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val surface = if (selected) Modifier.background(colors.tint, shape).border(BorderStroke(1.5.dp, colors.fill), shape)
    else Modifier.border(BorderStroke(1.dp, c.reserve), shape)
    Row(
        modifier.fillMaxWidth().heightIn(min = 50.dp).clip(shape).then(surface)
            .pressClickable(role = Role.RadioButton, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = EbType.rowTitle.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium), color = c.text1)
            if (subtitle != null) Text(subtitle, style = EbType.caption, color = c.text2)
        }
        if (value != null) Text(value, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
        if (selected) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(colors.fill), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.selected), tint = c.card, modifier = Modifier.size(14.dp))
            }
        } else {
            Box(Modifier.size(20.dp).border(BorderStroke(1.dp, c.outlineStrong), CircleShape))
        }
    }
}

/** `.list`: card radius 28, 20dp side padding, 1dp ring; optional muted [title] head. Rows draw their own top divider; the first is clipped. */
@Composable
fun ListCard(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(c.card).border(BorderStroke(1.dp, c.ring), shape).padding(horizontal = 20.dp)) {
        if (title != null) Text(title, style = EbType.caption, color = c.text2, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
        Column(
            Modifier.clipToBounds().layout { m, cons ->
                val p = m.measure(cons)
                val up = 1.dp.roundToPx()
                layout(p.width, (p.height - up).coerceAtLeast(0)) { p.place(0, -up) }
            },
            content = content,
        )
    }
}

/**
 * `.list-row`: min 56dp, 17/500 label (+ 14 muted [sub]), optional right [value] (14/500 muted) and chevron.
 * When label and value do not fit on one line (large text) the value moves under the label; it is never ellipsised.
 */
@Composable
fun ListRow(
    label: String,
    sub: String? = null,
    value: String? = null,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    leading: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    val c = ElioTheme.colors
    val click = if (onClick != null) Modifier.pressClickable(role = Role.Button, onClick = onClick) else Modifier
    Column(modifier.fillMaxWidth().then(click)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) Icon(leading, null, tint = c.text1, modifier = Modifier.padding(end = 12.dp).size(24.dp))
            Layout(
                content = {
                    Column {
                        Text(label, style = EbType.rowTitle, color = c.text1)
                        if (sub != null) Text(sub, style = EbType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2)
                    }
                    if (value != null) Text(value, style = EbType.caption.copy(lineHeight = 20.sp), color = c.text2, textAlign = TextAlign.Start)
                    if (trailingIcon != null) Icon(trailingIcon, null, tint = c.text2, modifier = Modifier.size(16.dp))
                    else if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.text2, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier.weight(1f).heightIn(min = 55.dp).padding(vertical = 8.dp),
            ) { ms, cons ->
                val gap = 12.dp.roundToPx()
                val label = ms[0]
                val val_ = if (value != null) ms[1] else null
                val chev = if (chevron || trailingIcon != null) ms.last() else null
                val chevM = chev?.measure(Constraints())
                val avail = cons.maxWidth - (chevM?.let { it.width + gap } ?: 0)
                val lNat = label.maxIntrinsicWidth(cons.maxHeight.coerceAtMost(10_000))
                val vNat = val_?.maxIntrinsicWidth(cons.maxHeight.coerceAtMost(10_000)) ?: 0
                val inline = val_ == null || lNat + gap + vNat <= avail
                val lp: Placeable; val vp: Placeable?
                if (inline || val_ == null) {
                    vp = val_?.measure(Constraints(maxWidth = vNat.coerceAtMost(avail)))
                    lp = label.measure(Constraints(maxWidth = (avail - (vp?.let { it.width + gap } ?: 0)).coerceAtLeast(0)))
                } else {
                    lp = label.measure(Constraints(maxWidth = avail))
                    vp = val_.measure(Constraints(maxWidth = avail))
                }
                val body = if (inline) maxOf(lp.height, vp?.height ?: 0) else lp.height + (vp?.height ?: 0)
                val h = maxOf(body, chevM?.height ?: 0).coerceAtLeast(cons.minHeight)
                layout(cons.maxWidth, h) {
                    val top = (h - body) / 2
                    if (inline) {
                        lp.place(0, (h - lp.height) / 2)
                        vp?.place(avail - vp.width, (h - vp.height) / 2)
                    } else {
                        lp.place(0, top); vp?.place(0, top + lp.height)
                    }
                    chevM?.place(cons.maxWidth - chevM.width, (h - chevM.height) / 2)
                }
            }
        }
    }
}

/** `.radio-row`: min 56dp, 24dp ring dot (filled pill dot when selected), 17/500 title + muted sub. */
@Composable
fun RadioRow(title: String, sub: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Column(modifier.fillMaxWidth().pressClickable(role = Role.RadioButton, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 55.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(24.dp).border(BorderStroke(2.dp, if (selected) c.pill else c.reserveStrong), CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(c.pill)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = EbType.rowTitle, color = c.text1)
                if (sub != null) Text(sub, style = EbType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2)
            }
        }
    }
}

@Preview @Composable private fun RowsLight() = ElioTheme(false) { PreviewRows() }

@Preview @Composable private fun RowsDark() = ElioTheme(true) { PreviewRows() }

@Composable
private fun PreviewRows() {
    Column(Modifier.background(ElioTheme.colors.base).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SessionRow(SessionRowUi("a", Activity.TABLE_TENNIS, "Table tennis", "19:00 · 75 min · main event", 560, false), {})
        OptionRow("20-min nap", "13:30, bed stays 22:45", true, {})
        OptionRow("10-min walk", "13:30, 20 pts from reserve", false, {})
    }
}
