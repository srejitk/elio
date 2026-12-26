package io.github.srejitk.elio.ui.screens.today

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.ui.components.ActivityChip
import io.github.srejitk.elio.ui.components.BudgetBar
import io.github.srejitk.elio.ui.components.FlatCard
import io.github.srejitk.elio.ui.components.HeroCard
import io.github.srejitk.elio.ui.components.ListCard
import io.github.srejitk.elio.ui.components.ListRow
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.SessionRow
import io.github.srejitk.elio.ui.components.SmallPill
import io.github.srejitk.elio.ui.components.TintPill
import io.github.srejitk.elio.ui.components.fitLabel
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.screens.habits.HabitAskCard
import io.github.srejitk.elio.ui.screens.session.ConfirmDialog
import io.github.srejitk.elio.ui.state.HabitAnswerUi
import io.github.srejitk.elio.ui.state.NowAction
import io.github.srejitk.elio.ui.state.PtsUnit
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.state.SessionRowUi
import io.github.srejitk.elio.ui.state.SyncNoteUi
import io.github.srejitk.elio.ui.state.TodayMode
import io.github.srejitk.elio.ui.state.TodayState
import io.github.srejitk.elio.ui.state.Tone
import io.github.srejitk.elio.ui.state.WaterEntryUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: TodayState,
    onWhy: () -> Unit,
    onSleep: () -> Unit,
    onEnergy: () -> Unit,
    onRow: (String) -> Unit,
    onStart: (Activity) -> Unit,
    onOpenZepp: () -> Unit,
    onRefresh: () -> Unit,
    /** Opens Log coffee; null hides the chip on the energy card. */
    onLogCoffee: (() -> Unit)? = null,
    /** Logs this many ml of water; null hides the water card. */
    onAddWater: ((Int) -> Unit)? = null,
    onEditWater: (WaterEntryUi, Int, Long) -> Unit = { _, _, _ -> },
    onRemoveWater: (WaterEntryUi) -> Unit = {},
    unsyncedWater: Set<Long> = emptySet(),
    /** Last night had no recorded sleep and Elio is counting it as a night awake: "Stayed up" confirms it. */
    onStayedUp: () -> Unit = {},
    /** "I slept…": the minutes the user says they slept last night. */
    onSlept: (Int) -> Unit = {},
    onSettings: () -> Unit = {},
    showHeader: Boolean = true,
    /** The day's stress so far, shown beside strain; null hides the card. */
    stress: io.github.srejitk.elio.ui.state.StressUi? = null,
    /** Yesterday's habits; null hides the question. */
    habits: HabitAnswerUi? = null,
    onHabits: (Set<Habit>?) -> Unit = {},
    onOpenHabits: () -> Unit = {},
    /** Opens the evening review; null hides its row. */
    onReview: (() -> Unit)? = null,
    /** The Now hero's button and the note's buttons, by what they do. */
    onAction: (NowAction) -> Unit = {},
    /** Page colour; the host passes Transparent so its Now tint shows through. */
    background: androidx.compose.ui.graphics.Color = ElioTheme.colors.base,
    /** Logs water at a chosen time; falls back to [onAddWater] (now) when null. */
    onAddWaterAt: ((ml: Int, atMs: Long) -> Unit)? = null,
    /** Undoes the last water added from the row or sheet. */
    onUndoWater: (() -> Unit)? = null,
    /** Undoes the last coffee logged from the sheet. */
    onUndoCoffee: (() -> Unit)? = null,
    /** Increments when coffee is logged from the host's sheet, starting the row's Undo window. */
    coffeeLoggedTick: Int = 0,
) {
    val c = ElioTheme.colors
    var waterSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var waterLoggedTick by remember { mutableIntStateOf(0) }
    PullToRefreshBox(
        isRefreshing = state.mode == TodayMode.LOADING,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().background(background),
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())) {
            if (state.mode == TodayMode.LOADING) {
                Column(Modifier.padding(horizontal = 20.dp)) { Skeleton() }
            } else {
                val hero = state.hero
                // with the Now cards the header carries the clock; last night's sleep sits in the log card
                val headLine = if (hero != null) "${state.dateLine.substringBefore(" \u00b7 ")} \u00b7 %02d:%02d".format(state.nowMin / 60 % 24, state.nowMin % 60) else state.dateLine
                if (showHeader) NowHeader(state.moment.ifEmpty { "Today" }, headLine, state.heartBpm, onSettings)
                val age = state.dataAge
                Column(
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val note = state.note
                    if (note != null) NoteCard(note, onAction = onAction, onSlept = onSlept)
                    else {
                        state.sleepCheck?.let { SleepCheckCard(it, onStayedUp, onSlept) }
                        // a day without readings says so plainly (it covers the "still syncing" case too)
                        if (age?.stale == true) StaleCard(age.line, onOpenZepp)
                        else if (state.mode == TodayMode.NOT_SYNCED) SyncCard(onOpenZepp)
                        state.syncNote?.let { SyncNoteCard(it) }
                    }
                    // the running-session hero already is the way back; the row would say it twice
                    if (hero?.action != NowAction.BACK_TO_SESSION) state.activeSessionId?.let { InProgressRow(state, it, onRow) }
                    if (hero != null) {
                        NextStepCard(hero, onAction)
                        PointsCard(state, onEnergy, onWhy)
                        if (state.mode != TodayMode.NOT_SYNCED) state.learning?.let { LearningLines(it) }
                    } else {
                        Hero(state, onWhy, onRow)
                        if (state.mode != TodayMode.FIRST_WEEK) state.learning?.let { LearningLines(it) }
                    }
                    if (age != null && !age.stale) {
                        Text(age.line, style = EbType.label, color = c.text2, textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth().testTag("dataAge"))
                    }
                    if (hero != null) {
                        val water = state.water
                        LogCard(
                            state, onLogCoffee, onAddWater, onSleep,
                            onWaterHistory = if (water != null && onAddWater != null) ({ waterSheet = true }) else null,
                            onUndoWater = onUndoWater,
                            onUndoCoffee = onUndoCoffee,
                            waterLoggedTick = waterLoggedTick,
                            coffeeLoggedTick = coffeeLoggedTick,
                        )
                        if (waterSheet && water != null && onAddWater != null) {
                            WaterSheet(
                                water = water,
                                onAdd = { ml, atMs ->
                                    if (onAddWaterAt != null) onAddWaterAt(ml, atMs) else onAddWater(ml)
                                    waterLoggedTick++
                                },
                                onEdit = { oldAtMs, ml, atMs ->
                                    water.entries.firstOrNull { it.atMs == oldAtMs }?.let { onEditWater(it, ml, atMs) }
                                },
                                onRemove = { atMs ->
                                    water.entries.firstOrNull { it.atMs == atMs }?.let { onRemoveWater(it) }
                                },
                                onDismiss = { waterSheet = false },
                                unsynced = unsyncedWater,
                            )
                        }
                    }
                    if (habits != null) HabitAskCard(habits, onHabits, onOpenHabits)
                    if (stress != null && state.mode != TodayMode.NOT_SYNCED) StressCard(stress)
                    if (onReview != null) ListCard(modifier = Modifier.testTag("reviewRow")) { ListRow(stringResource(R.string.review_today), stringResource(R.string.label_what_elio_saw), chevron = true, onClick = onReview) }
                    if (state.mode != TodayMode.NOT_SYNCED) Support(state, onStart)
                    // without the Now cards (no hero yet) Log coffee stands alone
                    if (hero == null && onLogCoffee != null) TintPill(stringResource(R.string.log_coffee), Icons.Outlined.LocalCafe, c.caffeine, onLogCoffee)
                }
            }
        }
    }
}

/** The date line under the Today title; one button that opens last night's sleep. 48dp tall, the height of the header slot it sits centred in, so the text does not move. */
@Composable
fun TodaySubtitle(dateLine: String, onSleep: () -> Unit) {
    val c = ElioTheme.colors
    Row(
        Modifier.padding(horizontal = 20.dp).heightIn(min = 48.dp).pressClickable(role = Role.Button, onClick = onSleep),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(dateLine, style = EbType.caption, color = c.text2)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.text2, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun InProgressRow(state: TodayState, id: String, onRow: (String) -> Unit) {
    val c = ElioTheme.colors
    val activity = state.rows.firstOrNull { it.id == id }?.activity ?: Activity.OTHER
    val ac = c.activity(activity)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(ac.tint)
            .pressClickable(role = Role.Button) { onRow(id) }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ActivityChip(activity)
        Text(stringResource(R.string.session_in_progress), style = EbType.rowTitle, color = ac.ink, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = ac.ink)
    }
}

@Composable
private fun LearningLines(l: io.github.srejitk.elio.ui.state.LearningUi, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Column(modifier.testTag("learning")) {
        Text(l.line, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
        Text(l.sub, style = EbType.caption, color = c.text2)
    }
}

/** No new readings for a day: neutral, dashed like every other estimate, with the one thing that fixes it. */
@Composable
private fun StaleCard(line: String, onOpenZepp: () -> Unit) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().dashed(c.outlineStrong, 20.dp).padding(16.dp).testTag("staleBanner"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(line, style = EbType.body, color = c.text1, modifier = Modifier.weight(1f))
        SmallPill(stringResource(R.string.open_zepp), onOpenZepp)
    }
}

@Composable
private fun StressCard(stress: io.github.srejitk.elio.ui.state.StressUi) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().testTag("stressCard").padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.stress), style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
            Text(
                if (stress.minutes == 0) "No still stretches with your heart up so far"
                else "${stress.minutes} min with your heart up while you were still. That time also counts toward strain.",
                style = EbType.body, color = c.text2,
            )
        }
        Text("${stress.score}", style = EbType.title, color = c.text1)
    }
}

@Composable
private fun SyncCard(onOpenZepp: () -> Unit) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().dashed(c.outlineStrong, 20.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.last_night_still_syncing), style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
            Text(stringResource(R.string.plan_is_from_your_usual_rhythm), style = EbType.body, color = c.text2)
        }
        SmallPill(stringResource(R.string.open_zepp), onOpenZepp)
    }
}

/** Background sync stopped or did not finish: dashed and neutral, like [SyncCard], never a warning colour. */
@Composable
private fun SyncNoteCard(note: SyncNoteUi) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().dashed(c.outlineStrong, 20.dp).padding(16.dp).testTag("syncNote")) {
        Text(note.title, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
        Text(note.body, style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun Hero(state: TodayState, onWhy: () -> Unit, onRow: (String) -> Unit) {
    if (state.mode == TodayMode.NORMAL && state.tone == Tone.NORMAL) return PlanCard(state, onWhy)
    val c = ElioTheme.colors
    val estimated = state.mode != TodayMode.NORMAL || state.tone == Tone.ESTIMATED
    val dashed = state.mode == TodayMode.FIRST_WEEK || state.mode == TodayMode.NOT_SYNCED
    val content: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).pressClickable(role = Role.Button, onClick = onWhy),
            verticalAlignment = Alignment.Bottom,
        ) {
            val big = if (estimated) "~${Format.count(state.totalPts)}" else Format.count(state.leftPts)
            val unit = when {
                state.mode == TodayMode.NOT_SYNCED -> "pts, estimated"
                estimated -> "pts today"
                else -> "pts left"
            }
            Text(big, style = EbType.numeralHero, color = c.text1)
            Text(unit, style = EbType.rowTitle, color = c.text2, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            if (state.mode != TodayMode.NOT_SYNCED) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.text2, modifier = Modifier.padding(bottom = 8.dp))
                Box(Modifier.weight(1f))
                Text(
                    if (estimated) "estimate" else "of ${Format.count(state.totalPts)} today", style = EbType.caption,
                    color = c.text2, textAlign = TextAlign.End, modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
        Box(Modifier.height(12.dp))
        if (dashed) {
            Box(Modifier.fillMaxWidth().height(32.dp).dashed(c.outlineStrong, 10.dp))
        } else {
            BudgetBar(state.segments, state.totalPts, hero = true)
        }
        Box(Modifier.height(8.dp))
        state.rows.forEach { r -> Row2(r, estimated, onRow) }
        // the first week keeps it inside the dashed hero; from night 7 to 14 it sits just under the plan
        if (state.mode == TodayMode.FIRST_WEEK) state.learning?.let { LearningLines(it, Modifier.padding(top = 12.dp)) }
    }
    if (dashed) {
        Column(Modifier.testTag("dashedHero").fillMaxWidth().dashed(c.outlineStrong, 28.dp).padding(20.dp)) { content() }
    } else {
        HeroCard(Modifier.testTag("hero")) { content() }
    }
}

/** The budget card: pts left, the day's headline and sub, then the plan bar with its reserve. */
@Composable
private fun PlanCard(state: TodayState, onWhy: () -> Unit) {
    val c = ElioTheme.colors
    val reserve = PtsUnit.reserveOf(state.segments)
    val over = state.leftPts < 0
    val unit = PtsUnit.of(state.leftPts, state.segments)
    FlatCard(Modifier.testTag("hero")) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).pressClickable(role = Role.Button, onClick = onWhy),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(Format.count(kotlin.math.abs(state.leftPts)), style = EbType.numeralHero, color = c.text1)
            Text(unit, style = EbType.rowTitle, color = c.text2, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
            Box(Modifier.weight(1f))
            if (state.usualDeltaPts != 0) {
                val d = state.usualDeltaPts
                Text(
                    (if (d < 0) "\u2212" else "+") + "${Format.count(kotlin.math.abs(d))} vs usual", style = EbType.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = c.text1, modifier = Modifier.padding(bottom = 8.dp).testTag("usualLink"),
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.text2, modifier = Modifier.padding(bottom = 8.dp))
        }
        Text(state.directive, style = EbType.title, color = c.text1, modifier = Modifier.padding(top = 10.dp))
        Text(state.roomFor, style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 4.dp))
        Box(Modifier.height(14.dp))
        PlanBar(state.segments)
        if (reserve > 0 && !over) {
            Text("${Format.count(reserve)} in reserve", style = EbType.label, color = c.text2, textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
    }
}

/** Spent = solid, planned = dashed tint, reserve = hatch. Each label steps down to what fits its segment, or to nothing. */
@Composable
internal fun PlanBar(segments: List<Segment>) {
    val c = ElioTheme.colors
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    val visible = segments.filter { it.pts > 0 }
    val anyPlanned = visible.any { it.activity != null && it.planned }
    val anySpent = visible.any { it.activity != null && !it.planned }
    val lastNull = visible.indexOfLast { it.activity == null }
    val hasReserve = PtsUnit.reserveOf(segments) > 0
    BoxWithConstraints(Modifier.fillMaxWidth().height(32.dp)) {
        val total = visible.sumOf { it.pts }.coerceAtLeast(1)
        val gap = 3.dp
        val avail = maxWidth - gap * (visible.size - 1)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            visible.forEachIndexed { i, s ->
                val w = avail * (s.pts.toFloat() / total)
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) 10.dp else 4.dp, bottomStart = if (i == 0) 10.dp else 4.dp,
                    topEnd = if (i == visible.size - 1) 10.dp else 4.dp, bottomEnd = if (i == visible.size - 1) 10.dp else 4.dp,
                )
                val a = s.activity?.let { c.activity(it) }
                val name = s.activity?.let { Format.activityName(it) }.orEmpty()
                val n = Format.count(s.pts)
                val labels = when {
                    a == null -> listOf("$n free")
                    s.planned -> if (anySpent) listOf("$n to go", "$n pts") else listOf("$name $n", "$n pts")
                    else -> if (anyPlanned) listOf("$n spent", "$n pts") else listOf("$name $n spent", "$n pts")
                }
                val label = fitLabel(tm, BAR_LABEL, labels, with(density) { (w - 20.dp).toPx() }.toInt())
                val desc = when {
                    a == null && !(hasReserve && i == lastNull) -> "$n points free"
                    a == null -> "$n points in reserve"
                    s.planned -> "$name, $n points planned"
                    else -> "$name, $n points spent"
                }
                val m = Modifier.width(w).height(32.dp).semantics(mergeDescendants = true) { contentDescription = desc }
                when {
                    a == null && !(hasReserve && i == lastNull) -> Box(m.clip(shape).dashed(c.reserveStrong, 6.dp), Alignment.CenterStart) {
                        if (label != null) BarLabel(label, c.text2)
                    }
                    a == null -> Box(
                        m.clip(shape).border(1.5.dp, c.reserve, shape).drawBehind {
                            var x = -size.height
                            while (x < size.width) {
                                drawLine(c.reserve, Offset(x, size.height), Offset(x + size.height, 0f), 1.dp.toPx())
                                x += 4.dp.toPx()
                            }
                        },
                    )
                    s.planned -> Box(m.clip(shape).background(a.tint).dashed(a.fill, 6.dp), Alignment.CenterStart) {
                        if (label != null) BarLabel(label, a.ink)
                    }
                    else -> Box(m.clip(shape).background(a.fill), Alignment.CenterStart) {
                        if (label != null) BarLabel(label, a.pillInk)
                    }
                }
            }
        }
    }
}

private val BAR_LABEL = EbType.caption.copy(fontWeight = FontWeight.SemiBold)

@Composable
private fun BarLabel(text: String, color: Color) =
    Text(text, style = BAR_LABEL, color = color, maxLines = 1, softWrap = false,
        modifier = Modifier.padding(horizontal = 10.dp))

@Composable
private fun Row2(r: SessionRowUi, estimated: Boolean, onRow: (String) -> Unit) {
    if (!estimated || r.pts == 0) return SessionRow(r, { onRow(r.id) })
    // Estimated pts are shown with a "~" prefix.
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).pressClickable(role = Role.Button) { onRow(r.id) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ActivityChip(r.activity)
        Column(Modifier.weight(1f)) {
            Text(r.title, style = EbType.rowTitle, color = c.text1)
            Text(r.subtitle, style = EbType.caption, color = c.text2)
        }
        Text(
            "~${Format.count(r.pts)}", style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1,
            textAlign = TextAlign.End, modifier = Modifier.width(64.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Support(state: TodayState, onStart: (Activity) -> Unit) {
    val c = ElioTheme.colors
    // Starting a session is a deliberate act: a stray tap only asks. Meditation opens its own ready screen.
    // saved, so the question is still there after a rotation
    var pending by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Activity?>(null) }
    if (state.mode != TodayMode.NORMAL || state.tone != Tone.NORMAL) Text(state.roomFor, style = EbType.body, color = c.text2)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.quickStart.forEach { a ->
            val ac = c.activity(a)
            Row(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(999.dp)).background(ac.tint)
                    .pressClickable(role = Role.Button) { if (a == Activity.MEDITATION) onStart(a) else pending = a }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(io.github.srejitk.elio.ui.components.activityIcon(a), null, tint = ac.ink, modifier = Modifier.size(20.dp))
                Text(Format.activityName(a), style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = ac.ink)
            }
        }
    }
    pending?.let { a ->
        ConfirmDialog(
            title = "Start ${Format.activityName(a).lowercase()}${if (a == Activity.STRENGTH || a == Activity.OTHER) " session" else ""}?",
            text = "Elio starts tracking now and counts points from your budget.",
            confirmLabel = "Start",
            onConfirm = { pending = null; onStart(a) },
            onDismiss = { pending = null },
        )
    }
}

@Composable
private fun Skeleton() {
    val c = ElioTheme.colors
    fun Modifier.bone(w: Dp?, h: Dp, r: Dp = 14.dp) =
        (if (w != null) width(w) else fillMaxWidth()).height(h).clip(RoundedCornerShape(r)).background(c.track)
    Column(Modifier.testTag("skeleton").padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.bone(200.dp, 14.dp, 8.dp))
        Box(Modifier.bone(290.dp, 28.dp, 10.dp))
        HeroCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Box(Modifier.bone(150.dp, 52.dp, 16.dp))
                Box(Modifier.bone(84.dp, 16.dp, 8.dp))
            }
            Box(Modifier.height(14.dp))
            Box(Modifier.bone(null, 32.dp, 10.dp))
            Box(Modifier.height(14.dp))
            repeat(3) {
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.bone(36.dp, 36.dp, 12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.bone(96.dp, 12.dp, 6.dp))
                        Box(Modifier.bone(160.dp, 12.dp, 6.dp))
                    }
                    Box(Modifier.bone(28.dp, 14.dp, 7.dp))
                }
            }
        }
        SecondaryCard {
            Box(Modifier.bone(140.dp, 18.dp, 9.dp))
            Box(Modifier.height(14.dp))
            Box(Modifier.bone(null, 110.dp, 14.dp))
            Box(Modifier.height(14.dp))
            Box(Modifier.bone(220.dp, 14.dp, 7.dp))
        }
    }
}

private fun Modifier.dashed(color: Color, radius: Dp): Modifier = this.drawBehind {
    drawRoundRect(
        color = color, cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
    )
}
