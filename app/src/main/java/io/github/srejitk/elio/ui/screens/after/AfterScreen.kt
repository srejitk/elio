package io.github.srejitk.elio.ui.screens.after

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.*
import io.github.srejitk.elio.ui.components.OptionRow
import io.github.srejitk.elio.ui.screens.session.ConfirmDialog
import io.github.srejitk.elio.ui.state.AfterOutcome
import io.github.srejitk.elio.ui.state.AfterState
import io.github.srejitk.elio.ui.state.MeaningIcon
import io.github.srejitk.elio.ui.state.MeaningRowUi
import io.github.srejitk.elio.ui.state.RibbonSlice
import io.github.srejitk.elio.ui.state.SessionCost
import io.github.srejitk.elio.ui.state.TracePoint
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import kotlinx.coroutines.delay

/** Zone time as m:ss, or h:mm:ss past an hour; "5 s in zone 3" reads 0:05, never "0 min". */
internal fun zoneClock(sec: Int): String = elapsedClock(sec.toLong())

/** Activities offered when correcting a session, in picker order. */
internal val PICKABLE = listOf(Activity.WALK, Activity.RUN, Activity.TABLE_TENNIS, Activity.BADMINTON, Activity.STRENGTH, Activity.MEDITATION, Activity.OTHER)

/** Where the session sits on the day line; drawn only when given (the state has no session times yet). */
data class AfterScene(val startH: Float, val endH: Float, val nowH: Float, val bedLabel: String, val timeLabel: String)

/** The header keeps one line, so large text drops "Today · " first, then the " · strap" tail, rather than cut a time. */
internal fun headerDetail(line: String, fontScale: Float): String = when {
    fontScale >= 1.3f -> line.removePrefix("Today \u00b7 ").substringBefore(" \u00b7 strap")
    fontScale > 1.15f -> line.removePrefix("Today \u00b7 ")
    else -> line
}

/**
 * The After screen (round 6): close header, result hero, three stat tiles, heart rate with its zone lanes, today's bar and
 * what it means. [onChangeActivity], when given, adds "Change activity" to the header. [undoText] shows the end-session undo
 * toast above Done, draining over [undoSecondsLeft] (ticks itself from 5 when null). [removed] is the state after Undo:
 * "Session removed. It was never saved." with Restore ([onRestore], else [onUndo]). [scene] is kept for callers and unused.
 */
@Composable
fun AfterScreen(
    state: AfterState, onDelete: (() -> Unit)? = null, onChangeActivity: ((Activity) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") scene: AfterScene? = state.scene, undoText: String? = null, onUndo: () -> Unit = {},
    undoSecondsLeft: Int? = null, removed: Boolean = false, onRestore: (() -> Unit)? = null, onDone: () -> Unit,
) {
    val c = ElioTheme.colors
    var confirmDelete by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var ticking by remember(undoText) { mutableStateOf(5) }
    LaunchedEffect(undoText, undoSecondsLeft) {
        if (undoText != null && undoSecondsLeft == null) while (ticking > 0) { delay(1000); ticking-- }
    }
    val secondsLeft = undoSecondsLeft ?: ticking
    Box(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            ElioHeader(
                Format.activityName(state.activity), HeaderLead.CLOSE, onDone, Modifier.semantics { contentDescription = "Close, back to Now" },
                detail = state.sourceLine?.let { headerDetail(it, LocalDensity.current.fontScale) },
                trailing = {
                    if (onChangeActivity != null) {
                        Text(
                            stringResource(R.string.change_activity), style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text2,
                            modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { picking = true }
                                .padding(horizontal = 12.dp).wrapContentHeight(Alignment.CenterVertically),
                        )
                    }
                },
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val noHrOutcome = state.outcome == AfterOutcome.NO_HR
                if (noHrOutcome) NoHrResultHero(state, removed) else ResultHero(state, removed)
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val noHr = state.avgBpm == null && state.peakBpm == null
                    val sec = state.durationSec.takeIf { it > 0 } ?: ((state.durationMin ?: state.zoneMinutes.sum()) * 60)
                    val mod = Modifier.weight(1f).fillMaxHeight()
                    StatTile("Duration", if (sec > 0) zoneClock(sec) else "\u2014", mod)
                    StatTile("Average", state.avgBpm?.toString() ?: "\u2014", mod, unit = if (noHr || state.avgBpm == null) null else "bpm")
                    StatTile("Peak", state.peakBpm?.toString() ?: "\u2014", mod, unit = if (state.peakBpm == null) null else "bpm")
                }
                if (noHrOutcome) NoHrHeartRateCard(state) else HeartTraceCard(state)
                if (state.earlierPts != null || state.budgetPts != null) TodayWithSessionCard(state)
                val rows = state.meaning.ifEmpty { state.outlook.map { MeaningRowUi("What this means", it, MeaningIcon.MOON) } }
                if (rows.isNotEmpty()) MeaningCard(rows)
                if (onDelete != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { TextLink(stringResource(R.string.delete_session), { confirmDelete = true }) }
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) { ActionPill(stringResource(R.string.done), null, onDone) }
        }
        val snack = Modifier.align(Alignment.BottomCenter).padding(bottom = 92.dp)
        if (removed) ElioSnackbar(stringResource(R.string.session_removed_it_was_never_saved), stringResource(R.string.restore), onRestore ?: onUndo, snack)
        else if (undoText != null) UndoSnackbar(undoText, secondsLeft, onUndo, snack)
    }
    if (picking && onChangeActivity != null) {
        ActivityPicker(state.activity, onPick = { picking = false; if (it != state.activity) onChangeActivity(it) }, onDismiss = { picking = false })
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = "Delete this session?",
            text = "It is removed from Elio and Health Connect, and its points no longer count.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

private fun noHrMinutes(state: AfterState): Int? = state.durationMin?.takeIf { it > 0 }

private fun noHrRate(state: AfterState): String? {
    val min = noHrMinutes(state) ?: return null
    val rate = state.spentPts / min.toFloat()
    return if (rate % 1f == 0f) rate.toInt().toString() else Format.oneDecimal(rate)
}

private fun noHrNote(state: AfterState): String {
    val base = "No heart rate was recorded: the strap wasn\u2019t found and the watch had nothing for this time. Points are estimated from time"
    val min = noHrMinutes(state) ?: return "$base."
    val shown = noHrRate(state) ?: return "$base."
    return "$base, $shown a minute for ${state.activity.name.lowercase().replace('_', ' ')}."
}

private fun noHrLeftLine(state: AfterState): String? {
    val budget = state.budgetPts ?: state.cost?.dayPts ?: return null
    val earlier = state.earlierPts ?: state.cost?.earlierPts ?: 0
    val left = budget - earlier - state.spentPts
    return if (left >= 0) "${Format.count(left)} pts left today." else "${Format.count(-left)} pts past today."
}

/** No heart rate: the estimate in words, with "~" on the number and no zone ribbon. */
@Composable
private fun NoHrResultHero(state: AfterState, removed: Boolean) {
    val c = ElioTheme.colors
    val min = noHrMinutes(state)
    val rate = noHrRate(state)
    val line = if (min != null && rate != null) "Estimated from time: $min min at $rate a minute." else null
    val left = noHrLeftLine(state)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(c.okTint).padding(20.dp)
            .semantics { contentDescription = "Result" },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Eyebrow(if (removed) "Removed \u00b7 Restore keeps it" else "Saved \u00b7 points estimated", c.okInk)
        Text(state.title, style = EbType.heroHeadline, color = c.text1)
        Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            Text("~${Format.count(state.spentPts)}", style = EbType.numeralResult, color = c.text1, maxLines = 1, softWrap = false)
            Text(stringResource(R.string.pts), Modifier.padding(bottom = 6.dp), style = EbType.bodyLarge.copy(fontSize = 15.sp), color = c.text2Strong)
        }
        if (line != null || left != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (line != null) Text(line, style = EbType.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), color = c.text2Strong)
                if (left != null) Text(left, style = EbType.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), color = c.text2Strong)
            }
        }
    }
}

/** Heart-rate card without heart rate: the explanation only, no zone table. */
@Composable
private fun NoHrHeartRateCard(state: AfterState) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.heart_rate), Modifier.weight(1f), style = EbType.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = c.text1)
            Text(stringResource(R.string.coloured_by_zone), style = EbType.label, color = c.text2)
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.sunk).padding(14.dp)) {
            Text(noHrNote(state), style = EbType.body.copy(lineHeight = 20.sp), color = c.text2Strong)
        }
    }
}

@Composable
private fun ActivityPicker(current: Activity, onPick: (Activity) -> Unit, onDismiss: () -> Unit) {
    val c = ElioTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), style = EbType.caption, color = c.text2) }
        },
        title = { Text(stringResource(R.string.what_was_it), style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PICKABLE.forEach { a ->
                    OptionRow(Format.activityName(a), null, a == current, { onPick(a) }, colors = c.activity(a))
                }
            }
        },
        shape = RoundedCornerShape(28.dp),
        containerColor = c.card,
    )
}

object AfterSamples {
    private val zones = listOf(0 until 125, 125 until 137, 137 until 150, 150 until 162, 162..230)
    private val ranges = listOf("under 125", "125\u2013136", "137\u2013149", "150\u2013161", "162 and up")
    private const val PLAN = 280; private const val EARLIER = 313; private const val BUDGET = 900

    private fun zoneOf(b: Int): Int { val x = (b - 63) / 124.0; return if (x < .5) 1 else if (x < .6) 2 else if (x < .7) 3 else if (x < .8) 4 else 5 }
    private fun ppm(b: Double): Double { val x = ((b - 63) / 124.0).coerceIn(0.0, 1.0); return 4 * x * .64 * kotlin.math.exp(1.92 * x) }

    /**
     * One table-tennis session of the sample day (Mon 14 Dec): 313 pts earlier of a 900 budget, plan 280, from 20:00, a 40 s
     * strap gap at 14 min. [level] lifts or drops the whole trace; [hasHr] false is the no-heart-rate case.
     */
    private fun session(durMin: Int, level: Int, hasHr: Boolean): AfterState {
        val n = durMin * 3
        val samples: List<Int?> = (0 until n).map { i ->
            val tmin = i / 3.0; val warm = minOf(1.0, tmin / 4)
            val rally = kotlin.math.sin(i / 3.1) * 9 + kotlin.math.sin(i / 1.3) * 4
            val cool = if (tmin > durMin - 3) (tmin - (durMin - 3)) * 7 else 0.0
            if (!hasHr || (tmin >= 14 && tmin < 14 + 40 / 60.0)) null else Math.round(102 + warm * (40 + level) + rally * warm - cool).toInt()
        }
        val zoneSec = IntArray(5); var raw = 0.0; var sum = 0; var cnt = 0; var peak = 0; var gap = 0
        samples.forEach { b -> if (b == null) gap += 20 else { zoneSec[zoneOf(b) - 1] += 20; raw += ppm(b.toDouble()) / 3; sum += b; cnt++; peak = maxOf(peak, b) } }
        if (hasHr && gap > 0) raw += gap / 60.0 * ppm(sum / cnt.toDouble())
        val floor = durMin * ppm(63 + .35 * 124)
        val pts = if (hasHr) Math.round(maxOf(raw, floor)).toInt() else Math.round(durMin * 7.5).toInt()
        val left = BUDGET - EARLIER - pts; val over = pts - PLAN
        val hardSec = zoneSec.drop(2).sum(); val hardMin = Math.round(hardSec / 60.0).toInt(); val zoned = zoneSec.sum()
        val main = zoneSec.indices.maxBy { zoneSec[it] } + 1
        val tail = if (left > 0) " $left pts left today." else ""
        val line = when {
            left < 0 -> "That went ${-left} pts past today\u2019s budget. Keep the evening easy and sleep on time."
            !hasHr || zoned < durMin * 30 -> "Heart rate missed most of it, so these points are estimated from time.$tail"
            hardSec >= 600 -> "$hardMin min in zones 3\u20135 counts as a real effort.$tail"
            else -> (if (main <= 2) "Mostly zone $main, an easy load." else "Mostly zone $main.") + tail
        }
        val end = 20 * 60 + durMin; val late = 23 * 60 + 30 - end < 180
        val tomorrowEasy = EARLIER + pts >= BUDGET || hardMin >= 30
        val title = when {
            !hasHr -> "Table tennis done"
            over > 0 -> "$over past the plan. " + if (tomorrowEasy) "Easy tomorrow." else "Easy evening."
            pts < PLAN * .6 -> "An easy one. ${PLAN - pts} left in the plan."
            else -> "On plan. " + if (tomorrowEasy) "Easy tomorrow." else "Tomorrow is open."
        }
        val meaning = buildList {
            if (late && hardMin >= 10) add(MeaningRowUi("Tonight", "A hard effort this close to bed can keep your heart rate up. Cool down, and skip caffeine now.", MeaningIcon.HEART))
            else if (late) add(MeaningRowUi("Tonight", "You finished close to bed, but it was easy, so your sleep should be fine.", MeaningIcon.HEART))
            add(MeaningRowUi("Tonight", "Wind-down at 22:45. Lights out at 23:30 gives you 7h 20 before your 06:50 alarm.", MeaningIcon.MOON))
            add(MeaningRowUi("Tomorrow", if (tomorrowEasy) "You did a lot today, so keep tomorrow easy." else "Tomorrow is open.", MeaningIcon.SUN))
        }
        val endLabel = "%02d:%02d".format(end / 60, end % 60)
        return AfterState(
            Activity.TABLE_TENNIS, title, pts, if (over > 0) "of $PLAN pts" else "of $PLAN pts, ${maxOf(left, 0)} left today", zoneSec.map { it / 60 }, if (hasHr) peak else null,
            "$durMin min", emptyList(), canChangeActivity = true, sourceLine = "Today \u00b7 20:00\u2013$endLabel" + if (hasHr) " \u00b7 strap" else "",
            durationMin = durMin, avgBpm = if (cnt > 0) Math.round(sum / cnt.toDouble()).toInt() else null,
            zoneSecs = zoneSec.toList(), durationSec = durMin * 60, startLabel = "20:00", endLabel = endLabel, zoneBpm = zones,
            cost = SessionCost(BUDGET, EARLIER, emptyList(), line), traceBpm = samples, gapLabel = if (hasHr) "Strap gap \u00b7 40 s" else null,
            zoneRanges = ranges, earlierPts = EARLIER, budgetPts = BUDGET, meaning = meaning,
            outcome = when { !hasHr -> AfterOutcome.NO_HR; over > 0 -> AfterOutcome.OVER_PLAN; pts < PLAN * .6 -> AfterOutcome.EASY; else -> AfterOutcome.ON_PLAN },
        )
    }

    /** The cards test reads the average as 141. */
    val onPlan: AfterState by lazy { session(45, 4, true).copy(avgBpm = 141) }
    val overPlan: AfterState by lazy { session(50, 8, true) }
    val easy: AfterState by lazy { session(45, -16, true) }
    val noHr: AfterState by lazy { session(45, 4, false) }

    /** A bare state: every field after the required ones left at its default. */
    val tableTennis = AfterState(
        Activity.TABLE_TENNIS, "On plan. Easy tomorrow.", 548, "of 560 pts, 292 left today",
        listOf(6, 18, 22, 20, 9), 172, "1h 15 \u00b7 avg 148 bpm", listOf("Bed by 23:15 for 7h 30 of sleep.", "Easy tomorrow."), durationMin = 75, avgBpm = 148,
    )
}

@Preview(showBackground = true) @Composable private fun AfterLight() = ElioTheme(false) { AfterScreen(AfterSamples.onPlan) {} }

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun AfterDark() = ElioTheme(true) { AfterScreen(AfterSamples.onPlan) {} }

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun AfterEasyDark() = ElioTheme(true) { AfterScreen(AfterSamples.easy) {} }

@Preview(showBackground = true) @Composable private fun AfterNoHrLight() = ElioTheme(false) { AfterScreen(AfterSamples.noHr) {} }
