package io.github.srejitk.elio.ui.screens.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.data.FocusTopic
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.screens.habits.HabitsCard
import io.github.srejitk.elio.ui.screens.plancheck.PlanCheckCard
import io.github.srejitk.elio.ui.state.HabitsUi
import io.github.srejitk.elio.ui.state.OverviewAction
import io.github.srejitk.elio.ui.state.OverviewBuilder
import io.github.srejitk.elio.ui.state.OverviewDay
import io.github.srejitk.elio.ui.state.OverviewHeroUi
import io.github.srejitk.elio.ui.state.OverviewKind
import io.github.srejitk.elio.ui.state.OverviewLane
import io.github.srejitk.elio.ui.state.OverviewLaneUi
import io.github.srejitk.elio.ui.state.OverviewUi
import io.github.srejitk.elio.ui.state.PlanCheckUi
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import io.github.srejitk.elio.ui.theme.MotionTokens

/** The focus this overview would set; null when what it asks for is not a week's focus. */
internal val OverviewUi.topic: FocusTopic?
    get() = when {
        hero.action != OverviewAction.SET_FOCUS -> null
        kind == OverviewKind.COFFEE -> FocusTopic.COFFEE
        else -> FocusTopic.SLEEP
    }

/**
 * The top of Trends: the one thing to change, then coffee, sleep, recovery and activity on the same seven columns, so
 * the day before's coffee sits above the night it touched, the morning after it and the day that followed.
 */
@Composable
fun OverviewScreen(
    state: OverviewUi, focus: FocusTopic?, onFocus: (FocusTopic?) -> Unit, onTodayPlan: () -> Unit, onSleepGoal: () -> Unit,
    onLane: (OverviewLane) -> Unit, onAllCharts: () -> Unit, plan: PlanCheckUi? = null, onPlan: () -> Unit = {},
    habits: HabitsUi? = null, onHabits: () -> Unit = {},
) {
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    OverviewContent(state, selected, { selected = if (selected == it) null else it }, focus, onFocus, onTodayPlan, onSleepGoal, onLane, onAllCharts, plan, onPlan, habits, onHabits)
}

@Composable
internal fun OverviewContent(
    state: OverviewUi, selected: Int?, onSelect: (Int) -> Unit, focus: FocusTopic?, onFocus: (FocusTopic?) -> Unit,
    onTodayPlan: () -> Unit, onSleepGoal: () -> Unit, onLane: (OverviewLane) -> Unit, onAllCharts: () -> Unit,
    plan: PlanCheckUi? = null, onPlan: () -> Unit = {},
    habits: HabitsUi? = null, onHabits: () -> Unit = {},
) {
    val c = ElioTheme.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.your_last_7_days), style = EbType.pageTitle, color = c.text1)
            Text(state.nightsLearned?.let { "Night $it of ${OverviewBuilder.LEARN_NIGHTS} · ${state.range}" } ?: state.range, style = EbType.headerDetail, color = c.text2)
        }
        Hero(state, focus) {
            when (state.hero.action) {
                OverviewAction.SET_FOCUS -> onFocus(if (focus == state.topic) null else state.topic)
                OverviewAction.TODAY_PLAN -> onTodayPlan()
                OverviewAction.SLEEP_GOAL -> onSleepGoal()
                OverviewAction.NONE -> Unit
            }
        }
        DaysCard(state, selected, onSelect, onLane)
        if (plan != null) PlanCheckCard(plan, onPlan)
        if (habits != null) HabitsCard(habits, onHabits)
        Row(
            Modifier.fillMaxWidth().testTag("all_charts").pressClickable(role = Role.Button, onClick = onAllCharts).heightIn(min = 56.dp)
                .clip(RoundedCornerShape(28.dp)).background(c.card).border(1.dp, c.ring, RoundedCornerShape(28.dp)).padding(start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.all_charts), style = EbType.button, color = c.text1, modifier = Modifier.weight(1f))
            Text("›", style = EbType.stepTitle, color = c.text1, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

private class HeroColors(val tint: Color, val dot: Color, val ink: Color, val button: Color, val buttonInk: Color)

private fun heroColors(kind: OverviewKind, c: EbColors): HeroColors = when (kind) {
    OverviewKind.SLEEP, OverviewKind.LEARNING, OverviewKind.NO_NIGHTS -> HeroColors(c.sleep.tint, c.sleep.fill, c.sleep.ink, c.sleep.fill, c.sleep.pillInk)
    OverviewKind.COFFEE -> HeroColors(c.caffeine.tint, c.caffeine.fill, c.caffeine.ink, c.caffeine.fill, c.caffeine.pillInk)
    // white on the light theme's teal fill is under 4.5:1, so the button takes the darker ink there
    OverviewKind.ACTIVITY, OverviewKind.WATCH -> HeroColors(c.meditation.tint, c.meditation.ink, c.meditation.ink, c.meditation.ink, c.meditation.pillInk)
    OverviewKind.STEADY -> HeroColors(c.okTint, c.tableTennis.fill, c.okInk, c.okInk, c.okTint)
}

@Composable
private fun Hero(state: OverviewUi, focus: FocusTopic?, onAction: () -> Unit) {
    val c = ElioTheme.colors
    val h: OverviewHeroUi = state.hero
    val k = heroColors(state.kind, c)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(k.tint).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(k.dot))
            Text(h.eyebrow, style = EbType.eyebrow, color = k.ink)
        }
        Text(h.title, style = EbType.heroHeadline.copy(lineBreak = LineBreak.Heading), color = c.text1, modifier = Modifier.semantics { heading() })
        Text(h.why, style = EbType.body.copy(fontSize = EbType.cardTitle.fontSize, lineHeight = EbType.bodyLarge.lineHeight, lineBreak = LineBreak.Paragraph), color = c.text2Strong)
        if (h.cta != null) {
            if (state.topic != null && state.topic == focus) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(h.setLine, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text1, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                    Button("Undo", c.card, c.text1, Modifier.testTag("overview_undo"), onAction)
                }
            } else Button(h.cta, k.button, k.buttonInk, Modifier.fillMaxWidth().padding(top = 6.dp).testTag("overview_cta"), onAction)
        }
        if (state.nightsLearned != null) {
            val total = OverviewBuilder.LEARN_NIGHTS
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = "Night ${state.nightsLearned} of $total" },
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                repeat(total) { i -> Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(3.dp)).background(if (i < state.nightsLearned) k.dot else c.sleepLight.copy(alpha = 0.45f))) }
            }
        }
    }
}

@Composable
private fun Button(label: String, bg: Color, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.pressClickable(scale = MotionTokens.PRESS_SCALE_PILL, role = Role.Button, onClick = onClick).heightIn(min = 52.dp)
            .clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = EbType.button, color = ink, textAlign = TextAlign.Center) }
}

/** Sizes of the shared grid; they grow with the text so labels never meet. */
private class Grid(fontScale: Float) {
    val k = fontScale.coerceIn(1f, 2f)

    /** With large text the verdict drops under the row's name instead of being cut. */
    val stacked = fontScale > 1.15f
    val title: Dp = (if (stacked) 42 else 28).dp * k + 6.dp
    val plot: Dp = 46.dp * k
    val lane: Dp = title + plot
    val days: Dp = 26.dp * k
    val height: Dp = lane * 4 + days
}

private const val LANE_INSET = 2
private const val RING_BEHIND_TEXT = 0.16f

/** Labels above the marks stop growing here: they share a seventh of the width, and tapping a day gives the same value in full size. */
private const val TAG_MAX_SCALE = 1.2f

@Composable
private fun DaysCard(state: OverviewUi, selected: Int?, onSelect: (Int) -> Unit, onLane: (OverviewLane) -> Unit) {
    val c = ElioTheme.colors
    val g = Grid(LocalDensity.current.fontScale)
    val shape = RoundedCornerShape(24.dp)
    val sel = selected?.takeIf { it in state.days.indices }
    Column(Modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)) {
        Column(Modifier.heightIn(min = 46.dp * g.k).padding(bottom = 6.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(sel?.let { state.days[it].name } ?: "How it fits together", style = EbType.cardTitle, color = c.text1)
            Text(sel?.let { state.stories[it] } ?: state.line, style = EbType.headerDetail, color = c.text2)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(g.height)) {
            val col = maxWidth / state.days.size
            state.link?.let { l ->
                val top = g.lane * l.top.ordinal + g.title - LANE_INSET.dp
                Box(
                    Modifier.offset(x = col * l.from, y = top).width(col * (l.to - l.from + 1)).height(g.lane * (l.bottom.ordinal - l.top.ordinal) + g.plot + LANE_INSET.dp * 2)
                        .clip(RoundedCornerShape(12.dp)).background(c.dipBand),
                )
            }
            state.lanes.forEach { lane -> Plot(state, lane, col, g) }
            if (sel != null) Canvas(Modifier.fillMaxSize()) { ring(sel, state.days.size, state.lanes.size, g, c.text1) }
            // the columns are the tap targets, the full height of the card; the row titles sit above them
            Row(Modifier.fillMaxSize()) {
                state.days.forEachIndexed { i, d ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().testTag("overview_day_$i").pressClickable(scale = 1f, onClick = { onSelect(i) })
                            .clearAndSetSemantics {
                                contentDescription = "${d.name}. ${state.stories[i]} " + state.lanes.joinToString(". ") { "${it.name}: ${it.selected[i]}" }
                                role = Role.Button
                                this.selected = i == sel
                                onClick("Read this day") { onSelect(i); true }
                            },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Text(d.label, style = EbType.axis, color = if (d.today || i == sel) c.text1 else c.text2,
                            fontWeight = if (d.today || i == sel) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1, softWrap = false)
                    }
                }
            }
            state.lanes.forEach { lane -> LaneTitle(state, lane, sel, g) { onLane(lane.lane) } }
        }
    }
}

/** The outline around the day being read; it fades where it passes behind a row's title, so the words stay clear. */
private fun DrawScope.ring(day: Int, days: Int, lanes: Int, g: Grid, color: Color) {
    val w = size.width / days
    val half = 0.75.dp.toPx()
    val top = g.title.toPx() - 4.dp.toPx()
    fun outline(ink: Color) = drawRoundRect(
        ink, Offset(w * day + half, top + half), Size(w - 2 * half, size.height - top - 2 * half), CornerRadius(12.dp.toPx()), Stroke(2 * half),
    )
    val titles = (1 until lanes).map { (g.lane * it).toPx() to (g.lane * it + g.title).toPx() }
    var from = 0f
    titles.forEach { (a, b) ->
        clipRect(top = from, bottom = a) { outline(color) }
        clipRect(top = a, bottom = b) { outline(color.copy(alpha = RING_BEHIND_TEXT)) }
        from = b
    }
    clipRect(top = from) { outline(color) }
}

private fun leadLane(kind: OverviewKind): OverviewLane? = when (kind) {
    OverviewKind.SLEEP -> OverviewLane.SLEEP
    OverviewKind.COFFEE -> OverviewLane.COFFEE
    OverviewKind.ACTIVITY -> OverviewLane.ACTIVITY
    OverviewKind.WATCH -> OverviewLane.RECOVERY
    else -> null
}

@Composable
private fun LaneTitle(state: OverviewUi, lane: OverviewLaneUi, sel: Int?, g: Grid, onOpen: () -> Unit) {
    val c = ElioTheme.colors
    val ink = when (lane.lane) {
        OverviewLane.COFFEE -> c.caffeine.ink
        OverviewLane.SLEEP -> c.sleep.ink
        OverviewLane.RECOVERY -> c.meditation.ink
        OverviewLane.ACTIVITY -> c.text1
    }
    val lead = sel == null && leadLane(state.kind) == lane.lane
    val valueInk = when { sel != null && lane.flags[sel] -> c.caffeine.ink; sel != null || lead -> c.text1; else -> c.text2 }
    val value = sel?.let { lane.selected[it] } ?: lane.value
    val valueStyle = if (sel != null || lead) EbType.eyebrow else EbType.headerDetail
    Row(
        Modifier.fillMaxWidth().offset(y = g.lane * lane.lane.ordinal).height(g.title).testTag("overview_lane_${lane.lane.name}")
            .pressClickable(onClickLabel = "Open details", role = Role.Button, onClick = onOpen).padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (g.stacked) Column(Modifier.weight(1f)) {
            Text(lane.name, style = EbType.eyebrow, color = ink, maxLines = 1)
            Text(value, style = valueStyle, color = valueInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Text(lane.name, style = EbType.eyebrow, color = ink, maxLines = 1, softWrap = false)
            Text(value, style = valueStyle, color = valueInk, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Text("›", style = EbType.eyebrow, color = c.text2, modifier = Modifier.clearAndSetSemantics {})
    }
}

// Where a value sits in a plot, as a share of its height: every plot leaves room above its marks for a label.
private const val LABEL_ROOM = 0.72f
private const val SLEEP_TOP = 540

private const val COFFEE_FROM = 6 * 60
private const val COFFEE_TO = 28 * 60
private const val LAST_CALL_Y = 0.44f

/** A cup's place: earlier is lower. Each side of the last call line has its own scale and stops short of it, so a cup always reads as before or after. */
private fun cupY(min: Int, lastCall: Int): Float =
    if (min <= lastCall) 0.1f + 0.18f * ((min - COFFEE_FROM).toFloat() / (lastCall - COFFEE_FROM).coerceAtLeast(1)).coerceIn(0f, 1f)
    else LAST_CALL_Y + 0.18f + 0.1f * ((min - lastCall).toFloat() / (COFFEE_TO - lastCall).coerceAtLeast(1)).coerceIn(0f, 1f)

private fun sleepY(min: Int) = (min.toFloat() / SLEEP_TOP).coerceIn(0.04f, 1f)

/** Readings on a scale that holds the usual band and everything recorded this week. */
private class HrvScale(state: OverviewUi) {
    private val all = state.days.mapNotNull { it.hrv } + listOfNotNull(state.hrvLow, state.hrvHigh)
    private val lo = all.minOrNull() ?: 0
    private val span = ((all.maxOrNull() ?: 1) - lo).coerceAtLeast(8)
    fun y(v: Int) = 0.14f + (v - lo).toFloat() / span * (0.86f - 0.14f)
}

/** The bars' top: the biggest day or a day and a half of the usual budget. */
private fun ptsTop(state: OverviewUi) = maxOf(state.days.maxOf { it.pts ?: 0 }, state.budget * 3 / 2, 1)
private fun ptsY(p: Int, top: Int) = (p.toFloat() / top * LABEL_ROOM).coerceAtLeast(0.05f)

/** The marks of one row. Purely a picture: the day buttons read the values out. */
@Composable
private fun Plot(state: OverviewUi, lane: OverviewLaneUi, col: Dp, g: Grid) {
    val c = ElioTheme.colors
    val hrv = HrvScale(state)
    val top = ptsTop(state)
    val warn = c.caffeine.line
    val fontScale = LocalDensity.current.fontScale
    val tagScale = minOf(1f, TAG_MAX_SCALE / fontScale)
    Box(Modifier.fillMaxWidth().offset(y = g.lane * lane.lane.ordinal + g.title).height(g.plot).clearAndSetSemantics {}) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width / state.days.size
            fun x(i: Int) = w * (i + 0.5f)
            when (lane.lane) {
                OverviewLane.COFFEE -> {
                    dashed(LAST_CALL_Y, c.forecastLine)
                    state.days.forEachIndexed { i, d -> d.coffeeMin?.let { dot(x(i), cupY(it, state.lastCallMin), if (lane.flags[i]) warn else c.coffeeCup, lane.flags[i]) } }
                }
                OverviewLane.SLEEP -> {
                    dashed(sleepY(state.needMin), c.forecastLine)
                    state.days.forEachIndexed { i, d ->
                        d.sleepMin?.let { bar(x(i), sleepY(it), if (lane.flags[i]) warn else if (it >= state.needMin) c.sleep.fill else c.sleepUnder) }
                    }
                }
                OverviewLane.RECOVERY -> {
                    if (state.hrvLow != null && state.hrvHigh != null) {
                        val hi = size.height * (1 - hrv.y(state.hrvHigh))
                        drawRoundRect(c.meditation.tint, Offset(0f, hi), Size(size.width, size.height * (1 - hrv.y(state.hrvLow)) - hi), CornerRadius(4.dp.toPx()))
                    }
                    state.days.forEachIndexed { i, d -> d.hrv?.let { dot(x(i), hrv.y(it), if (lane.flags[i]) warn else c.meditation.ink, lane.flags[i]) } }
                }
                OverviewLane.ACTIVITY -> {
                    dashed(ptsY(state.budget, top), c.forecastLine)
                    state.days.forEachIndexed { i, d -> d.pts?.let { bar(x(i), ptsY(it, top), if (lane.flags[i]) warn else c.text3, outline = d.today) } }
                }
            }
        }
        state.days.forEachIndexed { i, d ->
            if (lane.flags[i]) tag(lane.lane, d)?.let { text ->
                val y = when (lane.lane) {
                    OverviewLane.COFFEE -> cupY(d.coffeeMin!!, state.lastCallMin) + 0.12f
                    OverviewLane.SLEEP -> sleepY(d.sleepMin!!)
                    OverviewLane.RECOVERY -> hrv.y(d.hrv!!) + 0.12f
                    OverviewLane.ACTIVITY -> ptsY(d.pts!!, top)
                }
                // no room above a tall bar: its label goes inside
                val inside = lane.lane == OverviewLane.SLEEP && y > 0.6f
                Text(
                    text, style = EbType.chartLabel.copy(fontWeight = FontWeight.Bold, fontSize = EbType.chartLabel.fontSize * tagScale), color = if (inside) c.caffeine.pillInk else c.caffeine.ink, textAlign = TextAlign.Center,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
                    modifier = Modifier.align(Alignment.BottomStart).offset(x = col * i, y = -(g.plot * y) + if (inside) 15.dp * g.k else 0.dp).width(col),
                )
            }
        }
    }
}

private fun tag(lane: OverviewLane, d: OverviewDay): String? = when (lane) {
    OverviewLane.COFFEE -> d.coffeeMin?.let { "%02d:%02d".format(it / 60 % 24, it % 60) }
    OverviewLane.SLEEP -> d.sleepMin?.let { "${it / 60}h${"%02d".format(it % 60)}" }
    OverviewLane.RECOVERY -> d.hrv?.toString()
    OverviewLane.ACTIVITY -> d.pts?.let(Format::count)
}

private fun DrawScope.dashed(y: Float, color: Color) {
    val py = size.height * (1 - y)
    drawLine(color, Offset(0f, py), Offset(size.width, py), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
}

private fun DrawScope.dot(x: Float, y: Float, color: Color, big: Boolean) = drawCircle(color, (if (big) 6.dp else 4.5.dp).toPx(), Offset(x, size.height * (1 - y)))

private fun DrawScope.bar(x: Float, y: Float, color: Color, outline: Boolean = false) {
    val half = 13.dp.toPx()
    val h = size.height * y
    val r = CornerRadius(minOf(6.dp.toPx(), h / 2))
    val b = CornerRadius(minOf(2.dp.toPx(), h / 2))
    val inset = if (outline) 0.75.dp.toPx() else 0f
    val path = Path().apply { addRoundRect(RoundRect(Rect(x - half + inset, size.height - h + inset, x + half - inset, size.height - inset), r, r, b, b)) }
    if (outline) drawPath(path, color, style = Stroke(1.5.dp.toPx())) else drawPath(path, color)
}
