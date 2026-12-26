package io.github.srejitk.elio.ui.screens.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.DrainLine
import io.github.srejitk.elio.ui.components.Eyebrow
import io.github.srejitk.elio.ui.components.curveYAt
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.state.NowAction
import io.github.srejitk.elio.ui.state.NowHeroUi
import io.github.srejitk.elio.ui.state.NowNoteKind
import io.github.srejitk.elio.ui.state.NowNoteUi
import io.github.srejitk.elio.ui.state.NowTint
import io.github.srejitk.elio.ui.state.TodayState
import io.github.srejitk.elio.ui.state.Tone
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import kotlinx.coroutines.delay

/** The board's alt-button fill: white 70% on light, text 8% on dark. */
private fun EbColors.altBg(): Color = if (isDark) text1.copy(alpha = 0.08f) else card.copy(alpha = 0.7f)

/** Page header: [moment] and [dateLine] on the left, the heart-rate chip (when [heartBpm] is known) and the settings button. */
@Composable
fun NowHeader(moment: String, dateLine: String, heartBpm: Int?, onSettings: () -> Unit) {
    val c = ElioTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(moment, style = EbType.pageTitle, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(dateLine, style = EbType.headerDetail, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (heartBpm != null) {
            Row(
                Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(c.card).padding(start = 10.dp, end = 12.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "Heart rate $heartBpm beats a minute, from your watch" },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Favorite, null, Modifier.size(14.dp), tint = c.walk.fill)
                Text("$heartBpm", style = EbType.chip, color = c.text1, maxLines = 1)
                Text(stringResource(R.string.bpm), style = EbType.chip.copy(fontWeight = FontWeight.Medium), color = c.text2, maxLines = 1)
            }
        }
        Box(Modifier.size(48.dp).clip(CircleShape).pressClickable(onClickLabel = "Settings, in You", role = Role.Button, onClick = onSettings), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Tune, "Settings, in You", Modifier.size(22.dp), tint = c.text1)
        }
    }
}

private fun noteIcon(kind: NowNoteKind, warm: Boolean): ImageVector = when (kind) {
    NowNoteKind.SYNCING -> Icons.Outlined.Sync
    NowNoteKind.NO_READINGS -> Icons.Outlined.Schedule
    NowNoteKind.SYNC_PAUSED -> Icons.Outlined.Pause
    NowNoteKind.SYNC_FAILED -> Icons.Outlined.Sync
    NowNoteKind.NO_SLEEP -> Icons.Outlined.Bedtime
    NowNoteKind.SESSION_MISSED -> if (warm) Icons.Outlined.Schedule else Icons.Outlined.Check
}

private val hourChips = (0 until 10).map { 240 + it * 30 }
private fun hourLabel(min: Int) = (if (min % 60 != 0) "${min / 60}.5" else "${min / 60}") + " h"

/**
 * A quiet note: [warm] (amber) or calm (card, hairline). SYNCING / NO_READINGS → "Open Zepp"; SYNC_PAUSED → allow again,
 * SYNC_FAILED → refresh, and both can be hidden;
 * NO_SLEEP: primary says you stayed up, secondary opens the hours chips (any chip reports [NowAction.SLEPT]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteCard(note: NowNoteUi, onAction: (NowAction) -> Unit, onSlept: (Int) -> Unit = {}) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    val bg = if (note.warm) c.warmBanner else c.card
    val ring = if (note.warm) c.warmBannerRing else c.divider
    val iconBg = if (note.warm) c.caffeine.tint else c.sleep.tint
    val ink = if (note.warm) c.caffeine.ink else c.sleep.ink
    var picking by remember(note) { mutableStateOf(false) }
    var picked by remember(note) { mutableStateOf<Int?>(null) }
    val primaryAction = when (note.kind) {
        NowNoteKind.SYNCING, NowNoteKind.NO_READINGS -> NowAction.OPEN_ZEPP
        NowNoteKind.SYNC_PAUSED -> NowAction.ALLOW_SYNC
        NowNoteKind.SYNC_FAILED -> NowAction.REFRESH
        NowNoteKind.NO_SLEEP -> NowAction.STAYED_UP
        NowNoteKind.SESSION_MISSED -> NowAction.WIND_DOWN
    }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(bg).border(1.5.dp, ring, shape).padding(16.dp)
            .semantics(mergeDescendants = false) { contentDescription = note.title },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(iconBg), contentAlignment = Alignment.Center) {
                Icon(noteIcon(note.kind, note.warm), null, Modifier.size(16.dp), tint = ink)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(note.title, style = EbType.cardTitle, color = c.text1)
                Text(note.body, style = EbType.body, color = c.text2Strong)
            }
        }
        if (picking) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.how_long_did_you_sleep), style = EbType.chip, color = c.text2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 5) {
                    hourChips.forEach { m ->
                        val on = picked == m
                        Box(
                            Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.pill else c.sunk)
                                .pressClickable(role = Role.RadioButton, onClick = { picked = m }),
                            contentAlignment = Alignment.Center,
                        ) { Text(hourLabel(m), style = EbType.chip, color = if (on) c.pillInk else c.text1, maxLines = 1, softWrap = false) }
                    }
                }
                Text(stringResource(R.string.counts_in_elio_only_nothing_is_written), style = EbType.axis, color = c.text2)
                val pm = picked
                NotePill(if (pm != null) "Save, ${hourLabel(pm)}" else "Save", true, enabled = pm != null) { if (pm != null) { onSlept(pm); onAction(NowAction.SLEPT) } }
            }
        }
        if (note.primary != null || note.secondary != null) {
            Row(Modifier.padding(start = 44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (note.primary != null) NotePill(note.primary, true) { onAction(primaryAction) }
                if (note.secondary != null) NotePill(note.secondary, false) {
                    if (note.kind == NowNoteKind.NO_SLEEP) picking = !picking else onAction(NowAction.HIDE_SYNC_NOTE)
                }
            }
        }
    }
}

@Composable
private fun NotePill(label: String, primary: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(Modifier.heightIn(min = 48.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.pressClickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (primary) c.pill else c.sunk).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = if (primary) c.pillInk else c.text1, maxLines = 1, softWrap = false)
        }
    }
}

private fun EbColors.tintColors(h: NowHeroUi): ActivityColors = when (h.tint) {
    NowTint.ACTIVITY -> activity(h.activity ?: Activity.WALK)
    NowTint.CAFFEINE -> caffeine
    NowTint.SLEEP -> sleep
    NowTint.RECOVERY -> meditation
}

/**
 * The one next step: tinted card (radius 32), eyebrow, title, why, the CTA (none when [NowHeroUi.cta] is null) and "Not now",
 * which swaps in [NowHeroUi.alt] when there is one.
 */
@Composable
fun NextStepCard(hero: NowHeroUi, onAction: (NowAction) -> Unit) {
    val c = ElioTheme.colors
    var shown by remember(hero) { mutableStateOf(hero) }
    val a = c.tintColors(shown)
    val shape = RoundedCornerShape(32.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(a.tint).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp)
            .semantics { contentDescription = "Next step" },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Eyebrow(shown.eyebrow, a.ink, dot = true)
        Text(shown.title, style = EbType.heroLarge, color = c.text1)
        Text(shown.why, style = EbType.bodyLarge.copy(fontSize = 15.sp), color = c.text2Strong)
        val alt = shown.alt
        if (shown.cta != null || alt != null) {
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (shown.cta != null) {
                    val act = shown.action
                    val act0 = shown.activity.takeIf { shown.tint == NowTint.ACTIVITY }
                    if (act0 != null) ActionPill(shown.cta!!, onClick = { onAction(act) }, modifier = Modifier.weight(1f), activity = act0)
                    else Box(
                        Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(50)).background(a.fill)
                            .pressClickable(role = Role.Button, onClick = { onAction(act) }).padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(shown.cta!!, style = EbType.button, color = a.pillInk, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                }
                if (alt != null) {
                    Box(
                        Modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(c.altBg())
                            .pressClickable(role = Role.Button, onClick = { shown = alt }).padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(R.string.not_now), style = EbType.caption.copy(fontSize = 15.sp), color = c.text1, maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

private const val POINTS_EXPLAINER = "A point is a minute of effort, weighted by heart rate: an easy walk earns about 1 a minute, hard running about 9. " +
    "Your %d is your usual day over the last four weeks plus 15%%, adjusted for how recovered you are. Stay inside it and you recover by tomorrow."

/** Points left, the budget bar with its legend, the room line and the energy bars. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PointsCard(state: TodayState, onEnergy: () -> Unit, onWhy: () -> Unit = {}) {
    val c = ElioTheme.colors
    var info by remember { mutableStateOf(false) }
    val est = state.tone == Tone.ESTIMATED
    val over = state.leftPts < 0
    val figure = (if (est) "~" else "") + Format.count(kotlin.math.abs(state.leftPts))
    val label = (if (over) "pts over" else "pts left") + if (est) ", estimated" else ""
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(figure, style = EbType.figure, color = c.text1, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
                    Text(label, style = EbType.bodyLarge, color = c.text2, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
                    Box(
                        Modifier.align(Alignment.CenterVertically).size(28.dp).clip(CircleShape).background(c.sunk)
                            .semantics { contentDescription = "What are points?" }
                            .pressClickable(role = Role.Button, onClick = { info = !info }),
                        contentAlignment = Alignment.Center,
                    ) { Text("?", style = EbType.chip.copy(fontWeight = FontWeight.Bold), color = c.text2) }
                }
                Text("of ${Format.count(state.totalPts)} today", style = EbType.headerDetail, color = c.text2, maxLines = 1, softWrap = false)
            }
            if (info) {
                Text(
                    POINTS_EXPLAINER.format(state.totalPts), style = EbType.chip.copy(fontWeight = FontWeight.Normal, lineHeight = 19.sp), color = c.text1,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.sunk).padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
            SpendBar(state.segments)
            Legend(state)
            if (state.roomFor.isNotEmpty()) Text(state.roomFor, style = EbType.body, color = c.text1)
            if (state.usualNote.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).pressClickable(role = Role.Button, onClick = onWhy).testTag("usualNote"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(state.usualNote, style = EbType.body, color = c.text2, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.text2, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                }
            }
        }
        val strip = state.strip
        if (strip != null) {
            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(c.divider))
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp)) { EnergyBars(state, strip, onEnergy) }
        }
    }
}

/** Dashed or hatched fills the shared BudgetBar cannot draw: walks and everyday solid, the planned session tint with a dashed edge, spare hatched. */
private fun Modifier.hatched(line: Color, bg: Color): Modifier = this.background(bg).drawBehind {
    val step = 6.dp.toPx()
    var x = -size.height
    while (x < size.width) {
        drawLine(line, androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), strokeWidth = 1.5.dp.toPx())
        x += step
    }
}

private fun Modifier.dashedBorder(color: Color, r: Float): Modifier = this.drawBehind {
    val w = 1.5.dp.toPx()
    drawRoundRect(color, androidx.compose.ui.geometry.Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        androidx.compose.ui.geometry.CornerRadius(r.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))))
}

private fun Modifier.dashedBorder(color: Color, r: Int): Modifier = dashedBorder(color, r.toFloat())

@Composable
private fun SpendBar(segments: List<io.github.srejitk.elio.ui.state.Segment>) {
    val c = ElioTheme.colors
    val shown = segments.filter { it.pts > 0 }
    val total = shown.sumOf { it.pts }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        shown.forEachIndexed { i, s ->
            val shape = RoundedCornerShape(
                topStart = if (i == 0) 7.dp else 3.dp, bottomStart = if (i == 0) 7.dp else 3.dp,
                topEnd = if (i == shown.lastIndex) 7.dp else 3.dp, bottomEnd = if (i == shown.lastIndex) 7.dp else 3.dp)
            val a = s.activity?.let { c.activity(it) }
            val m = Modifier.weight(s.pts.toFloat() / total).height(14.dp).clip(shape)
            when {
                a == null -> Box(m.hatched(c.hatch, c.sunk))
                s.planned -> Box(m.background(a.tint).dashedBorder(a.fill, 3))
                else -> Box(m.background(if (s.activity == Activity.EVERYDAY) c.everyday else a.fill))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(state: TodayState) {
    val c = ElioTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.segments.filter { it.pts > 0 }.forEach { s ->
            val a = s.activity?.let { c.activity(it) }
            val text = when {
                a == null || s.activity == null -> "Spare ${Format.count(s.pts)}"
                s.planned -> "${Format.activityName(s.activity)} ${Format.count(s.pts)}, planned"
                else -> "${Format.activityName(s.activity)} ${Format.count(s.pts)}"
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val dot = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp))
                when {
                    a == null -> Box(dot.hatched(c.hatch, c.sunk))
                    s.planned -> Box(dot.background(a.tint).dashedBorder(a.fill, 3))
                    else -> Box(dot.background(if (s.activity == Activity.EVERYDAY) c.everyday else a.fill))
                }
                Text(text, style = EbType.axis, color = c.text2, maxLines = 1, softWrap = false)
            }
        }
    }
}

private class Lbl(val x: Float, val text: String, val ink: Color, val pad: Float = 0f, val bg: Color? = null)
private class Placed(val l: Lbl, val x0: Float, val w: Float, val row: Int)

/** The one time→x mapping of the Now chart: 06:00 is 0, 24:00 is 1. */
internal fun timeToFraction(min: Float): Float = (min - 360f) / (1440f - 360f)

/** The dip span in minutes: the strip's "Dip" window when it has one, else 14:30–16:30. Never follows Now or last call. */
internal fun dipSpanMin(strip: EnergyStripUi): Pair<Float, Float> =
    strip.windows.firstOrNull { it.label == "Dip" }?.let { (strip.startMin + it.startX * strip.spanMin) to (strip.startMin + it.endX * strip.spanMin) }
        ?: (870f to 990f)

private fun hm(min: Int) = "%02d:%02d".format((min / 60) % 24, min % 60)

/**
 * "Energy today": 72 bars (15 min each, from the strip's start), past solid and forecast faded, the dip span amber on its band,
 * a dashed last-call line, a bed line, the Now line and chip, and the hour axis. Static.
 */
@Composable
private fun EnergyBars(state: TodayState, strip: EnergyStripUi, onEnergy: () -> Unit) {
    val c = ElioTheme.colors
    val tm = rememberTextMeasurer()
    val chartStyle = EbType.chartLabel
    val dipInk = c.caffeine.ink
    val caption = if (state.tone == Tone.ESTIMATED) "From your usual rhythm until last night syncs" else "Estimated from last night\u2019s sleep and your body clock"
    Column(Modifier.fillMaxWidth().pressClickable(role = Role.Button, onClick = onEnergy), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.energy_today), style = EbType.cardTitle, color = c.text1, modifier = Modifier.weight(1f, fill = false))
            Text(stringResource(R.string.past_solid_forecast_light), style = EbType.axis, color = c.text2, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
        }
        Text(caption, style = EbType.headerDetail, color = c.text2, modifier = Modifier.padding(bottom = 4.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val d = LocalDensity.current
            val wPx = with(d) { maxWidth.toPx() }
            fun xOf(frac: Float) = frac * wPx
            val mins = { f: Float -> strip.startMin + f * strip.spanMin }
            fun frac(min: Float) = timeToFraction(min)
            val nowF = if (strip.nowX != null) frac(state.nowMin.toFloat()).coerceAtMost(1f) else null // the chart ends at 24:00
            val lastF = strip.lastCallX?.let { frac(mins(it)) }
            val bedF = strip.bedX?.let { frac(mins(it)) }
            val (dipA, dipB) = dipSpanMin(strip).let { frac(it.first) to frac(it.second) }
            fun place(items: List<Lbl>): List<Placed> {
                val out = ArrayList<Placed>()
                items.forEach { it0 ->
                    val w = tm.measure(it0.text, chartStyle).size.width + with(d) { it0.pad.dp.toPx() }
                    val x0 = (it0.x - w / 2).coerceIn(0f, (wPx - w).coerceAtLeast(0f))
                    var row = 0
                    val gap = with(d) { 6.dp.toPx() }
                    while (out.any { it.row == row && !(x0 + w + gap < it.x0 || x0 > it.x0 + it.w + gap) }) row++
                    out += Placed(it0, x0, w, row)
                }
                return out
            }
            val chip = nowF?.let { place(listOf(Lbl(xOf(it), "Now ${hm(state.nowMin)}", c.card, 16f, c.text1))) }.orEmpty()
            val feats = place(strip.windows.filter { it.label == "Dip" || it.label == "Second wind" }.map {
                val (a, b) = if (it.label == "Dip") dipA to dipB else frac(mins(it.startX)) to frac(mins(it.endX))
                Lbl(xOf((a + b) / 2), it.label, if (it.label == "Dip") dipInk else c.text2, 8f, c.card)
            })
            val lows = buildList {
                strip.lastCallX?.let { add(Lbl(xOf(lastF!!), "Last call ${hm(mins(it).toInt())}", dipInk)) }
                bedF?.let { add(Lbl(xOf(it), "Bed", c.sleep.fill)) }
            }
            val lowPlaced = place(lows)
            val lowRows = 1 + (lowPlaced.maxOfOrNull { it.row } ?: 0)
            val chartH = (129 + lowRows * 15).dp
            Box(Modifier.fillMaxWidth().height(chartH)) {
                Canvas(Modifier.fillMaxSize()) {
                    val u = 1.dp.toPx()
                    val n = 72
                    val slot = size.width / n
                    run { drawRoundRect(c.dipBand, androidx.compose.ui.geometry.Offset(dipA * size.width, 38 * u), androidx.compose.ui.geometry.Size((dipB - dipA) * size.width, 66 * u), androidx.compose.ui.geometry.CornerRadius(6 * u)) }
                    for (i in 0 until n) {
                        val f = (i + 0.5f) / n
                        val y = (curveYAt(strip.curve, (360f + f * 1080f - strip.startMin) / strip.spanMin) ?: 0f).coerceIn(0f, 1f)
                        val past = nowF != null && f <= nowF
                        val inDip = f >= dipA && f <= dipB
                        val col = when { past && inDip -> c.caffeineLine; past -> c.text2; inDip -> c.dipFuture; else -> c.outline }
                        val h = y * 64 * u
                        drawRoundRect(col, androidx.compose.ui.geometry.Offset(i * slot + u / 2, 104 * u - h), androidx.compose.ui.geometry.Size(slot - u, h), androidx.compose.ui.geometry.CornerRadius(2 * u))
                    }
                    val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4 * u, 3 * u))
                    lastF?.let { drawLine(c.caffeineLine, androidx.compose.ui.geometry.Offset(it * size.width, 38 * u), androidx.compose.ui.geometry.Offset(it * size.width, 108 * u), 1.5f * u, pathEffect = dash) }
                    bedF?.let { drawLine(c.sleep.fill, androidx.compose.ui.geometry.Offset(it * size.width, 38 * u), androidx.compose.ui.geometry.Offset(it * size.width, 108 * u), 1.5f * u) }
                    if (nowF != null) drawRoundRect(c.text1, androidx.compose.ui.geometry.Offset(nowF * size.width - u, 16 * u), androidx.compose.ui.geometry.Size(2 * u, 92 * u), androidx.compose.ui.geometry.CornerRadius(u))
                }
                chip.forEach { p ->
                    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(p.x0.toInt(), 0) }.width(with(d) { p.w.toDp() }).height(18.dp).clip(RoundedCornerShape(9.dp)).background(p.l.bg!!), contentAlignment = Alignment.Center) {
                        Text(p.l.text, style = chartStyle, color = p.l.ink, maxLines = 1, softWrap = false)
                    }
                }
                feats.forEach { p ->
                    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(p.x0.toInt(), 21.dp.roundToPx()) }.width(with(d) { p.w.toDp() }).clip(RoundedCornerShape(4.dp)).background(p.l.bg!!), contentAlignment = Alignment.Center) {
                        Text(p.l.text, style = chartStyle, color = p.l.ink, maxLines = 1, softWrap = false)
                    }
                }
                lowPlaced.forEach { p ->
                    Text(p.l.text, style = chartStyle, color = p.l.ink, maxLines = 1, softWrap = false,
                        modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(p.x0.toInt(), (129 + p.row * 15).dp.roundToPx()) })
                }
                listOf(6, 9, 12, 15, 18, 21, 24).forEach { h ->
                    val f = frac(h * 60f)
                    if (f in -0.001f..1.001f) {
                        val t = "%02d".format(h % 24)
                        val w = tm.measure(t, EbType.chartMicro).size.width
                        val x0 = (xOf(f) - w / 2f).coerceIn(0f, (wPx - w).coerceAtLeast(0f))
                        Text(t, style = EbType.chartMicro, color = c.text3, maxLines = 1,
                            modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(x0.toInt(), 114.dp.roundToPx()) })
                    }
                }
            }
        }
    }
}

private fun sleptLine(dateLine: String): String? =
    dateLine.substringAfter("slept ", "").takeIf { it.isNotBlank() }?.trim()

/**
 * Caffeine, water and last-night rows. A row's button is absent when its callback is null (water: null hides "+250 ml").
 * TodayState carries no mg-at-bedtime or sleep verdict, so caffeine reads the cup count and the sleep row reads the
 * "slept ..." part of the date line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogCard(
    state: TodayState,
    onLogCoffee: (() -> Unit)?,
    onAddWater: ((Int) -> Unit)?,
    onSleep: () -> Unit,
    onWaterHistory: (() -> Unit)? = null,
    onUndoWater: (() -> Unit)? = null,
    onUndoCoffee: (() -> Unit)? = null,
    waterLoggedTick: Int = 0,
    coffeeLoggedTick: Int = 0,
) {
    val c = ElioTheme.colors
    val cups = state.strip?.coffeeXs?.size ?: 0
    val caffLine = when (cups) { 0 -> "None yet today"; 1 -> "1 cup"; else -> "$cups cups" }
    var waterUndoToken by remember { mutableIntStateOf(0) }
    var waterUndoAt by remember { mutableStateOf<Long?>(null) }
    var coffeeUndoToken by remember { mutableIntStateOf(0) }
    var coffeeUndoAt by remember { mutableStateOf<Long?>(null) }
    var lastWaterTick by remember { mutableIntStateOf(waterLoggedTick) }
    var lastCoffeeTick by remember { mutableIntStateOf(coffeeLoggedTick) }
    LaunchedEffect(waterLoggedTick) {
        if (waterLoggedTick != lastWaterTick) { lastWaterTick = waterLoggedTick; waterUndoToken++ }
    }
    LaunchedEffect(coffeeLoggedTick) {
        if (coffeeLoggedTick != lastCoffeeTick) { lastCoffeeTick = coffeeLoggedTick; coffeeUndoToken++ }
    }
    LaunchedEffect(waterUndoToken) {
        if (waterUndoToken == 0) { waterUndoAt = null; return@LaunchedEffect }
        val token = waterUndoToken
        val start = withFrameMillis { it }
        waterUndoAt = start
        delay(5000)
        if (waterUndoToken == token) waterUndoAt = null
    }
    LaunchedEffect(coffeeUndoToken) {
        if (coffeeUndoToken == 0) { coffeeUndoAt = null; return@LaunchedEffect }
        val token = coffeeUndoToken
        val start = withFrameMillis { it }
        coffeeUndoAt = start
        delay(5000)
        if (coffeeUndoToken == token) coffeeUndoAt = null
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(horizontal = 16.dp, vertical = 4.dp)) {
        val coffeeUndo = coffeeUndoAt
        LogRow(Icons.Outlined.Coffee, c.caffeine.tint, c.caffeine.ink, "Caffeine", caffLine, 60.dp,
            action = onLogCoffee?.let {
                {
                    SmallRowPill(
                        if (coffeeUndo != null) "Undo" else "Log", c.caffeine.tint, c.caffeine.ink,
                        onClick = if (coffeeUndo != null) { { coffeeUndoToken = 0; onUndoCoffee?.invoke() } } else ({ it() }),
                        normalLabel = "Log",
                        undoStartedAtMs = coffeeUndo,
                    )
                }
            })
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        val w = state.water
        if (w != null) {
            val fill = c.meditation.fill
            val tap = if (onWaterHistory != null) Modifier.pressClickable(onClickLabel = "Water history", role = Role.Button, onClick = onWaterHistory) else Modifier
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("logWaterRow").then(tap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconDisc(Icons.Outlined.WaterDrop, c.meditation.tint, c.meditation.ink)
                Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.water), style = EbType.rowTitle.copy(fontSize = 15.sp), color = c.text1)
                        Text(w.line, style = EbType.headerDetail, color = c.text2, maxLines = 1, softWrap = false)
                    }
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.sunk)) {
                        Box(Modifier.fillMaxWidth(w.progress.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(fill))
                    }
                    if (w.hint.isNotEmpty()) Text(w.hint, style = EbType.axis, color = c.text2)
                }
                if (onAddWater != null) {
                    val waterUndo = waterUndoAt
                    SmallRowPill(
                        if (waterUndo != null) "Undo" else "+250 ml", c.meditation.tint, c.meditation.ink,
                        onClick = if (waterUndo != null) { { waterUndoToken = 0; onUndoWater?.invoke() } } else ({ waterUndoToken++; onAddWater(250) }),
                        normalLabel = "+250 ml",
                        minWidth = 76.dp,
                        undoStartedAtMs = waterUndo,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        }
        val slept = sleptLine(state.dateLine)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).pressClickable(role = Role.Button, onClick = onSleep),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconDisc(Icons.Outlined.Bedtime, c.sleep.tint, c.sleep.ink)
            Text(if (slept != null) "Last night · $slept" else "Last night", style = EbType.rowTitle.copy(fontSize = 15.sp), color = c.text1, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = c.text2)
        }
    }
}

@Composable
private fun IconDisc(icon: ImageVector, bg: Color, ink: Color) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(18.dp), tint = ink) }
}

@Composable
private fun LogRow(icon: ImageVector, bg: Color, ink: Color, title: String, sub: String, minH: androidx.compose.ui.unit.Dp, action: (@Composable () -> Unit)?) {
    val c = ElioTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = minH), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconDisc(icon, bg, ink)
        Column(Modifier.weight(1f)) {
            Text(title, style = EbType.rowTitle.copy(fontSize = 15.sp), color = c.text1)
            Text(sub, style = EbType.headerDetail, color = c.text2)
        }
        action?.invoke()
    }
}

@Composable
private fun SmallRowPill(
    label: String,
    bg: Color,
    ink: Color,
    onClick: () -> Unit,
    normalLabel: String,
    minWidth: Dp = 0.dp,
    undoStartedAtMs: Long? = null,
) {
    val style = EbType.caption.copy(fontWeight = FontWeight.SemiBold)
    val tm = rememberTextMeasurer()
    val d = LocalDensity.current
    val slotPx = maxOf(tm.measure(normalLabel, style).size.width + with(d) { 32.dp.roundToPx() }, with(d) { minWidth.roundToPx() })
    val slotWidth = with(d) { slotPx.toDp() }
    Box(Modifier.width(slotWidth).heightIn(min = 48.dp).pressClickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.width(slotWidth).heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(bg), contentAlignment = Alignment.Center) {
            Text(label, style = style, color = ink, maxLines = 1, softWrap = false)
            if (undoStartedAtMs != null) {
                DrainLine(undoStartedAtMs, 5000, ink, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}
