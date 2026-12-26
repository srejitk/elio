package io.github.srejitk.elio.ui.screens.energy

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.AmountStepper
import io.github.srejitk.elio.ui.components.ChoiceChips
import io.github.srejitk.elio.ui.components.LogChip
import io.github.srejitk.elio.ui.components.LogSheetButtons
import io.github.srejitk.elio.ui.components.LogSheetHeader
import io.github.srejitk.elio.ui.components.TimeRow
import io.github.srejitk.elio.ui.components.TodayChips
import io.github.srejitk.elio.ui.state.CoffeePreset
import io.github.srejitk.elio.ui.state.LogCoffeeState
import io.github.srejitk.elio.ui.state.LoggedDoseUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private val MG_RANGE = 5..500
private const val MG_STEP = 5

/** A clock time resolved to a real moment on the logical day. */
internal sealed interface Pick {
    data class Ok(val at: Instant) : Pick

    /** Later than now: nothing can be logged ahead of time. */
    data object Future : Pick

    /** Before the earliest moment that can be logged. */
    data object TooOld : Pick
}

/** Longest look-back for a logged dose. */
internal val MAX_BACK: Duration = Duration.ofHours(24)

/** Earliest loggable moment: the logical day's start, but never more than [MAX_BACK] before [now]. */
internal fun windowStart(dayStartMs: Long, now: Instant): Instant =
    maxOf(Instant.ofEpochMilli(dayStartMs), now.minus(MAX_BACK))

/**
 * The moment [hour]:[minute] means on the logical day: today's, or else the previous evening's when today's is still
 * ahead (at 01:00, 23:30 is yesterday's). Anything ahead of [now] or before [windowStart] is rejected.
 */
internal fun resolvePick(hour: Int, minute: Int, now: Instant, zone: ZoneId, windowStart: Instant): Pick {
    val time = LocalTime.of(hour, minute)
    val today = now.atZone(zone).toLocalDate()
    val todayAt = today.atTime(time).atZone(zone).toInstant()
    if (!todayAt.isAfter(now)) return if (todayAt.isBefore(windowStart)) Pick.TooOld else Pick.Ok(todayAt)
    val before = today.minusDays(1).atTime(time).atZone(zone).toInstant()
    return if (before.isBefore(windowStart)) Pick.Future else Pick.Ok(before)
}

/** Whole minutes from [at] to [now], never negative. */
internal fun minutesBetween(at: Instant, now: Instant): Int = Duration.between(at, now).toMinutes().toInt().coerceAtLeast(0)

private fun clockOf(at: Instant, zone: ZoneId) = Format.time(at, zone)
private fun isYesterday(at: Instant, now: Instant, zone: ZoneId) = at.atZone(zone).toLocalDate() != now.atZone(zone).toLocalDate()

/** "10:40" or "23:30 yesterday". */
internal fun momentText(at: Instant, now: Instant, zone: ZoneId): String =
    clockOf(at, zone) + if (isYesterday(at, now, zone)) " yesterday" else ""

/** The line under the time picker: what the time means, or why it cannot be set. */
internal fun pickNote(p: Pick, now: Instant, zone: ZoneId, windowStart: Instant): String = when (p) {
    is Pick.Ok -> {
        val ago = minutesBetween(p.at, now)
        "${if (isYesterday(p.at, now, zone)) "Yesterday" else "Today"} ${clockOf(p.at, zone)}, ${if (ago <= 0) "just now" else agoLabel(ago)}."
    }
    Pick.Future -> "That is ahead of now, ${clockOf(now, zone)}. Pick a time up to now."
    Pick.TooOld -> "That is too long ago. You can log from ${momentText(windowStart, now, zone)}."
}

/** "Now", "30 min ago", "2 h ago", "1h 15 ago". */
internal fun agoLabel(min: Int): String = when {
    min <= 0 -> "Now"
    min < 60 -> "$min min ago"
    min % 60 == 0 -> "${min / 60} h ago"
    else -> "${Format.duration(min)} ago"
}

/** Minutes since midnight as "HH:mm". */
internal fun clockText(min: Int): String = "%02d:%02d".format(min.coerceAtLeast(0) / 60 % 24, min.coerceAtLeast(0) % 60)

/** Caffeine already in the body, for the preview under the drink choice. Hours are clock hours; past 24 means after midnight. */
data class CoffeeForecast(
    val doses: List<Pair<Float, Int>>, val safeMg: Float, val startHour: Float, val bedHour: Float, val halfLifeHours: Float = 5f,
    /** The bed time as "HH:mm", exact to the minute. */
    val bedLabel: String = "",
)

/** Caffeine in the body at [t] hours from one [mg] dose taken at [at]: half an hour to absorb, then half-life decay. */
internal fun doseAt(t: Float, at: Float, mg: Int, halfLife: Float): Float {
    if (t < at) return 0f
    val ramp = ((t - at) / 0.5f).coerceAtMost(1f)
    return ramp * mg * Math.pow(0.5, ((t - at) / halfLife).toDouble()).toFloat()
}

internal fun CoffeeForecast.level(t: Float, extra: Pair<Float, Int>?): Float =
    (doses + listOfNotNull(extra)).sumOf { doseAt(t, it.first, it.second, halfLifeHours).toDouble() }.toFloat()

/** True when the clear point sits in the right third of the plot, so "Sleep-safe" moves to the left end. */
internal fun sleepSafeAtStart(dotAt: Float?, start: Float, end: Float): Boolean = dotAt != null && (dotAt - start) / (end - start) > 2f / 3f

/** Time between clearing and bed, written like every other duration: "45 min", "4h 05". */
internal fun gap(min: Int): String = Format.duration(min)

private fun hourText(h: Float): String {
    val m = Math.round(h * 60) % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}

private data class CoffeeDraft(val mg: Int, val picked: String?, val atMs: Long?, val editingAtMs: Long?) {
    val editing: Boolean get() = editingAtMs != null
}

private val CoffeeDraftSaver = listSaver<CoffeeDraft, Any>(
    save = { listOf(it.mg, it.picked ?: "", it.atMs ?: -1L, it.editingAtMs ?: -1L) },
    restore = {
        CoffeeDraft(
            mg = it[0] as Int,
            picked = (it[1] as String).takeIf { s -> s.isNotEmpty() },
            atMs = (it[2] as Long).takeIf { v -> v >= 0L },
            editingAtMs = (it[3] as Long).takeIf { v -> v >= 0L },
        )
    },
)

private fun startDraft(presets: List<CoffeePreset>, initialMg: Int, initialAtMs: Long?): CoffeeDraft {
    val preset = presets.firstOrNull { it.mg == initialMg } ?: presets.firstOrNull()
    return CoffeeDraft(preset?.mg ?: initialMg.coerceIn(MG_RANGE), preset?.label, initialAtMs, null)
}

private fun editDraft(dose: LoggedDoseUi, presets: List<CoffeePreset>): CoffeeDraft {
    val picked = dose.drink.takeIf { n -> CoffeeSheetModel.nameFor(dose.mg, presets, n) != "Custom" }
    return CoffeeDraft(dose.mg.coerceIn(MG_RANGE), picked, dose.atMs, dose.atMs)
}

private fun dosesLine(doses: List<LoggedDoseUi>): String = when {
    doses.isEmpty() -> "None yet today"
    doses.size == 1 -> "1 ${doses[0].drink.lowercase()} \u00b7 ${doses[0].mg} mg"
    else -> "${doses.size} drinks \u00b7 ${doses.sumOf { it.mg }} mg"
}

/** Log sheet: today's caffeine curve, drinks as chips, and one amount and time for adding and editing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogCoffeeSheet(
    state: LogCoffeeState, onLog: (mg: Int, minutesAgo: Int) -> Unit, onDismiss: () -> Unit, now: () -> Instant = Instant::now,
    forecast: CoffeeForecast? = state.forecast,
    doses: List<LoggedDoseUi> = emptyList(),
    onEdit: (oldAtMs: Long, mg: Int, atMs: Long) -> Unit = { _, _, _ -> },
    onRemove: (atMs: Long) -> Unit = {},
) {
    val c = ElioTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = c.scrim,
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(c.text3.copy(alpha = 0.6f)),
            )
            LogCoffeeContent(state, onLog, now, forecast, onDismiss, doses = doses, onEdit = onEdit, onRemove = onRemove)
        }
    }
}

@Composable
internal fun LogCoffeeContent(
    state: LogCoffeeState, onLog: (mg: Int, minutesAgo: Int) -> Unit, now: () -> Instant = Instant::now,
    forecast: CoffeeForecast? = null, onCancel: () -> Unit = {},
    initialMg: Int = 95, initialAt: Instant? = null,
    doses: List<LoggedDoseUi> = emptyList(),
    onEdit: (oldAtMs: Long, mg: Int, atMs: Long) -> Unit = { _, _, _ -> },
    onRemove: (atMs: Long) -> Unit = {},
) {
    val c = ElioTheme.colors
    val presets = state.presets
    val zone = state.zone
    var draft by rememberSaveable(stateSaver = CoffeeDraftSaver) {
        mutableStateOf(startDraft(presets, initialMg, initialAt?.toEpochMilli()))
    }
    var tick by remember { mutableStateOf(now()) }
    var picking by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }

    val entries = remember(doses) { doses.sortedBy { it.atMs } }
    val chips = remember(entries) {
        entries.map { LogChip(it.atMs, "${it.timeLabel} \u00b7 ${it.drink} ${it.mg}", false) }
    }
    val editingAt = draft.editingAtMs
    val editingDose = editingAt?.let { at -> entries.firstOrNull { it.atMs == at } }
    val editingLabel = editingAt?.let { at -> editingDose?.timeLabel ?: clockOf(Instant.ofEpochMilli(at), zone) }
    val name = CoffeeSheetModel.nameFor(draft.mg, presets, draft.picked)
    val selectedChip = presets.indexOfFirst { it.label == draft.picked && it.mg == draft.mg }.takeIf { it >= 0 }
    val atInstant = draft.atMs?.let { Instant.ofEpochMilli(it) } ?: tick
    val earliest = windowStart(state.dayStartMs, tick)
    val timeText = if (!draft.editing && draft.atMs == null) "Now \u00b7 ${clockOf(tick, zone)}" else momentText(atInstant, tick, zone)
    val shown = if (forecast != null && draft.editing && editingAt != null) {
        val oldHour = CoffeeSheetModel.forecastHour(Instant.ofEpochMilli(editingAt), tick, zone)
        CoffeeSheetModel.withoutDose(forecast, oldHour, editingDose?.mg ?: initialMg)
    } else forecast
    val pending = when {
        shown == null -> null
        draft.editing -> CoffeeSheetModel.forecastHour(atInstant, tick, zone) to draft.mg
        else -> hourOf(atInstant, zone) to draft.mg
    }
    val verdict = shown?.let { CoffeeSheetModel.verdict(it, pending) }
    val primary = CoffeeSheetModel.primaryLabel(name, draft.mg, verdict?.caution == true, draft.editing)
    val chipScroll = rememberScrollState()

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (draft.editing && editingLabel != null) {
            LogSheetHeader(
                "Caffeine", "Editing $editingLabel drink", rightAction = "Cancel",
                onRightAction = {
                    tick = now()
                    draft = startDraft(presets, initialMg, null)
                    sent = false
                },
            )
        } else {
            LogSheetHeader("Caffeine", dosesLine(entries))
        }
        if (shown != null) {
            Column(Modifier.fillMaxWidth()) {
                CaffeineStrip(shown, hourOf(tick, zone), pending)
                if (verdict != null) {
                    Text(
                        verdict.text,
                        Modifier.padding(top = 4.dp),
                        style = EbType.headerDetail,
                        color = if (verdict.caution) c.caffeine.line else c.text2,
                    )
                }
            }
        }
        TodayChips(
            chips = chips,
            selectedKey = draft.editingAtMs,
            emptyText = "Nothing yet today",
            onTap = { key ->
                entries.firstOrNull { it.atMs == key }?.let { entry ->
                    draft = editDraft(entry, presets)
                    sent = false
                }
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Column(Modifier.fillMaxWidth()) {
            Text(
                name, Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = EbType.eyebrow, color = c.text2,
            )
            AmountStepper(
                name = name,
                value = draft.mg,
                unit = "mg",
                step = MG_STEP,
                range = MG_RANGE,
                onChange = { mg -> draft = draft.copy(mg = mg); sent = false },
            )
        }
        Box(Modifier.fillMaxWidth().horizontalScroll(chipScroll)) {
            ChoiceChips(
                labels = presets.map { it.label },
                selected = selectedChip,
                onPick = { i ->
                    val preset = presets[i]
                    draft = draft.copy(mg = preset.mg, picked = preset.label)
                    sent = false
                },
            )
        }
        TimeRow(text = timeText, onClick = { tick = now(); picking = true })
        if (draft.editing && editingAt != null) {
            LogSheetButtons(
                primary = primary,
                onPrimary = {
                    val n = now(); tick = n
                    val whenAt = draft.atMs?.let { Instant.ofEpochMilli(it) } ?: n
                    if (!sent && !whenAt.isBefore(windowStart(state.dayStartMs, n))) {
                        sent = true
                        onEdit(editingAt, draft.mg, whenAt.toEpochMilli())
                        onCancel()
                    }
                },
                deleteLabel = "Delete",
                onDelete = {
                    if (!sent) {
                        sent = true
                        onRemove(editingAt)
                        onCancel()
                    }
                },
            )
        } else {
            LogSheetButtons(
                primary = primary,
                onPrimary = {
                    val n = now(); tick = n
                    val whenAt = draft.atMs?.let { Instant.ofEpochMilli(it) } ?: n
                    if (!sent && !whenAt.isBefore(windowStart(state.dayStartMs, n))) {
                        sent = true
                        onLog(draft.mg, minutesBetween(whenAt, n))
                        onCancel()
                    }
                },
            )
        }
    }
    if (picking) {
        PickTimeDialog(
            tick, zone, earliest, atInstant,
            onPick = { t ->
                val n = now(); tick = n
                val pickedMs = t.toEpochMilli()
                draft = draft.copy(atMs = if (!draft.editing && minutesBetween(t, n) == 0) null else pickedMs)
                sent = false
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

private fun hourOf(at: Instant, zone: ZoneId): Float = at.atZone(zone).let { it.hour + it.minute / 60f }

/**
 * 24-hour time picker for the logical day: a clock time means today's, or last evening's when today's is still ahead.
 * Times after [now] cannot be set. Calls [onPick] with the moment.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickTimeDialog(now: Instant, zone: ZoneId, earliest: Instant, initial: Instant, onPick: (Instant) -> Unit, onDismiss: () -> Unit) {
    val c = ElioTheme.colors
    val start = initial.atZone(zone)
    val tp = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute, is24Hour = true)
    val pick = resolvePick(tp.hour, tp.minute, now, zone, earliest)
    val ok = (pick as? Pick.Ok)?.at
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { ok?.let(onPick) }, enabled = ok != null) {
                Text(stringResource(R.string.set), style = EbType.caption.copy(fontWeight = FontWeight.Bold), color = if (ok != null) c.caffeine.ink else c.text2)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), style = EbType.caption, color = c.text2) }
        },
        title = { Text(stringResource(R.string.when_did_you_have_it), style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = tp, colors = TimePickerDefaults.colors(selectorColor = c.caffeine.fill, clockDialSelectedContentColor = c.caffeine.pillInk, timeSelectorSelectedContainerColor = c.caffeine.tint, timeSelectorSelectedContentColor = c.caffeine.ink))
                Text(pickNote(pick, now, zone, earliest), style = EbType.body, color = c.text2)
            }
        },
        shape = RoundedCornerShape(28.dp),
        containerColor = c.card,
    )
}
