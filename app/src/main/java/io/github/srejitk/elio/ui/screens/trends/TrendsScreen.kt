package io.github.srejitk.elio.ui.screens.trends

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.ChartFrame
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.Eyebrow
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.growFromBaseline
import io.github.srejitk.elio.ui.components.selectedRing
import io.github.srejitk.elio.ui.state.TrendsUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

private fun dur(m: Int) = "${m / 60}h${(m % 60).toString().padStart(2, '0')}"
private fun clock(minAfter22: Int): String { val t = (22 * 60 + minAfter22) % (24 * 60); return "%02d:%02d".format(t / 60, t % 60) }

private fun Modifier.tap(onClick: () -> Unit, label: String): Modifier = composed {
    clickable(remember { MutableInteractionSource() }, null, onClickLabel = label, role = Role.Button, onClick = onClick)
}

/** All charts, one tap under the overview: sleep, bedtime and points charts, HRV and active-minute tiles, and a link to the details. */
@Composable
fun TrendsScreen(state: TrendsUi, onBack: () -> Unit, onReview: () -> Unit, onSleep: () -> Unit, onDay: (LocalDate) -> Unit, onDetails: () -> Unit) {
    var sleepSel by remember { mutableStateOf<Int?>(null) }
    var bedSel by remember { mutableStateOf<Int?>(null) }
    var ptsSel by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize().background(ElioTheme.colors.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.all_charts), HeaderLead.BACK, onBack, detail = state.range, leadLabel = stringResource(R.string.back))
        TrendsContent(state, sleepSel, { sleepSel = if (sleepSel == it) null else it }, bedSel, { bedSel = if (bedSel == it) null else it },
            ptsSel, { ptsSel = if (ptsSel == it) null else it }, onReview, onSleep, onDay, onDetails)
    }
}

@Composable
internal fun TrendsContent(
    state: TrendsUi,
    sleepSel: Int?, onSleepSel: (Int) -> Unit,
    bedSel: Int?, onBedSel: (Int) -> Unit,
    ptsSel: Int?, onPtsSel: (Int) -> Unit,
    onReview: () -> Unit, onSleep: () -> Unit, onDay: (LocalDate) -> Unit, onDetails: () -> Unit,
) {
    val c = ElioTheme.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.reviewTitle != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.sleep.tint).tap(onReview, "Open your week")
                    .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    state.reviewEyebrow?.let { Text(it, style = EbType.axis.copy(fontSize = 13.sp), color = c.sleep.ink, fontWeight = FontWeight.SemiBold) }
                    Text(state.reviewTitle, style = EbType.guidance, color = c.text1)
                }
                Text("›", style = EbType.stepTitle, color = c.text1)
            }
        }
        SleepCard(state, sleepSel, onSleepSel, onSleep)
        if (state.bedtimes.isNotEmpty()) BedtimeCard(state, bedSel, onBedSel)
        PointsCard(state, ptsSel, onPtsSel, onDay)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HrvTile(state, Modifier.weight(1f))
            ActiveTile(state, Modifier.weight(1f))
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(c.card).border(1.dp, c.ring, RoundedCornerShape(28.dp))
                .tap(onDetails, "Open details").padding(start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.sleep_stages_hrv_and_more), style = EbType.button, color = c.text1, modifier = Modifier.weight(1f))
            Text("›", style = EbType.stepTitle, color = c.text1)
        }
    }
}

private val PLOT = 126.dp
private val BARS_TOP = 16.dp
private val BARS_H = 94.dp
private const val MAX_MIN = 540

@Composable
private fun SleepCard(state: TrendsUi, sel: Int?, onSel: (Int) -> Unit, onSleep: () -> Unit) {
    val c = ElioTheme.colors
    val hint = sel?.let { i -> state.nights.getOrNull(i)?.let { "${it.label} · ${it.min?.let(::dur) ?: "not recorded"}" } } ?: state.sleepRight
    fun yOf(m: Int): Dp = BARS_TOP + BARS_H - BARS_H * (m.toFloat() / MAX_MIN)
    ChartFrame("Sleep", state.sleepLine, Modifier.tap(onSleep, "Open sleep"), hint = hint) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.width(30.dp).height(PLOT)) {
                listOf(180, 360, 540).forEach { m ->
                    Text("${m / 60}h", style = EbType.chartLabel, color = c.text3, maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.TopEnd).offset(y = yOf(m) - 7.dp))
                }
            }
            Box(Modifier.weight(1f).height(PLOT)) {
                listOf(180, 360, 540).forEach { m -> Box(Modifier.fillMaxWidth().offset(y = yOf(m)).height(1.dp).background(c.grid)) }
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.nights.forEachIndexed { i, n ->
                        Box(Modifier.weight(1f).fillMaxHeight().tap({ onSel(i) }, "Show ${n.label}")) {
                            n.min?.let { m ->
                                val ink = if (n.met) c.sleep.tint else c.sleepShortValueInk
                                Box(
                                    Modifier.align(Alignment.BottomCenter).padding(bottom = BARS_TOP).fillMaxWidth().height(BARS_H * (m.toFloat() / MAX_MIN))
                                        .selectedRing(sel == i, c.sleep.ink, 6.dp)
                                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                        .background(if (n.met) c.sleep.fill else c.sleepLight)
                                        .growFromBaseline(i, play = false),
                                ) {
                                    Text(dur(m), style = EbType.chartLabel.copy(fontSize = 10.sp), color = ink, maxLines = 1, softWrap = false,
                                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 5.dp))
                                }
                            }
                            Text(n.label, style = EbType.axis.copy(fontSize = 11.sp), color = if (n.today) c.text1 else c.text2,
                                fontWeight = if (n.today) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().offset(y = yOf(state.needMin)).height(1.5.dp).dashed(c.sleep.ink))
                Text(stringResource(R.string.need), style = EbType.chartLabel.copy(fontSize = 10.sp), color = c.sleep.ink, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = yOf(state.needMin) - 15.dp).background(c.card, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))
            }
        }
    }
}

private fun Modifier.dashed(color: Color): Modifier = drawBehind {
    drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
}

@Composable
private fun BedtimeCard(state: TrendsUi, sel: Int?, onSel: (Int) -> Unit) {
    val c = ElioTheme.colors
    val hint = sel?.let { i -> state.bedtimes.getOrNull(i)?.let { "${it.label} · ${it.minAfter22?.let(::clock) ?: "not recorded"}" } }
    ChartFrame("Bedtime", state.bedLine, hint = hint ?: "aim 23:30") {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            state.focusTitle?.let {
                Eyebrow(stringResource(R.string.this_weeks_focus), c.text2)
                Text(it, style = EbType.stepTitle.copy(fontSize = 18.sp, lineHeight = 24.sp), color = c.text1, modifier = Modifier.padding(bottom = 6.dp))
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val plotW = maxWidth - 28.dp
                Column(Modifier.fillMaxWidth().padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.bedtimes.forEachIndexed { i, b ->
                        Row(Modifier.fillMaxWidth().height(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(b.label, style = EbType.axis.copy(fontSize = 11.sp), color = c.text2, modifier = Modifier.width(28.dp))
                            Box(Modifier.weight(1f).height(16.dp).tap({ onSel(i) }, "Show ${b.label}")) {
                                Box(Modifier.fillMaxWidth().offset(y = 7.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(c.sunk))
                                b.minAfter22?.let { m ->
                                    Box(
                                        Modifier.offset(x = plotW * (m / 180f) - 6.dp, y = 2.dp).size(12.dp)
                                            .selectedRing(sel == i, c.sleep.ink, 6.dp)
                                            .clip(CircleShape).background(if (b.onTarget) c.sleep.ink else c.offTargetDot),
                                    )
                                }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(start = 28.dp).height(14.dp)) {
                        listOf("22:00" to 0f, "23:00" to 1 / 3f, "00:00" to 2 / 3f, "01:00" to 1f).forEach { (t, f) ->
                            val shift = when (f) { 0f -> 0.dp; 1f -> -30.dp; else -> -15.dp }
                            Text(t, style = EbType.chartLabel.copy(fontSize = 10.sp), color = c.text3, maxLines = 1, softWrap = false, modifier = Modifier.offset(x = plotW * f + shift))
                        }
                    }
                }
                Box(Modifier.matchParentSize().padding(start = 28.dp)) {
                    Text(stringResource(R.string.aim_23_30), style = EbType.chartLabel.copy(fontSize = 10.sp), color = c.sleep.ink, maxLines = 1, softWrap = false,
                        modifier = Modifier.offset(x = plotW * 0.5f - 26.dp))
                    Box(Modifier.offset(x = plotW * 0.5f, y = 14.dp).width(1.5.dp).height((7 * 16 + 6 * 4 + 4).dp).drawBehind {
                        drawLine(c.sleep.ink, Offset(0f, 0f), Offset(0f, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                    })
                }
            }
        }
    }
}

private const val MAX_PTS = 1200
private val LOAD_H = 86.dp

private fun Modifier.hatched(shape: Shape, line: Color, stripe: Color): Modifier =
    clip(shape).drawBehind {
        val step = 6.dp.toPx()
        var x = -size.height
        while (x < size.width) { drawLine(stripe, Offset(x, size.height), Offset(x + size.height, 0f), 1.5.dp.toPx()); x += step }
    }.border(BorderStroke(1.5.dp, line), shape)

@Composable
private fun PointsCard(state: TrendsUi, sel: Int?, onSel: (Int) -> Unit, onDay: (LocalDate) -> Unit) {
    val c = ElioTheme.colors
    val hint = sel?.let { i -> state.days.getOrNull(i)?.let { "${it.label} · ${it.pts ?: 0} pts" } } ?: "budget ${state.budget}"
    val bar = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
    val budgetTop = LOAD_H - LOAD_H * (state.budget.toFloat() / MAX_PTS)
    ChartFrame("Points per day", state.pointsLine, hint = hint) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(104.dp)) {
                Row(Modifier.fillMaxWidth().height(LOAD_H + 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.days.forEachIndexed { i, d ->
                        Box(Modifier.weight(1f).fillMaxHeight().tap({ onSel(i) }, "Show ${d.label}")) {
                            d.pts?.let { p ->
                                val h = LOAD_H * (min(p, MAX_PTS).toFloat() / MAX_PTS)
                                val m = Modifier.align(Alignment.TopCenter).offset(y = LOAD_H - h).fillMaxWidth().height(h).selectedRing(sel == i, c.text1, 6.dp)
                                when {
                                    d.today -> Box(m.hatched(bar, c.text3, c.hatch))
                                    else -> Box(m.clip(bar).background(if (d.over) c.caffeine.fill else c.text3).growFromBaseline(i, play = false))
                                }
                            }
                            Text(d.label, style = EbType.axis.copy(fontSize = 11.sp), color = if (d.today) c.text1 else c.text2,
                                fontWeight = if (d.today) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().offset(y = budgetTop).height(1.5.dp).dashed(c.text1))
                Text("${state.budget}", style = EbType.chartLabel.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = c.text1,
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = budgetTop - 15.dp).background(c.card, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))
            }
            if (state.bigDay != null && state.bigDayLabel != null) {
                Row(Modifier.heightIn(min = 40.dp).tap({ onDay(state.bigDay) }, "Open ${state.bigDayLabel}"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Open ${state.bigDayLabel}", style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
                    Text("›", style = EbType.caption, color = c.text1)
                }
            }
        }
    }
}

@Composable
private fun HrvTile(state: TrendsUi, modifier: Modifier) {
    val c = ElioTheme.colors
    val last = state.hrv.lastOrNull { it != null }
    val lo = state.hrvLow; val hi = state.hrvHigh
    fun y(v: Int): Dp = 54.dp * ((v - 45) / 25f).coerceIn(0f, 1f)
    SecondaryCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.hrv), style = EbType.eyebrow, color = c.meditation.ink)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(last?.toString() ?: "–", style = EbType.cardFigure, color = c.text1)
                Text(stringResource(R.string.ms), style = EbType.axis.copy(fontSize = 13.sp), color = c.text2, modifier = Modifier.padding(bottom = 2.dp))
            }
            BoxWithConstraints(Modifier.fillMaxWidth().height(54.dp)) {
                if (lo != null && hi != null) Box(Modifier.fillMaxWidth().offset(y = 54.dp - y(hi)).height(y(hi) - y(lo)).clip(RoundedCornerShape(4.dp)).background(c.meditation.tint))
                val n = state.hrv.size
                val lastIdx = state.hrv.indexOfLast { it != null }
                state.hrv.forEachIndexed { i, v ->
                    if (v != null) Box(
                        Modifier.offset(x = maxWidth * ((i + 0.5f) / n) - 4.dp, y = 54.dp - y(v) - 4.dp).size(8.dp).clip(CircleShape)
                            .background(when { lo != null && v < lo -> c.offTargetDot; i == lastIdx -> c.meditation.ink; else -> c.text3 }),
                    )
                }
            }
            Text(if (lo != null && hi != null) "Shaded: your usual $lo–$hi. Below it after short nights." else "Needs a few more nights.", style = EbType.axis, color = c.text2)
        }
    }
}

@Composable
private fun ActiveTile(state: TrendsUi, modifier: Modifier) {
    val c = ElioTheme.colors
    val a = state.activeMin
    SecondaryCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.active_minutes), style = EbType.eyebrow, color = c.walk.ink)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(a?.toString() ?: "–", style = EbType.cardFigure, color = c.text1)
                Text(" of ${state.activeGoal}", style = EbType.axis.copy(fontSize = 13.sp), color = c.text2, modifier = Modifier.padding(bottom = 2.dp))
            }
            BoxWithConstraints(Modifier.fillMaxWidth().height(54.dp)) {
                val top = max(a ?: 0, state.activeGoal).coerceAtLeast(1)
                Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.sunk)) {
                    Box(Modifier.fillMaxWidth(((a ?: 0).toFloat() / top).coerceIn(0f, 1f)).fillMaxHeight().background(c.walk.fill))
                }
                val gx = maxWidth * (state.activeGoal.toFloat() / top)
                Box(Modifier.align(Alignment.CenterStart).offset(x = gx - 1.dp, y = 0.dp).width(2.dp).height(18.dp).clip(RoundedCornerShape(1.dp)).background(c.text1))
                Text(stringResource(R.string.goal), style = EbType.chartLabel.copy(fontSize = 10.sp), color = c.text1, maxLines = 1, softWrap = false,
                    modifier = Modifier.align(Alignment.CenterStart).offset(x = (gx - 14.dp).coerceAtLeast(0.dp), y = 18.dp))
            }
            Text(if (a != null && a >= state.activeGoal) "Goal reached. The rest is a bonus." else "Short of your ${state.activeGoal}-minute goal so far.", style = EbType.axis, color = c.text2)
        }
    }
}
