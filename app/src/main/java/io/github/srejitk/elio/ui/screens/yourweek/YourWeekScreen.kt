package io.github.srejitk.elio.ui.screens.yourweek

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.Eyebrow
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.HeroCard
import io.github.srejitk.elio.ui.components.growFromBaseline
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.FocusUi
import io.github.srejitk.elio.ui.state.YourWeekUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import java.util.Locale

private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
private const val MAX_MIN = 540
private const val MAX_PTS = 1100
private val BAR_H = 72.dp
private val PTS_H = 54.dp

private fun dur(m: Int) = "${m / 60}h${(m % 60).toString().padStart(2, '0')}"
private fun durSp(m: Int) = "${m / 60}h ${(m % 60).toString().padStart(2, '0')}"
private fun thousands(n: Int) = String.format(Locale.UK, "%,d", n)

private fun Modifier.dashedTop(color: Color): Modifier = drawBehind {
    drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
}

private fun Modifier.dashedBox(color: Color, radius: Dp): Modifier = drawBehind {
    val w = 1.5.dp.toPx()
    drawRoundRect(
        color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(radius.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

private fun Modifier.tap(label: String, onClick: () -> Unit): Modifier = composed {
    pressClickable(onClickLabel = label, role = Role.Button, onClick = onClick)
}

/** Your week (round 6): verdict, went well, one focus, active minutes, points and the numbers behind it. Opened from Now; X closes. */
@Composable
fun YourWeekScreen(
    state: YourWeekUi,
    onClose: () -> Unit,
    onDetails: () -> Unit,
    onFocus: () -> Unit,
    onUndoFocus: () -> Unit,
    focusSet: Boolean = false,
    onStart: () -> Unit = onClose,
) {
    val c = ElioTheme.colors
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.your_week), HeaderLead.CLOSE, onClose, detail = state.range, leadLabel = stringResource(R.string.close_back_to_now))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VerdictCard(state, onDetails)
            state.wentWell?.let { WentWellCard(it) }
            FocusCard(state.focus, focusSet, onFocus, onUndoFocus)
            ActiveCard(state)
            PointsCard(state)
            NumbersCard(state.numbers, open) { open = !open }
        }
        Box(Modifier.fillMaxWidth().background(c.base).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
            ActionPill(stringResource(R.string.start_the_week), null, onStart)
        }
    }
}

@Composable
private fun VerdictCard(s: YourWeekUi, onDetails: () -> Unit) {
    val c = ElioTheme.colors
    HeroCard(tint = c.sleep.tint) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(s.eyebrow, style = EbType.eyebrow, color = c.sleep.ink)
            Text(s.headline, style = EbType.pageTitle.copy(fontSize = 28.sp, lineHeight = 33.sp, letterSpacing = (-0.5).sp), color = c.text1)
            NightsChart(s)
            Text(s.subline, style = EbType.body.copy(fontSize = 15.sp, lineHeight = 21.sp), color = c.text2Strong)
            Row(
                Modifier.heightIn(min = 48.dp).padding(bottom = 0.dp).tap("Every night, in detail", onDetails),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.every_night_in_detail), style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.sleep.ink)
                Text("›", style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.sleep.ink)
            }
        }
    }
}

@Composable
private fun NightsChart(s: YourWeekUi) {
    val c = ElioTheme.colors
    val needY = BAR_H - BAR_H * (s.needMin.toFloat() / MAX_MIN)
    val desc = "Sleep each night: " + s.nights.joinToString(", ") { "${it.label} ${it.min?.let(::durSp) ?: "not recorded"}" } + ". Need ${durSp(s.needMin)}."
    Box(Modifier.fillMaxWidth().height(92.dp).padding(top = 2.dp).semantics { contentDescription = desc }) {
        Row(Modifier.fillMaxWidth().height(BAR_H), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            s.nights.forEachIndexed { i, n ->
                val h = n.min?.let { BAR_H * (it.toFloat() / MAX_MIN) } ?: 4.dp
                val bg = when {
                    n.min == null -> c.sleep.ink.copy(alpha = 0.12f)
                    n.min >= s.needMin -> c.sleep.ink
                    else -> c.sleepLight
                }
                Box(
                    Modifier.weight(1f).height(h)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp)).background(bg)
                        .growFromBaseline(i),
                ) {
                    if (n.min != null) Text(
                        dur(n.min), style = EbType.chartLabel.copy(fontSize = 10.sp), color = if (n.min >= s.needMin) c.card else c.sleep.ink,
                        maxLines = 1, softWrap = false, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().offset(y = needY).height(1.5.dp).dashedTop(c.sleep.ink))
        Text(
            "Need ${durSp(s.needMin)}", style = EbType.chartLabel.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = c.sleep.ink,
            maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.TopEnd).offset(y = needY - 16.dp).background(c.sleep.tint, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp),
        )
        Row(Modifier.fillMaxWidth().align(Alignment.BottomStart), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DAYS.forEach { Text(it, style = EbType.axis.copy(fontSize = 11.sp), color = c.text2, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun WentWellCard(text: String) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(c.okTint), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = c.okInk, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.went_well), style = EbType.axis, color = c.okInk, fontWeight = FontWeight.SemiBold)
            Text(text, style = EbType.bodyLarge.copy(fontWeight = FontWeight.Medium), color = c.text1)
        }
    }
}

@Composable
private fun FocusCard(f: FocusUi, set: Boolean, onFocus: () -> Unit, onUndo: () -> Unit) {
    val fc = ElioTheme.colors.focus
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(fc.bg).border(1.dp, fc.ring, shape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.this_weeks_one_focus), style = EbType.axis.copy(letterSpacing = 0.5.sp), color = fc.accent, fontWeight = FontWeight.Bold)
        Text(f.text, style = EbType.stepTitle.copy(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp), color = fc.ink)
        if (f.trackLine != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val desc = "This week, Monday to Sunday: ${f.filled} of 7 nights made it."
                Row(Modifier.fillMaxWidth().semantics { contentDescription = desc }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAYS.forEachIndexed { i, d ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val filled = i < f.filled
                            Box(
                                Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(10.dp)).background(if (filled) fc.dashFilled else fc.dash)
                                    .then(if (filled) Modifier else Modifier.dashedBox(fc.ink.copy(alpha = 0.22f), 10.dp)),
                                contentAlignment = Alignment.Center,
                            ) { if (filled) Icon(Icons.Filled.Check, null, tint = fc.accent, modifier = Modifier.size(14.dp)) }
                            Text(d, style = EbType.chartLabel, color = if (i == 0) fc.ink else fc.dayOff, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                Text(if (set) f.trackLine.replace("will fill", "fills") else f.trackLine, style = EbType.axis.copy(fontSize = 13.sp, lineHeight = 18.sp), color = fc.ink.copy(alpha = 0.7f))
            }
        }
        if (!set && f.button != null) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(fc.accent)
                    .clickable(role = Role.Button, onClick = onFocus).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Text(f.button, style = EbType.button, color = fc.accentInk, textAlign = TextAlign.Center) }
        }
        if (set && f.setLine != null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(fc.toast).padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Check, null, tint = fc.accent, modifier = Modifier.size(18.dp))
                Text(f.setLine, style = EbType.body.copy(lineHeight = 19.sp), color = fc.ink, modifier = Modifier.weight(1f))
                Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.undo), style = EbType.axis.copy(fontSize = 13.sp), color = fc.dayOff, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ActiveCard(s: YourWeekUi) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(c.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.active_minutes), style = EbType.button.copy(fontSize = 15.sp), color = c.text1)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${s.activeMin}", style = EbType.stepTitle, color = c.text1)
                Text(" of ${s.activeGoal}", style = EbType.axis.copy(fontSize = 13.sp), color = c.text2, modifier = Modifier.padding(bottom = 1.dp))
            }
        }
        val frac = (s.activeMin.toFloat() / s.activeGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
        val goalFrac = if (s.activeMin > s.activeGoal) s.activeGoal.toFloat() / s.activeMin else 1f
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(12.dp)) {
            val off = LocalAnimationsOff.current
            val grown by animateFloatAsState(frac, tween(if (off) 0 else 800), label = "active")
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(c.track)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(grown).background(c.walk.fill))
            }
            Box(Modifier.offset(x = maxWidth * goalFrac - 2.dp, y = (-4).dp).width2().height(20.dp).clip(RoundedCornerShape(1.dp)).background(c.text1))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.strength_days), style = EbType.axis.copy(fontSize = 13.sp), color = c.text2, modifier = Modifier.weight(1f))
            repeat(2) { i ->
                val on = i < s.strengthDays
                Box(Modifier.size(22.dp).clip(CircleShape).background(if (on) c.walk.fill else Color.Transparent).then(if (on) Modifier else Modifier.border(1.5.dp, c.outline, CircleShape)))
            }
            Text("${s.strengthDays} of 2", style = EbType.axis.copy(fontSize = 13.sp), color = c.text1, fontWeight = FontWeight.SemiBold)
        }
        Text(s.hint, style = EbType.body, color = c.text1)
        Text(stringResource(R.string.targets_from_the_who_guidelines_for_adults), style = EbType.chartLabel.copy(fontWeight = FontWeight.Normal), color = c.text3)
    }
}

private fun Modifier.width2(): Modifier = this.then(Modifier.size(2.dp, 20.dp))

@Composable
private fun PointsCard(s: YourWeekUi) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    val total = s.dayPts.sumOf { it ?: 0 }
    val budgetTop = PTS_H - PTS_H * (s.budget.toFloat() / MAX_PTS)
    val desc = "Points each day against a budget of ${s.budget}: " + s.dayPts.mapIndexed { i, v -> "${DAYS[i]} ${v ?: 0}" }.joinToString(", ") + "."
    Column(Modifier.fillMaxWidth().clip(shape).background(c.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.points), style = EbType.button.copy(fontSize = 15.sp), color = c.text1)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(thousands(total), style = EbType.stepTitle, color = c.text1)
                Text(stringResource(R.string.this_week), style = EbType.axis.copy(fontSize = 13.sp), color = c.text2, modifier = Modifier.padding(bottom = 1.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(70.dp).padding(top = 0.dp).semantics { contentDescription = desc }) {
            Row(Modifier.fillMaxWidth().height(PTS_H), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                s.dayPts.forEachIndexed { i, v ->
                    val p = v ?: 0
                    val h = (PTS_H * (p.toFloat() / MAX_PTS)).coerceAtLeast(3.dp)
                    val bg = when { p > s.budget -> c.caffeine.fill; p == 0 -> c.track; else -> c.text3 }
                    Box(
                        Modifier.weight(1f).height(h)
                            .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp)).background(bg).growFromBaseline(i),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().offset(y = budgetTop).height(1.5.dp).dashedTop(c.text1))
            Text(
                "Budget ${s.budget}", style = EbType.chartLabel.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = c.text1, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.TopStart).offset(y = budgetTop - 15.dp).background(c.card).padding(end = 5.dp),
            )
            Row(Modifier.fillMaxWidth().align(Alignment.BottomStart), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DAYS.forEach { Text(it, style = EbType.axis.copy(fontSize = 11.sp), color = c.text2, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
            }
        }
        Text(s.pointsLine, style = EbType.body, color = c.text1)
    }
}

@Composable
private fun NumbersCard(rows: List<Pair<String, String>>, open: Boolean, onToggle: () -> Unit) {
    val c = ElioTheme.colors
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(if (LocalAnimationsOff.current) 0 else 300), label = "chev")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide the numbers" else "Show the numbers", onClick = onToggle)
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.the_numbers_behind_it), style = EbType.button.copy(fontSize = 15.sp), color = c.text1, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = c.text2, modifier = Modifier.size(20.dp).rotate(turn))
        }
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                rows.forEach { (l, v) ->
                    Row(Modifier.fillMaxWidth().drawBehind { drawLine(c.divider, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(l, style = EbType.body, color = c.text2, modifier = Modifier.weight(1f))
                        Text(v, style = EbType.body, color = c.text1, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
