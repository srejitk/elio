package io.github.srejitk.elio.ui.screens.energy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.WindowKind
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.BottomBar
import io.github.srejitk.elio.ui.components.ElioSnackbar
import io.github.srejitk.elio.ui.components.FlatCard
import io.github.srejitk.elio.ui.components.ForecastChip
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.HeroCard
import io.github.srejitk.elio.ui.components.ListCard
import io.github.srejitk.elio.ui.components.LocalFeedback
import io.github.srejitk.elio.ui.components.OutlinePillSmall
import io.github.srejitk.elio.ui.components.Scene
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.SubHeader
import io.github.srejitk.elio.ui.components.baselineSpan
import io.github.srejitk.elio.ui.components.curveYAt
import io.github.srejitk.elio.ui.state.CaffeinePoint
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.DipOption
import io.github.srejitk.elio.ui.state.EnergyState
import io.github.srejitk.elio.ui.state.FeltHistoryUi
import io.github.srejitk.elio.ui.state.LoggedDoseUi
import io.github.srejitk.elio.ui.state.WindowUi
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

@Composable
fun EnergyScreen(
    state: EnergyState,
    onBack: () -> Unit,
    onLogCoffee: () -> Unit,
    onDip: (String) -> Unit,
    onCheckIn: (Int) -> Unit,
    /** Called with the selected dip option id ("nap" or "walk"), or null when there is no dip. */
    onPrimary: (String?) -> Unit,
    /** Called when a row of "Logged today" is deleted; the caller removes it and offers Undo. */
    onDeleteDose: (LoggedDoseUi) -> Unit = {},
    /** Legacy (no hero) only: the verdict under the scene; drawn only when not empty. */
    headline: String = state.headline,
    headSub: String = state.headSub,
    /** Legacy (no hero) only: the caffeine curve with one more 65 mg coffee now, dashed; empty draws none. */
    ghost: List<CaffeinePoint> = state.ghost,
    /** Legacy (no hero) only: the sleep-safe level in mg; null draws no line. */
    safeMg: Float? = state.safeMg,
    /** Toast such as "Flat white logged · 16:25"; null hides it. */
    snackbar: String? = null,
    onUndo: () -> Unit = {},
) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        SubHeader(stringResource(R.string.energy_and_caffeine), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.syncedLine.isNotEmpty()) Text(state.syncedLine, style = EbType.caption, color = c.text2, modifier = Modifier.padding(horizontal = 20.dp))
            val hero = state.hero
            if (hero != null) {
                Box(Modifier.padding(horizontal = 20.dp)) { EnergyHero(hero) }
            } else {
                Scene(266.dp) {
                    CaffeineScene(state, ghost, safeMg)
                    ForecastChip(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 15.dp))
                }
                if (headline.isNotEmpty()) Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(headline, style = EbType.title, color = c.text1)
                    if (headSub.isNotEmpty()) Text(headSub, style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 6.dp))
                }
            }
            EnergyDetailBody(state, onDip, onPrimary, onLogCoffee, onDeleteDose, onCheckIn)
            Box(Modifier.height(16.dp))
        }
        if (snackbar != null) ElioSnackbar(snackbar, stringResource(R.string.undo), onUndo, Modifier.padding(bottom = 4.dp))
    }
}

/** The hero of the Energy detail: caffeine at bed on the amber tint, then the two title lines. */
@Composable
private fun EnergyHero(h: DetailHeroUi) {
    val c = ElioTheme.colors
    val ink = c.caffeine.ink
    HeroCard(tint = c.caffeine.tint) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(h.eyebrow, style = EbType.eyebrow, color = ink, modifier = Modifier.weight(1f))
            Text(h.key, style = EbType.cardTitle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold), color = ink)
            if (h.unit != null) Text(h.unit, style = EbType.body.copy(fontSize = 13.sp), color = ink, modifier = Modifier.padding(start = 4.dp))
        }
        Text(h.title1, style = EbType.title.copy(fontSize = 27.sp, lineHeight = 32.sp), color = c.text1, modifier = Modifier.padding(top = 10.dp))
        Text(h.title2, style = EbType.title.copy(fontSize = 19.sp, lineHeight = 25.sp), color = ink, modifier = Modifier.padding(top = 4.dp))
        if (h.learning != null) Text(h.learning, style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 12.dp))
    }
}

/**
 * Everything on the Energy detail below the hero: today's curve ("Tap an hour"), the dip choice, how you usually feel,
 * the numbers, the check-in and the logged doses.
 */
@Composable
fun EnergyDetailBody(
    state: EnergyState,
    onDip: (String) -> Unit,
    onPrimary: (String?) -> Unit,
    onLogCoffee: () -> Unit,
    onDeleteDose: (LoggedDoseUi) -> Unit = {},
    onCheckIn: (Int) -> Unit = {},
) {
    val feedback = LocalFeedback.current
    var picked by remember(state.checkInRating) { mutableStateOf(state.checkInRating) }
    val initialDip = remember(state.dipOptions) { state.dipOptions.firstOrNull { it.selected }?.id ?: state.dipOptions.firstOrNull()?.id }
    // Picking an option only selects it; the button is the action and reads the selection.
    var selectedDip by remember(state.dipOptions) { mutableStateOf(initialDip) }
    var dipSet by remember(state.dipOptions) { mutableStateOf(false) }
    var hour by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TodayCard(state, hour) { hour = if (hour == it) null else it }
        if (state.dipOptions.isNotEmpty()) {
            val sel = state.dipOptions.firstOrNull { it.id == selectedDip }
            SecondaryCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.dipTitle, style = EbType.cardTitle, color = ElioTheme.colors.text1)
                    state.dipOptions.forEach { o -> DipRow(o, o.id == selectedDip) { selectedDip = o.id; dipSet = false; onDip(o.id) } }
                    if (!dipSet) {
                        ActionPill(dipCta(state, sel, initialDip), onClick = { dipSet = true; onPrimary(selectedDip) }, modifier = Modifier.padding(top = 4.dp))
                    } else if (sel != null) {
                        DipDone(dipDone(sel)) { dipSet = false }
                    }
                }
            }
        } else if (state.primaryLabel.isNotEmpty()) {
            ActionPill(state.primaryLabel, onClick = { onPrimary(null) })
        }
        state.felt?.let { FeltCard(it) }
        StatsCard(state)
        SecondaryCard {
            Text(stringResource(R.string.how_do_you_feel_right_now), style = EbType.cardTitle, color = ElioTheme.colors.text1)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                (1..5).forEach { n -> RatingCircle(n, n == picked) { picked = n; feedback.confirm(); onCheckIn(n) } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.flat), style = EbType.caption, color = ElioTheme.colors.text2); Text(stringResource(R.string.sharp), style = EbType.caption, color = ElioTheme.colors.text2)
            }
            if (state.checkInLine.isNotEmpty()) Text(state.checkInLine, style = EbType.body, color = ElioTheme.colors.text2, modifier = Modifier.padding(top = 12.dp))
        }
        SecondaryCard {
            val c = ElioTheme.colors
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.logged_today), style = EbType.cardTitle, color = c.text1, modifier = Modifier.weight(1f))
                OutlinePillSmall(stringResource(R.string.log_coffee), onLogCoffee)
            }
            if (state.loggedToday.isEmpty()) {
                Text(stringResource(R.string.nothing_logged_yet_tap_log_coffee_when), style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 8.dp))
            } else {
                state.loggedToday.forEach { d ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                    LoggedRow(d) { onDeleteDose(d) }
                }
            }
        }
    }
}

private const val DOT = " \u00b7 "

/** The button for the picked option: the plan's own label for its first pick, "Set 15:45 nap" for the other. */
private fun dipCta(state: EnergyState, sel: DipOption?, initial: String?): String {
    if (sel == null || sel.id == initial) return state.primaryLabel
    return "Set ${sel.subtitle.substringBefore(DOT)} ${if (sel.id == "nap") "nap" else "walk"}"
}

private fun addMinutes(hhmm: String, add: Int): String? {
    val m = Regex("(\\d{1,2}):(\\d{2})").matchEntire(hhmm.trim()) ?: return null
    val t = (m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt() + add) % 1440
    return "%02d:%02d".format(t / 60, t % 60)
}

private fun dipDone(o: DipOption): String {
    val time = o.subtitle.substringBefore(DOT)
    if (o.id == "nap") {
        val len = Regex("(\\d+)-min").find(o.title)?.groupValues?.get(1)?.toInt() ?: 20
        val wake = addMinutes(time, len)
        return "Set. Elio nudges you at $time" + (if (wake != null) ", and wakes you at $wake." else ".")
    }
    val pts = Regex("(\\d+) pts from reserve").find(o.subtitle)?.groupValues?.get(1)
    return "Set. Elio nudges you at $time." + (if (pts != null) " $pts pts come from your reserve." else "")
}

@Composable
private fun DipDone(text: String, onUndo: () -> Unit) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(c.dipBand)
            .padding(start = 14.dp, end = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text, style = EbType.body, color = c.caffeine.ink, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.undo), style = EbType.cardTitle.copy(fontSize = 13.sp), color = c.caffeine.ink)
        }
    }
}

/**
 * Greedy lane packing for label spans (left..right as a fraction of the chart width), in input order.
 * Each label takes the lowest lane whose last right edge plus [gap] fits before its start; else a new lane opens.
 */
internal fun labelLanes(spans: List<ClosedFloatingPointRange<Float>>, gap: Float): List<Int> {
    val lanes = IntArray(spans.size)
    val lastRight = mutableListOf<Float>()
    spans.indices.sortedBy { spans[it].start }.forEach { i ->
        val s = spans[i]
        val lane = lastRight.indexOfFirst { it + gap <= s.start }
        if (lane >= 0) {
            lanes[i] = lane
            lastRight[lane] = s.endInclusive
        } else {
            lanes[i] = lastRight.size
            lastRight.add(s.endInclusive)
        }
    }
    return lanes.toList()
}

/** Places each child at a fraction of the width, anchored by [anchors] (0 start, .5 centre, 1 end), at a top offset. */
@Composable
private fun PlacedLabels(height: Dp, fracs: List<Float>, anchors: List<Float>, tops: List<Dp>, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth().height(height)) { ms, cs ->
        val ps = ms.map { it.measure(cs.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)) }
        layout(cs.maxWidth, height.roundToPx()) {
            ps.forEachIndexed { i, p ->
                val x = (fracs[i] * cs.maxWidth - anchors[i] * p.width).toInt().coerceIn(0, (cs.maxWidth - p.width).coerceAtLeast(0))
                p.placeRelative(x, tops[i].roundToPx())
            }
        }
    }
}

private fun clock(min: Int): String {
    if (min == 1440) return "24:00"
    val m = ((min % 1440) + 1440) % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}

private fun feel(state: EnergyState, xm: Float): String {
    val w = state.strip.windows.firstOrNull { it.kind != WindowKind.WARMING_UP && xm >= it.startX && xm < it.endX }
    return when (w?.kind) {
        WindowKind.DIP -> "afternoon dip"
        WindowKind.SECOND_WIND -> "second wind"
        WindowKind.SHARP -> "sharp"
        WindowKind.WIND_DOWN -> "winding down"
        else -> { val l = curveYAt(state.strip.curve, xm) ?: 0f; if (l > .75f) "alert" else if (l > .45f) "steady" else "low" }
    }
}

/** What one hour column says: "15:00\u201316:00 \u00b7 afternoon dip. Caffeine about 36 mg by then." */
private fun hourRead(state: EnergyState, j: Int): String {
    val st = state.strip
    val h0 = st.startMin + j * 60
    val xm = (h0 + 30 - st.startMin) / st.spanMin.toFloat()
    val mg = Math.round(interp(state.caffeine, xm))
    val past = st.nowX == null || xm < st.nowX
    return "${clock(h0)}\u2013${clock(h0 + 60)} \u00b7 ${feel(state, xm)}. Caffeine about $mg mg" + if (past) "." else " by then."
}

private fun defaultRead(state: EnergyState): String {
    if (state.caffeine.all { it.mg <= 0f }) return "No caffeine logged today"
    val st = state.strip
    val bed = st.bedX?.let { b ->
        val left = Math.round(interp(state.caffeine, b))
        val safe = state.safeMg?.let { Math.round(it) }
        "About $left mg will be left at ${clock(Math.round(st.startMin + b * st.spanMin))}" +
            if (safe == null) "." else if (left <= safe) ", under the $safe mg that starts to cost sleep." else ", over the $safe mg that starts to cost sleep."
    }
    return listOfNotNull(state.coffeeLine.takeIf { it.isNotEmpty() }, bed).joinToString(" ")
}

@Composable
private fun TodayCard(state: EnergyState, hour: Int?, onHour: (Int) -> Unit) {
    val c = ElioTheme.colors
    val st = state.strip
    val wins = st.windows.filter { it.kind != WindowKind.WARMING_UP }.sortedBy { it.startX }
    val cols = (st.spanMin / 60).coerceAtLeast(1)
    val barCount = 72
    fun ink(k: WindowKind) = when (k) { WindowKind.DIP -> c.caffeine.ink; WindowKind.WIND_DOWN -> c.sleep.ink; else -> c.okInk }
    fun band(k: WindowKind) = when (k) { WindowKind.DIP -> c.dipBand; WindowKind.WIND_DOWN -> c.sleep.tint; else -> c.onTargetTint }
    SecondaryCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(stringResource(R.string.today), style = EbType.cardTitle, color = c.text1, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.tap_an_hour), style = EbType.chartLabel, color = c.text3)
            }
            // window names: measured spans are packed into lanes so close neighbours never overlap
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val tm = rememberTextMeasurer()
                val style = EbType.chartLabel
                val wPx = constraints.maxWidth.coerceAtLeast(1).toFloat()
                val gap = with(LocalDensity.current) { 6.dp.toPx() } / wPx
                val fracs = wins.map { w -> if (w.endX > .97f) 1f else ((w.startX + w.endX) / 2) }
                val anchors = wins.map { w -> if (w.endX > .97f) 1f else .5f }
                val spans = wins.mapIndexed { i, w ->
                    val lw = tm.measure(w.label, style, maxLines = 1, softWrap = false).size.width / wPx
                    if (w.endX > .97f) (1f - lw)..1f else (fracs[i] - lw / 2)..(fracs[i] + lw / 2)
                }
                val lanes = labelLanes(spans, gap)
                val laneCount = if (lanes.isEmpty()) 1 else lanes.max() + 1
                PlacedLabels(
                    18.dp + 16.dp * (laneCount - 1),
                    fracs,
                    anchors,
                    lanes.map { 16.dp * it },
                ) { wins.forEach { w -> Text(w.label, style = style, color = ink(w.kind), maxLines = 1, softWrap = false) } }
            }
            Box(Modifier.fillMaxWidth().height(90.dp)) {
                val nowX = st.nowX
                val pastBar = c.text2; val futureBar = c.text3.copy(alpha = .45f)
                Canvas(Modifier.matchParentSize()) {
                    val gap = 1.dp.toPx(); val w = size.width
                    wins.forEach { win ->
                        drawRoundRect(band(win.kind), Offset(win.startX * w, 0f), androidx.compose.ui.geometry.Size((win.endX - win.startX) * w, size.height), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                    }
                    val bw = (w - gap * (barCount - 1)) / barCount
                    for (i in 0 until barCount) {
                        val cx = (i + .5f) / barCount
                        val h = ((curveYAt(st.curve, cx) ?: 0f).coerceIn(0f, 1f) * 86.dp.toPx()).coerceAtLeast(2.dp.toPx())
                        val past = nowX != null && cx < nowX
                        val dip = wins.any { it.kind == WindowKind.DIP && cx >= it.startX && cx < it.endX }
                        val col = if (dip) (if (past) c.caffeineLine else c.dipFuture) else if (past) pastBar else futureBar
                        drawRoundRect(col, Offset(i * (bw + gap), size.height - h), androidx.compose.ui.geometry.Size(bw, h), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                    }
                    if (nowX != null) drawLine(c.text1, Offset(nowX * w, -4.dp.toPx()), Offset(nowX * w, size.height), 2.dp.toPx())
                    if (hour != null) {
                        val cw = w / cols
                        drawRoundRect(c.text1, Offset(hour * cw, 0f), androidx.compose.ui.geometry.Size(cw, size.height), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
                    }
                }
                Row(Modifier.matchParentSize()) {
                    for (j in 0 until cols) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight()
                                .selectable(hour == j, role = Role.Button, onClick = { onHour(j) })
                                .semantics { contentDescription = hourRead(state, j) },
                        )
                    }
                }
            }
            if (st.nowX != null) PlacedLabels(18.dp, listOf(st.nowX), listOf(.5f), listOf(0.dp)) {
                Text(stringResource(R.string.now), style = EbType.chartLabel.copy(fontWeight = FontWeight.Bold), color = c.base,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.text1).padding(horizontal = 6.dp, vertical = 1.dp))
            }
            val safe = state.safeMg
            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                val gap = 1.dp.toPx(); val bw = (size.width - gap * (barCount - 1)) / barCount
                for (i in 0 until barCount) {
                    val cx = (i + .5f) / barCount
                    val h = (interp(state.caffeine, cx) / 100f * 22.dp.toPx()).coerceIn(0f, size.height)
                    if (h <= 0f) continue
                    val past = st.nowX != null && cx < st.nowX
                    drawRect(if (past) c.caffeine.fill else c.caffeineMid, Offset(i * (bw + gap), size.height - h), androidx.compose.ui.geometry.Size(bw, h))
                }
                if (safe != null) {
                    val y = size.height - (safe / 100f * size.height).coerceIn(0f, size.height)
                    drawLine(c.caffeine.ink, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                }
            }
            Text(
                if (safe != null) "Caffeine in you \u00b7 dashed line ${Math.round(safe)} mg, sleep-safe at bed" else "Caffeine in you",
                style = EbType.chartLabel.copy(fontSize = 10.sp), color = c.caffeine.ink,
            )
            val ticks = (0..cols step 6).toList()
            PlacedLabels(14.dp, ticks.map { it / cols.toFloat() }, ticks.mapIndexed { i, _ -> if (i == 0) 0f else if (i == ticks.lastIndex) 1f else .5f }, ticks.map { 0.dp }) {
                ticks.forEach { t -> Text(clock(st.startMin + t * 60), style = EbType.chartLabel.copy(fontSize = 10.sp), color = c.text3, maxLines = 1, softWrap = false) }
            }
            Text(
                if (hour == null) defaultRead(state) else hourRead(state, hour), style = EbType.body, color = c.text1,
                modifier = Modifier.heightIn(min = 40.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** The numbers under the charts: when coffee stops fitting, and what is left at bed. */
@Composable
private fun StatsCard(state: EnergyState) {
    val c = ElioTheme.colors
    val st = state.strip
    val last = state.lastCallLabel.removePrefix("Last call").trim()
    val bed = st.bedX?.let { b ->
        val left = Math.round(interp(state.caffeine, b))
        val safe = state.safeMg?.let { Math.round(it) }
        "Caffeine at bed, ${clock(Math.round(st.startMin + b * st.spanMin))}" to ("$left mg" + if (safe != null) (if (left <= safe) " \u00b7 under $safe" else " \u00b7 over $safe") else "")
    }
    val rows = listOfNotNull(if (last.isNotEmpty()) "Last call for coffee" to last else null, bed)
    if (rows.isEmpty()) return
    SecondaryCard {
        rows.forEachIndexed { i, (k, v) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(k, style = EbType.body, color = c.text2, modifier = Modifier.weight(1f))
                Text(v, style = EbType.cardTitle, color = c.text1)
            }
        }
        Text(stringResource(R.string.the_curve_comes_from_when_you_slept), style = EbType.body.copy(fontSize = 12.sp, lineHeight = 17.sp), color = c.text3, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun fmt(min: Float): String { val m = Math.round(min) % 1440; return "%02d:%02d".format(m / 60, m % 60) }

private fun interp(p: List<CaffeinePoint>, x: Float): Float {
    if (p.isEmpty()) return 0f
    if (x <= p.first().x) return p.first().mg
    for (i in 1 until p.size) {
        if (x <= p[i].x) {
            val a = p[i - 1]; val b = p[i]; val t = if (b.x == a.x) 0f else (x - a.x) / (b.x - a.x)
            return a.mg + (b.mg - a.mg) * t
        }
    }
    return p.last().mg
}

/** The scene drawing: caffeine in the body against the sleep-safe level, 390 x 266 design units scaled to the width. */
@Composable
private fun BoxScope.CaffeineScene(state: EnergyState, ghost: List<CaffeinePoint>, safeMg: Float?) {
    val c = ElioTheme.colors
    val tm = rememberTextMeasurer()
    val st = state.strip
    val moon = rememberVectorPainter(Glyphs.moon)
    val cup = rememberVectorPainter(Glyphs.cup)
    val check = rememberVectorPainter(Glyphs.check)
    val pts = state.caffeine
    val empty = pts.all { it.mg <= 0f }
    val now = st.nowX
    val past = now != null && st.lastCallX != null && now > st.lastCallX
    if (empty) Text(stringResource(R.string.no_caffeine_logged_today), style = EbType.body, color = c.text2, modifier = Modifier.align(Alignment.TopCenter).padding(top = 80.dp))
    Canvas(Modifier.matchParentSize().semantics { contentDescription = "Caffeine level through the day against the sleep-safe level" }) {
        val k = size.width / 390f
        val x0 = 20f; val x1 = 370f; val base = 176f; val plot = 112f
        val maxMg = maxOf(140f, (pts.maxOfOrNull { it.mg } ?: 0f) * 1.2f, (ghost.maxOfOrNull { it.mg } ?: 0f) * 1.1f)
        fun fx(f: Float) = (x0 + f * (x1 - x0)) * k
        fun fy(mg: Float) = (base - mg / maxMg * plot) * k
        fun text(t: String, x: Float, y: Float, color: Color, align: Int = 0, size: Float = 12f, w: androidx.compose.ui.text.font.FontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) {
            val l = tm.measure(t, TextStyle(color = color, fontSize = (size * k).toSp(), fontWeight = w))
            val left = when (align) { 1 -> x - l.size.width / 2f; 2 -> x - l.size.width; else -> x }
            drawText(l, topLeft = Offset(left, y - l.size.height / 2f))
        }
        fun curve(p: List<CaffeinePoint>, a: Float, b: Float): Path {
            val path = Path(); var first = true; val n = 120
            for (i in 0..n) { val f = a + (b - a) * i / n; val o = Offset(fx(f), fy(interp(p, f))); if (first) { path.moveTo(o.x, o.y); first = false } else path.lineTo(o.x, o.y) }
            return path
        }
        val line = c.caffeine.fill
        // dip band
        st.windows.firstOrNull { it.kind == WindowKind.DIP }?.let { w ->
            drawRoundRect(c.text1.copy(alpha = .09f), Offset(fx(w.startX), 34f * k), androidx.compose.ui.geometry.Size(fx(w.endX) - fx(w.startX), (base - 34f) * k), androidx.compose.ui.geometry.CornerRadius(4f * k))
            text(w.label, (fx(w.startX) + fx(w.endX)) / 2, 28f * k, c.text2, 1)
        }
        val nowF = now ?: 1f
        // "Without coffee": a faint thin line under the curve, only where the two part
        val apart = baselineSpan(st.curve, st.baseline)
        if (apart.size >= 2) {
            val bp = Path()
            apart.forEachIndexed { i, (f, v) -> val o = Offset(fx(f), (base - v * plot) * k); if (i == 0) bp.moveTo(o.x, o.y) else bp.lineTo(o.x, o.y) }
            drawPath(bp, c.text2.copy(alpha = .4f), style = Stroke(1f * k, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        if (!empty) {
            val fill = curve(pts, 0f, nowF).apply { lineTo(fx(nowF), base * k); lineTo(fx(0f), base * k); close() }
            drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = .34f), line.copy(alpha = .03f)), startY = 70f * k, endY = base * k))
            drawPath(curve(pts, nowF, 1f), line, style = Stroke(2f * k, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * k, 4f * k))))
            drawPath(curve(pts, 0f, nowF), line, style = Stroke(2.25f * k, cap = StrokeCap.Round))
            if (ghost.isNotEmpty()) {
                drawPath(curve(ghost, nowF, 1f), line.copy(alpha = .8f), style = Stroke(1.5f * k, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.5f * k, 4f * k))))
                text("With one more", fx(nowF + .05f), fy(interp(ghost, nowF + .08f)) - 12f * k, c.caffeine.ink)
            }
        }
        // sleep-safe level
        if (safeMg != null) {
            val y = fy(safeMg)
            drawLine(c.text2.copy(alpha = .85f), Offset(x0 * k, y), Offset(x1 * k, y), 1.25f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * k, 4f * k)))
            text("Sleep-safe level", x1 * k, y - 30f * k, c.text2, 2)
            drawLine(c.text2.copy(alpha = .85f), Offset((x1 - 6f) * k, y - 25f * k), Offset((x1 - 6f) * k, y), 1f * k)
        }
        // axis
        val axis = c.text2.copy(alpha = .5f)
        drawLine(axis, Offset(x0 * k, base * k), Offset(x1 * k, base * k), 1f * k)
        val hours = st.spanMin / 60
        for (h in 0..hours step 3) {
            val f = h * 60f / st.spanMin
            drawLine(axis, Offset(fx(f), base * k), Offset(fx(f), (base + 5f) * k), 1f * k)
            val lbl = "%02d".format(((st.startMin / 60) + h) % 24)
            text(lbl, fx(f), (base + 20f) * k, c.text2, if (h == 0) 0 else if (h == hours) 2 else 1)
        }
        // doses
        st.coffeeXs.forEach { f ->
            drawCircle(c.base, 5f * k, Offset(fx(f), fy(interp(pts, f)))); drawCircle(line, 3.5f * k, Offset(fx(f), fy(interp(pts, f))))
        }
        // last call and bed lanes
        val laneA = base + 46f; val laneB = base + 74f
        st.lastCallX?.let { f ->
            val lx = fx(f)
            drawLine(line.copy(alpha = .7f), Offset(lx, (base + 8f) * k), Offset(lx, (laneA - 11f) * k), 1f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * k, 3f * k)))
            drawCircle(c.caffeine.tint, 10f * k, Offset(lx, laneA * k))
            drawCircle(if (past) c.text2 else line, 10f * k, Offset(lx, laneA * k), style = Stroke(1.5f * k, pathEffect = if (past) null else PathEffect.dashPathEffect(floatArrayOf(3f * k, 2.5f * k))))
            translate(lx - 7f * k, (laneA - 7f) * k) { with(if (past) check else cup) { draw(androidx.compose.ui.geometry.Size(14f * k, 14f * k), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(if (past) c.text2 else c.caffeine.ink)) } }
            text(state.lastCallLabel, lx - 15f * k, laneA * k, if (past) c.text2 else c.caffeine.ink, 2)
        }
        st.bedX?.let { f ->
            val bx = fx(f)
            drawLine(c.sleep.fill.copy(alpha = .7f), Offset(bx, (base + 8f) * k), Offset(bx, (laneB - 11f) * k), 1f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * k, 3f * k)))
            drawCircle(c.sleep.fill, 11f * k, Offset(bx, laneB * k))
            translate(bx - 7f * k, (laneB - 7f) * k) { with(moon) { draw(androidx.compose.ui.geometry.Size(14f * k, 14f * k), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(c.sleep.pillInk)) } }
            text("Bed by ${fmt(st.startMin + f * st.spanMin)}", bx - 15f * k, laneB * k, c.sleep.ink, 2)
        }
        // now
        now?.let { f ->
            val nx = fx(f)
            drawLine(c.text1, Offset(nx, 40f * k), Offset(nx, base * k), 2f * k)
            drawCircle(c.base, 7f * k, Offset(nx, fy(interp(pts, f)))); drawCircle(c.text1, 5.5f * k, Offset(nx, fy(interp(pts, f))))
            val pw = 78f * k; val left = (nx - pw / 2).coerceIn(16f * k, size.width - 16f * k - pw); val py = (base - 26f) * k
            drawRoundRect(c.text1, Offset(left, py), androidx.compose.ui.geometry.Size(pw, 22f * k), androidx.compose.ui.geometry.CornerRadius(11f * k))
            text("Now ${fmt(st.startMin + f * st.spanMin)}", left + pw / 2, py + 11f * k, c.base, 1, 12f)
        }
    }
}

@Composable
private fun DipRow(o: DipOption, selected: Boolean, onClick: () -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(shape).background(if (selected) c.dipBand else c.card)
            .border(if (selected) BorderStroke(1.5.dp, c.caffeineLine) else BorderStroke(1.dp, c.chipRing), shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(20.dp).border(BorderStroke(if (selected) 6.dp else 2.dp, if (selected) c.caffeine.ink else c.text3), CircleShape))
        Column(Modifier.weight(1f)) {
            Text(o.title, style = EbType.cardTitle, color = c.text1)
            Text(o.subtitle, style = EbType.body.copy(fontSize = 13.sp), color = c.text2)
        }
    }
}

/** One logged dose: time, drink, amount, and a 48dp remove target. */
@Composable
private fun LoggedRow(d: LoggedDoseUi, onDelete: () -> Unit) {
    val c = ElioTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(d.timeLabel, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text2, modifier = Modifier.width(52.dp))
        Text(d.drink, style = EbType.rowTitle, color = c.text1, modifier = Modifier.weight(1f))
        Text("${d.mg} mg", style = EbType.caption, color = c.text2)
        Box(
            Modifier.size(48.dp).clickable(role = Role.Button, onClick = onDelete).semantics { contentDescription = "Remove ${d.mg} mg at ${d.timeLabel}" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Close, contentDescription = null, tint = c.text2, modifier = Modifier.size(20.dp)) }
    }
}

/** "How you usually feel": average rating for each hour after waking, the felt dip in amber. */
@Composable
private fun FeltCard(f: FeltHistoryUi) {
    val c = ElioTheme.colors
    val lowest = f.bars.filter { it.mean != null }.minByOrNull { it.mean!! }
    val aria = "How you rated your energy by hour over recent days." + (lowest?.let { " Lowest around ${it.label}." } ?: "")
    SecondaryCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(stringResource(R.string.how_you_usually_feel), style = EbType.cardTitle, color = c.text1, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.from_your_check_ins), style = EbType.chartLabel, color = c.text3)
            }
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = aria }) {
                Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    f.bars.forEach { b ->
                        val h = if (b.mean == null) 3.dp else (54 * (b.mean / 5f).coerceIn(0.05f, 1f)).dp
                        Box(Modifier.weight(1f).height(h).clip(RoundedCornerShape(3.dp)).background(if (b.mean == null) c.track else if (b.dip) c.caffeineLine else c.text3))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    f.bars.forEachIndexed { i, b -> Text(if (i % 2 == 0) b.label.take(2) else "", style = EbType.chartLabel.copy(fontSize = 10.sp), color = c.text3, modifier = Modifier.weight(1f), maxLines = 1, softWrap = false) }
                }
            }
            Text(f.line, style = EbType.body, color = c.text2)
        }
    }
}

@Composable
private fun RatingCircle(n: Int, selected: Boolean, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(Modifier.size(48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = "Rating $n of 5" }, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(44.dp).clip(CircleShape)
                .then(if (selected) Modifier.background(c.pill) else Modifier.border(BorderStroke(1.5.dp, c.reserveStrong), CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            Text(n.toString(), style = EbType.rowTitle, color = if (selected) c.pillInk else c.text1, textAlign = TextAlign.Center)
        }
    }
}

@Preview(showBackground = true, heightDp = 900) @Composable private fun EnergyLight() =
    ElioTheme(false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) }

@Preview(showBackground = true, heightDp = 900, backgroundColor = 0xFF151411) @Composable private fun EnergyDark() =
    ElioTheme(true) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) }

/** The three design states of energy.html (default 16:25, lastcallpassed 20:30, logged). */
internal object EnergyDesign {
    private fun dose(mg: Float, t0: Float): (Float) -> Float = { t -> if (t <= t0) 0f else mg * (1 - Math.exp(-((t - t0) / .45)).toFloat()) * Math.pow(.5, ((t - t0) / 5.0)).toFloat() }
    private fun curve(doses: List<(Float) -> Float>) = (0..84).map { i -> val t = 6f + i * .25f; CaffeinePoint(i * .25f / 21f, doses.sumOf { it(t).toDouble() }.toFloat()) }
    private val base = listOf(dose(130f, 8.5f), dose(65f, 13f + 10f / 60))
    private fun x(t: Float) = (t - 6f) / 21f
    val safe = 57f
    private fun state(now: Float, logged: Boolean, past: Boolean): EnergyState {
        val doses = if (logged) base + dose(130f, 16f + 25f / 60) else base
        val rows = listOf(LoggedDoseUi(1, 130, "08:30", "Flat white"), LoggedDoseUi(2, 65, "13:10", "Espresso")) +
            if (logged) listOf(LoggedDoseUi(3, 130, "16:25", "Flat white")) else emptyList()
        return EnergySamples.energy.copy(
            syncedLine = "",
            strip = EnergySamples.energy.strip.copy(
                nowX = x(now), lastCallX = x(19f + 55f / 60), bedX = x(26f + 25f / 60), baseline = emptyList(),
                coffeeXs = listOf(x(8.5f), x(13f + 10f / 60)) + if (logged) listOf(x(16f + 25f / 60)) else emptyList(),
                windows = listOf(WindowUi(WindowKind.DIP, "Dip", x(15.5f), x(17f))), startMin = 360, spanMin = 1260,
            ),
            caffeine = curve(doses), coffeeLine = "", lastCallLabel = if (past) "Last call passed" else "Last call 19:55",
            dipTitle = "Through the dip",
            dipOptions = if (past) emptyList() else listOf(DipOption("walk", "Walk 10 min", "Lifts you for about an hour", true), DipOption("nap", "Nap 20 min", "Before 17:00", false)),
            checkInRating = null, checkInLine = "", primaryLabel = if (past) "Log water" else "Start 10-min walk",
            loggedToday = rows, felt = null, hero = null,
        )
    }
    val default = state(16f + 25f / 60, false, false)
    val lastCallPassed = state(20.5f, false, true)
    val logged = state(16f + 25f / 60, true, false)
    val ghost = curve(base + dose(65f, 16f + 25f / 60)).filter { it.x >= x(16f + 25f / 60) }
    val headlines = mapOf(
        "default" to ("In the dip. A walk beats a coffee now." to "Room for one more coffee before 19:55, if you want it."),
        "lastcallpassed" to ("Last call has passed. Water from here." to "Caffeine keeps easing and will sit under the line by bed."),
        "logged" to ("That’s your last coffee. Walk off the dip." to "It clears by about 02:00, before bed. Another one wouldn’t."),
    )
}
