package io.github.srejitk.elio.ui.screens.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.ListCard
import io.github.srejitk.elio.ui.components.ListRow
import io.github.srejitk.elio.ui.components.Scene
import io.github.srejitk.elio.ui.components.SceneSkeleton
import io.github.srejitk.elio.ui.components.SecondaryPill
import io.github.srejitk.elio.ui.components.Skeleton
import io.github.srejitk.elio.ui.components.StateEmpty
import io.github.srejitk.elio.ui.components.SubHeader
import io.github.srejitk.elio.ui.components.growFromBaseline
import io.github.srejitk.elio.ui.components.selectedRing
import io.github.srejitk.elio.ui.screens.detail.SleepCardSm
import io.github.srejitk.elio.ui.screens.detail.centeredAt
import io.github.srejitk.elio.ui.state.NightBar
import io.github.srejitk.elio.ui.state.SleepState
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format

/**
 * Marks the Sleep screen shell reads that [SleepState] now carries itself. Every field is a "HH:mm"
 * clock string; null/empty = not shown. An explicit value here wins over the state.
 */
data class SleepSceneUi(
    val target: String? = null, val windDown: String? = null, val wake: String? = null,
    val asleepLabel: String = "", val prior: List<Pair<String, String>> = emptyList(),
)

/** The hour on a 22:00-based axis ("00:30" is 2.5), null when [hhmm] is not a clock time. */
private fun hoursAfter22(hhmm: String?): Float? {
    val p = hhmm?.split(":") ?: return null
    val h = p.getOrNull(0)?.toIntOrNull() ?: return null
    val m = p.getOrNull(1)?.toIntOrNull() ?: return null
    return ((h + 24 - 22) % 24) + m / 60f
}

/** Sleep page: header, then the detail body (the hero and metric chips arrive with the Details navigation, T54). */
@Composable
fun SleepScreen(
    state: SleepState, onBack: () -> Unit, onStages: () -> Unit, onRegularity: () -> Unit, onRemind: () -> Unit,
    loading: Boolean = false, error: Boolean = false, onRetry: () -> Unit = {},
    reminderOn: Boolean = false, scene: SleepSceneUi = SleepSceneUi(),
) {
    val c = ElioTheme.colors
    val marks = if (scene != SleepSceneUi()) state.copy(target = scene.target, windDown = scene.windDown, wake = scene.wake, asleepLabel = scene.asleepLabel, prior = scene.prior) else state
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        SubHeader(stringResource(R.string.sleep), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when {
                error -> Scene(300.dp) {
                    StateEmpty(stringResource(R.string.couldnt_reach_health_connect), stringResource(R.string.last_nights_sleep_hasnt_synced_yet), stringResource(R.string.try_again), onRetry)
                }
                loading -> {
                    SceneSkeleton(216.dp)
                    Column(Modifier.padding(horizontal = 20.dp).padding(top = 20.dp).testTag("sleep-loading"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Skeleton(28.dp); Skeleton(18.dp); Skeleton(130.dp, 28.dp); Skeleton(110.dp, 28.dp)
                    }
                }
                else -> {
                    Text(state.hero?.let { "${it.title1} ${it.title2}" } ?: state.directive, style = EbType.title, color = c.text1,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp))
                    SleepDetailBody(marks, onRemind, reminderOn)
                    ListCard(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
                        ListRow(stringResource(R.string.regularity), sub = state.regularityLine.ifEmpty { "How steady your bedtime is" }, chevron = true, onClick = onRegularity)
                        ListRow(stringResource(R.string.sleep_stages), sub = state.stagesSub, chevron = true, onClick = onStages)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

private const val MAX_MIN = 540f
private val CHART_H = 110.dp

/** Everything below the hero on Sleep: last nights, tonight, debt, numbers. */
@Composable
fun SleepDetailBody(state: SleepState, onRemind: () -> Unit, reminderOn: Boolean = false) {
    val c = ElioTheme.colors
    var sel by rememberSaveable { mutableStateOf<Int?>(null) }
    val picked = sel?.takeIf { it in state.nights.indices }
    Column {
        if (state.nights.isNotEmpty()) NightsCard(state, picked) { sel = if (sel == it) null else it }
        TonightCard(state, onRemind, reminderOn || state.reminderOn)
        DebtCard(state)
        NumbersCard(state)
        Text(
            stringResource(R.string.debt_counts_the_last_14_nights_recent),
            style = EbType.label.copy(lineHeight = 17.sp), color = c.text3, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
        )
    }
}

@Composable
private fun NightsCard(state: SleepState, picked: Int?, onPick: (Int) -> Unit) {
    val c = ElioTheme.colors
    val nights = state.nights
    val need = nights.last().needMin
    val reading = picked?.let { i -> nights[i].detail.ifEmpty { "${nights[i].dayLabel} \u00b7 " + if (nights[i].hasData) "${Format.duration(nights[i].asleepMin + nights[i].napMin)} asleep." else "nothing recorded" } }
        ?: state.avgLine.takeIf { it.isNotEmpty() }?.let { "$it." } ?: ""
    SleepCardSm(16.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text("Last ${nights.size} nights", style = EbType.cardTitle, color = c.text1)
            Text(stringResource(R.string.tap_a_night), style = EbType.axis, color = c.text3)
        }
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(128.dp)) {
            // 3h / 6h / 9h gridlines with their labels
            listOf(3, 6, 9).forEach { h ->
                val y = CHART_H * (1f - h * 60 / MAX_MIN)
                Box(Modifier.fillMaxWidth().offset(y = y).height(1.dp).background(c.grid))
                Text("${h}h", style = EbType.chartLabel.copy(fontWeight = FontWeight.Normal), color = c.text3, modifier = Modifier.offset(y = y - 7.dp))
            }
            Row(Modifier.padding(start = 18.dp).fillMaxWidth().height(CHART_H), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                nights.forEachIndexed { i, n ->
                    val total = n.asleepMin + n.napMin
                    val on = picked == i
                    Box(
                        Modifier.weight(1f).fillMaxHeight().alpha(if (picked == null || on) 1f else 0.4f)
                            .semantics(mergeDescendants = true) { contentDescription = n.detail.ifEmpty { n.dayLabel }; selected = on }
                            .testTag("night-$i").clickable(role = Role.Button) { onPick(i) },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        val h = if (!n.hasData) 3.dp else CHART_H * (total / MAX_MIN).coerceIn(0f, 1f)
                        Box(
                            Modifier.fillMaxWidth().height(h).growFromBaseline(i).selectedRing(on, c.text1, 5.dp)
                                .clip(RoundedCornerShape(5.dp, 5.dp, 2.dp, 2.dp))
                                .background(if (!n.hasData) c.track else if (total >= n.needMin) c.sleep.ink else c.sleepLight),
                        )
                    }
                }
            }
            // dashed need line and its chip
            val needY = CHART_H * (1f - need / MAX_MIN)
            Canvas(Modifier.padding(start = 18.dp).fillMaxWidth().offset(y = needY).height(2.dp)) {
                drawLine(c.sleep.ink, Offset(0f, 1.dp.toPx()), Offset(size.width, 1.dp.toPx()), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
            }
            Text("Need ${Format.duration(need)}", style = EbType.chartLabel.copy(fontWeight = FontWeight.Bold), color = c.sleep.ink,
                modifier = Modifier.align(Alignment.TopEnd).offset(y = needY - 15.dp).background(c.card).padding(start = 5.dp))
            Row(Modifier.padding(start = 18.dp).fillMaxWidth().align(Alignment.BottomStart).height(14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                nights.forEachIndexed { i, n ->
                    val last = i == nights.lastIndex
                    Text(n.dayLabel.take(1), Modifier.weight(1f), style = EbType.chartLabel.copy(fontWeight = if (last) FontWeight.Bold else FontWeight.Normal),
                        color = if (last) c.text1 else c.text3, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
        Text(reading, style = EbType.body, color = c.text1, modifier = Modifier.padding(top = 10.dp).testTag("sleep-reading"), minLines = 2)
    }
}

@Composable
private fun TonightCard(state: SleepState, onRemind: () -> Unit, reminderOn: Boolean) {
    val c = ElioTheme.colors
    val bedH = hoursAfter22(state.bedtime)
    val wakeH = hoursAfter22(state.wake)
    SleepCardSm(16.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.tonight), style = EbType.cardTitle, color = c.text1)
            if (state.asleepLabel.isNotEmpty()) Text(state.asleepLabel, style = EbType.headerDetail, color = c.text2)
        }
        if (bedH != null) {
            // the track runs from 45 min before bed to 40 min after wake, as the board draws 22:45 to 07:30
            val t0 = bedH - 0.75f; val t1 = (wakeH ?: (bedH + 7f)) + 0.67f
            fun at(h: Float) = ((h - t0) / (t1 - t0)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 62.dp).semantics { contentDescription = "Tonight: lights out at ${state.bedtime}" + (state.wake?.let { ", up at $it" } ?: "") }) {
                Box(Modifier.fillMaxWidth().padding(top = 22.dp).height(14.dp).clip(RoundedCornerShape(7.dp)).background(c.sunk))
                if (wakeH != null && wakeH > bedH) {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 22.dp).height(14.dp)) {
                        Box(Modifier.offset(x = maxWidth * at(bedH)).width(maxWidth * (at(wakeH) - at(bedH))).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(c.sleep.ink))
                    }
                }
                Box(Modifier.fillMaxWidth().padding(top = 42.dp)) {
                    Mark(state.bedtime, "Bed by", at(bedH))
                    if (wakeH != null && state.wake != null) Mark(state.wake, "Up", at(wakeH))
                }
            }
        }
        state.breakdown.forEach { (k, v) ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(k, style = EbType.body, color = c.text2)
                Text(v, style = EbType.body.copy(fontWeight = FontWeight.Medium), color = c.text1)
            }
        }
        if (state.bedtimeNote.isNotEmpty()) Text(state.bedtimeNote, style = EbType.body, color = c.text1, modifier = Modifier.padding(top = 4.dp))
        val ring = state.windDown
        if (reminderOn) SecondaryPill("Reminder on" + (ring?.let { " \u00b7 $it" } ?: ""), Glyphs.check, onRemind, Modifier.fillMaxWidth().padding(top = 12.dp))
        else ActionPill(if (ring != null) "Remind me at $ring" else "Remind me to wind down", null, onRemind, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

@Composable
private fun Mark(time: String, label: String, frac: Float) {
    val c = ElioTheme.colors
    Column(Modifier.centeredAt(frac), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(time, style = EbType.chartLabel.copy(fontWeight = FontWeight.SemiBold), color = c.text1, maxLines = 1)
        Text(label, style = EbType.chartLabel.copy(fontWeight = FontWeight.Normal), color = c.text3, maxLines = 1)
    }
}

@Composable
private fun DebtCard(state: SleepState) {
    val c = ElioTheme.colors
    val rows = buildList {
        if (state.debtTrend.isNotEmpty()) add(state.debtTrend to !state.debtTrend.startsWith("Debt up"))
        state.bedTrend.forEach { add(it to (it.contains("earlier") || it.contains("before") || it.contains("same"))) }
    }
    SleepCardSm(16.dp) {
        Text(state.debtLine, style = EbType.cardTitle, color = c.text1)
        if (state.debtDetail.isNotEmpty()) Text(state.debtDetail, style = EbType.body, color = c.text2Strong, modifier = Modifier.padding(top = 8.dp).testTag("debt-detail"))
        rows.forEach { (text, ok) ->
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(1.dp).background(c.divider))
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val tint = if (ok) c.okTint else c.caffeine.tint
                val ink = if (ok) c.okInk else c.caffeine.ink
                Canvas(Modifier.size(22.dp).clip(CircleShape).background(tint)) {
                    // arrow up for good news, turned over for a step back
                    val s = size.width / 24f; val flip = if (ok) 1f else -1f
                    fun p(x: Float, y: Float) = Offset(size.width / 2f + (x - 12f) * s * flip, size.height / 2f + (y - 12f) * s * flip)
                    val w = 1.6.dp.toPx()
                    drawLine(ink, p(12f, 17f), p(12f, 6f), w, StrokeCap.Round)
                    drawLine(ink, p(7f, 11f), p(12f, 6f), w, StrokeCap.Round)
                    drawLine(ink, p(17f, 11f), p(12f, 6f), w, StrokeCap.Round)
                }
                Text(text, style = EbType.body, color = c.text1, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun NumbersCard(state: SleepState) {
    val c = ElioTheme.colors
    val have = state.nights.takeLast(7).filter { it.hasData }
    val parts = state.typicalLine.split(" \u00b7 ")
    val rows = buildList {
        if (have.isNotEmpty()) add("Last 7 nights" to "${Format.duration(have.sumOf { it.asleepMin + it.napMin } / have.size)} avg")
        parts.firstOrNull { it.startsWith("Usually in bed ") }?.let { add("Usually in bed" to it.removePrefix("Usually in bed ")) }
        parts.firstOrNull { it.startsWith("up ") }?.let { add("Usually up" to it.removePrefix("up ")) }
        add("Naps" to if (state.naps.isEmpty()) "None this week" else "${state.naps.size} this week")
    }
    SleepCardSm(16.dp) {
        rows.forEachIndexed { i, (k, v) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(k, style = EbType.body, color = c.text2)
                Text(v, style = EbType.body.copy(fontWeight = FontWeight.Medium), color = c.text1)
            }
        }
    }
}

object SleepStates {
    val scene = SleepSceneUi(target = "23:15", windDown = "22:45", wake = "06:50", asleepLabel = "7h 05 asleep \u00b7 up 06:50")
    val state = SleepSamples.mon14
}

@Preview(showBackground = true, heightDp = 844) @Composable private fun SleepLight() = ElioTheme(false) { SleepScreen(SleepStates.state, {}, {}, {}, {}, scene = SleepStates.scene) }

@Preview(showBackground = true, heightDp = 844, backgroundColor = 0xFF151411) @Composable private fun SleepDark() = ElioTheme(true) { SleepScreen(SleepStates.state, {}, {}, {}, {}, scene = SleepStates.scene) }
