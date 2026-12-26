package io.github.srejitk.elio.ui.screens.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.MomentKind
import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.SelectChip
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.MomentUi
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.MotionTokens

/** The review hero: how many moments still need a label, or the all-clear when there are none. */
@Composable
internal fun ReviewHero(empty: Boolean, toLabel: Int) {
    val c = ElioTheme.colors
    val bg = if (c.isDark) c.card else ColorMath.nowTint(15f, false)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(bg).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (empty) {
            Text(stringResource(R.string.all_clear), style = EbType.eyebrow, color = c.text2)
            Text(stringResource(R.string.nothing_to_label_yet), style = EbType.cardFigure.copy(fontSize = 24.sp, lineHeight = 30.sp), color = c.text1)
            Text(
                stringResource(R.string.moments_show_up_here_after_a_walk),
                style = EbType.body.copy(fontSize = 15.sp, lineHeight = 21.sp), color = c.text1,
            )
        } else {
            Text("$toLabel to label", style = EbType.eyebrow, color = c.text2)
            Text(stringResource(R.string.tell_elio_what_these_were), style = EbType.cardFigure.copy(fontSize = 24.sp, lineHeight = 30.sp), color = c.text1)
            Text(
                stringResource(R.string.labels_help_tomorrows_plan_read_you_better),
                style = EbType.body.copy(fontSize = 15.sp, lineHeight = 21.sp), color = c.text1,
            )
        }
    }
}

/** The amber card shown when the newest Zepp reading is old. */
@Composable
internal fun SyncCard(line: String, onOpenZepp: () -> Unit) {
    val c = ElioTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.caffeine.tint).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.today_isnt_complete), style = EbType.eyebrow, color = c.caffeine.ink)
        Text(line, style = EbType.body, color = if (c.isDark) c.text1 else c.caffeine.pillInk)
        Box(
            Modifier.padding(top = 2.dp).heightIn(min = 48.dp).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onOpenZepp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(c.caffeine.ink).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.open_zepp), style = EbType.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = if (c.isDark) c.caffeine.pillInk else c.card, maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun dotColor(kind: MomentKind): androidx.compose.ui.graphics.Color {
    val c = ElioTheme.colors
    return when (kind) {
        MomentKind.MOVING, MomentKind.ACTIVE -> c.walk.fill
        MomentKind.STILL -> c.everyday
    }
}

@Composable
private fun MomentDot(kind: MomentKind, modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).clip(CircleShape).background(dotColor(kind)))
}

/** A labelled moment folded to one line: dot, title over time, "<Label> ✓" and "Change". */
@Composable
internal fun FoldedMoment(m: MomentUi, onChange: () -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    val label = m.label ?: return
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.ring, shape)
            .padding(horizontal = 10.dp, vertical = 2.dp).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.weight(1f).padding(start = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MomentDot(m.kind)
            Column(Modifier.weight(1f)) {
                Text(m.title, style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.time, style = EbType.headerDetail, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(
            Modifier.heightIn(min = 48.dp).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onChange),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(c.pill).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(labelText(label), style = EbType.chip, color = c.pillInk, maxLines = 1, softWrap = false)
                Icon(Glyphs.check, contentDescription = null, tint = c.pillInk, modifier = Modifier.size(12.dp))
            }
        }
        Box(
            Modifier.heightIn(min = 48.dp)
                .pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onChange).padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.change), style = EbType.chip, color = c.text2, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun LabelChip(label: MomentLabel, time: String, selected: Boolean, onClick: () -> Unit) {
    val name = labelText(label)
    Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "$name, $time" }) {
        SelectChip(name, selected, onClick)
    }
}

/** An unlabelled moment: its own card with the five labels wrapping below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MomentCard(m: MomentUi, onLabel: (String, MomentLabel?) -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.ring, shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                MomentDot(m.kind, Modifier.padding(top = 5.dp))
                Text(m.title, style = EbType.cardTitle, color = c.text1)
            }
            Text(m.time, style = EbType.headerDetail, color = c.text2, maxLines = 1, softWrap = false)
        }
        Text(m.detail, style = EbType.headerDetail, color = c.text2)
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MomentLabel.entries.forEach { l ->
                LabelChip(l, m.time, m.label == l) { onLabel(m.key, toggled(m.label, l)) }
            }
        }
    }
}

/** "1 private moment, hidden from your plan" under the cards. */
@Composable
internal fun PrivateFooter(count: Int) {
    val c = ElioTheme.colors
    val line = if (count == 1) "1 private moment, hidden from your plan" else "$count private moments, hidden from your plan"
    Text(
        line, Modifier.fillMaxWidth().padding(top = 2.dp),
        style = EbType.headerDetail, color = c.text2, textAlign = TextAlign.Center,
    )
}
