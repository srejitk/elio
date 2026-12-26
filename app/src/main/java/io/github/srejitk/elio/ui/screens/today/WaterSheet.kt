package io.github.srejitk.elio.ui.screens.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.AmountStepper
import io.github.srejitk.elio.ui.components.ChoiceChips
import io.github.srejitk.elio.ui.components.LogChip
import io.github.srejitk.elio.ui.components.LogSheetButtons
import io.github.srejitk.elio.ui.components.LogSheetHeader
import io.github.srejitk.elio.ui.components.TimeRow
import io.github.srejitk.elio.ui.components.TodayChips
import io.github.srejitk.elio.ui.state.WaterUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import java.time.Instant
import java.time.ZoneId

private val WaterDraftSaver = listSaver<WaterDraft, Long>(
    save = { listOf(it.ml.toLong(), it.atMs, it.editingAtMs ?: -1L) },
    restore = { WaterDraft(it[0].toInt(), it[1], it[2].takeIf { v -> v >= 0L }) },
)

/** One-screen water sheet: today's total and pace, drinks as chips, one amount for add and edit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaterSheet(
    water: WaterUi,
    onAdd: (ml: Int, atMs: Long) -> Unit,
    onEdit: (oldAtMs: Long, ml: Int, atMs: Long) -> Unit,
    onRemove: (atMs: Long) -> Unit,
    onDismiss: () -> Unit,
    unsynced: Set<Long> = emptySet(),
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
            WaterSheetContent(water, onAdd, onEdit, onRemove, onDismiss, unsynced, { System.currentTimeMillis() })
        }
    }
}

/** The sheet's rows without the window, so shots and previews can host it inline. */
@Composable
internal fun WaterSheetContent(
    water: WaterUi,
    onAdd: (ml: Int, atMs: Long) -> Unit,
    onEdit: (oldAtMs: Long, ml: Int, atMs: Long) -> Unit,
    onRemove: (atMs: Long) -> Unit,
    onDismiss: () -> Unit,
    unsynced: Set<Long> = emptySet(),
    nowMs: () -> Long = { System.currentTimeMillis() },
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val c = ElioTheme.colors
    val startedAt = rememberSaveable { nowMs() }
    var draft by rememberSaveable(stateSaver = WaterDraftSaver) { mutableStateOf(WaterSheetModel.start(startedAt)) }
    var picking by remember { mutableStateOf(false) }
    var pickNow by remember { mutableStateOf(startedAt) }
    var sent by remember { mutableStateOf(false) }

    val entries = remember(water.entries) { water.entries.sortedBy { it.atMs } }
    val chips = remember(entries, unsynced) {
        entries.map { LogChip(it.atMs, "${it.timeLabel} \u00b7 ${Format.count(it.ml)}", it.atMs in unsynced) }
    }
    val editingAt = draft.editingAtMs
    val editingEntry = editingAt?.let { at -> water.entries.firstOrNull { it.atMs == at } }
    val editingLabel = editingAt?.let { at -> editingEntry?.timeLabel ?: Format.time(Instant.ofEpochMilli(at), zone) }
    val clock = Format.time(Instant.ofEpochMilli(draft.atMs), zone)
    val timeText = if (!draft.editing && draft.atMs == startedAt) "Now \u00b7 $clock" else clock
    val primary = WaterSheetModel.primaryLabel(draft)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (draft.editing && editingLabel != null) {
            LogSheetHeader("Water", "Editing $editingLabel drink", rightAction = "Cancel",
                onRightAction = { draft = WaterSheetModel.start(startedAt); sent = false })
        } else {
            LogSheetHeader("Water", water.line)
        }
        Column(Modifier.fillMaxWidth()) {
            WaterBar(progress = water.progress, pace = paceFraction(startedAt, zone))
            if (water.hint.isNotEmpty()) {
                Text(water.hint, style = EbType.headerDetail, color = c.text2, modifier = Modifier.padding(top = 6.dp))
            }
        }
        TodayChips(
            chips = chips,
            selectedKey = draft.editingAtMs,
            emptyText = "Nothing yet today",
            onTap = { key ->
                entries.firstOrNull { it.atMs == key }?.let { entry ->
                    draft = WaterSheetModel.edit(entry)
                    sent = false
                }
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        AmountStepper(
            name = null,
            value = draft.ml,
            unit = "ml",
            step = 50,
            range = WaterSheetModel.ML_RANGE,
            onChange = { ml -> draft = WaterSheetModel.preset(draft, ml); sent = false },
        )
        ChoiceChips(
            labels = WaterSheetModel.PRESETS.map { Format.count(it) },
            selected = WaterSheetModel.PRESETS.indexOf(draft.ml).takeIf { it >= 0 },
            onPick = { i -> draft = WaterSheetModel.preset(draft, WaterSheetModel.PRESETS[i]); sent = false },
        )
        TimeRow(text = timeText, onClick = { pickNow = nowMs(); picking = true })
        if (draft.editing && editingAt != null) {
            LogSheetButtons(
                primary = primary,
                onPrimary = {
                    if (!sent) { sent = true; onEdit(editingAt, draft.ml, draft.atMs); onDismiss() }
                },
                deleteLabel = "Delete",
                onDelete = {
                    if (!sent) { sent = true; onRemove(editingAt); onDismiss() }
                },
            )
        } else {
            LogSheetButtons(
                primary = primary,
                onPrimary = {
                    if (!sent) { sent = true; onAdd(draft.ml, draft.atMs); onDismiss() }
                },
            )
        }
    }
    if (picking) {
        WaterTimeDialog(
            nowMs = pickNow,
            zone = zone,
            initialMs = draft.atMs,
            onPick = { atMs -> draft = draft.copy(atMs = atMs); picking = false },
            onDismiss = { picking = false },
        )
    }
}

/** The share of the waking day (06:00 to 24:00) that has passed: where the pace tick sits. */
private fun paceFraction(nowMs: Long, zone: ZoneId): Float {
    val t = Instant.ofEpochMilli(nowMs).atZone(zone)
    val min = t.hour * 60 + t.minute
    return ((min - 360f) / (1440f - 360f)).coerceIn(0f, 1f)
}

/** 6dp track with the teal fill and a 2dp pace tick that overhangs 3dp above and below. */
@Composable
private fun WaterBar(progress: Float, pace: Float) {
    val c = ElioTheme.colors
    BoxWithConstraints(Modifier.fillMaxWidth().height(6.dp)) {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.sunk)) {
            Box(
                Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp)).background(c.meditation.fill),
            )
        }
        Box(
            Modifier.offset(x = (maxWidth - 2.dp) * pace.coerceIn(0f, 1f), y = (-3).dp).width(2.dp).height(12.dp)
                .clip(RoundedCornerShape(1.dp)).background(c.meditation.ink),
        )
    }
}

/** Picks today's time up to now for a drink. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WaterTimeDialog(nowMs: Long, zone: ZoneId, initialMs: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val c = ElioTheme.colors
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val initial = Instant.ofEpochMilli(initialMs).atZone(zone)
    val tp = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    val picked = now.toLocalDate().atTime(tp.hour, tp.minute).atZone(zone).toInstant()
    val ok = !picked.isAfter(Instant.ofEpochMilli(nowMs))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.when_did_you_drink), style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(
                    state = tp,
                    colors = TimePickerDefaults.colors(
                        selectorColor = c.meditation.fill, clockDialSelectedContentColor = c.meditation.pillInk,
                        timeSelectorSelectedContainerColor = c.meditation.tint, timeSelectorSelectedContentColor = c.meditation.ink,
                    ),
                )
                if (!ok) {
                    Text(
                        "That is ahead of now, ${Format.time(Instant.ofEpochMilli(nowMs), zone)}. Pick a time up to now.",
                        style = EbType.body, color = c.text2,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (ok) onPick(picked.toEpochMilli()) }, enabled = ok) {
                Text(stringResource(R.string.set), style = EbType.caption.copy(fontWeight = FontWeight.Bold), color = if (ok) c.meditation.ink else c.text2)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), style = EbType.caption, color = c.text2) }
        },
        shape = RoundedCornerShape(28.dp),
        containerColor = c.card,
    )
}
