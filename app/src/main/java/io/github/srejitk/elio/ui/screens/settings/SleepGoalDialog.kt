package io.github.srejitk.elio.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.TextLink
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import java.time.LocalTime

/** "23:30" for a goal time. */
internal fun goalClock(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

/** The Settings row value: "23:30 to 07:30", or "Off". */
internal fun goalLine(bed: LocalTime?, wake: LocalTime?) =
    if (bed != null && wake != null) "${goalClock(bed)} to ${goalClock(wake)}" else "Off"

/** A dialog card: radius 28, card fill, 1dp ring, padding 24. */
@Composable
private fun DialogCard(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(24.dp)) { content() }
    }
}

/** The sleep family's primary pill: 56 dp, fully round. */
@Composable
private fun SleepPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Box(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(50)).background(c.sleep.fill)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = EbType.button, color = c.sleep.pillInk, textAlign = TextAlign.Center) }
}

/**
 * The sleep goal editor: a Bed and a Wake time, saved together by [onSave]. [onClear] shows only when a goal is on
 * ([bed] and [wake] both set). Each time opens a clock picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepGoalDialog(
    bed: LocalTime?, wake: LocalTime?, onSave: (LocalTime, LocalTime) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit,
) {
    val c = ElioTheme.colors
    var draftBed by remember { mutableStateOf(bed ?: LocalTime.of(23, 30)) }
    var draftWake by remember { mutableStateOf(wake ?: LocalTime.of(7, 30)) }
    var picking by remember { mutableStateOf<String?>(null) }
    val which = picking
    if (which != null) {
        val start = if (which == "bed") draftBed else draftWake
        val state = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
        DialogCard({ picking = null }) {
            Text(if (which == "bed") "Bed time" else "Wake time", style = EbType.title, color = c.sleep.ink)
            Box(Modifier.padding(top = 16.dp).align(Alignment.CenterHorizontally)) {
                TimePicker(
                    state,
                    colors = TimePickerDefaults.colors(
                        selectorColor = c.sleep.fill, clockDialSelectedContentColor = c.sleep.pillInk,
                        timeSelectorSelectedContainerColor = c.sleep.tint, timeSelectorSelectedContentColor = c.sleep.ink,
                    ),
                )
            }
            SleepPill("OK", {
                val t = LocalTime.of(state.hour, state.minute)
                if (which == "bed") draftBed = t else draftWake = t
                picking = null
            }, Modifier.padding(top = 16.dp).testTag("goalPickerOk"))
            TextLink(stringResource(R.string.back), { picking = null }, Modifier.align(Alignment.CenterHorizontally))
        }
        return
    }
    DialogCard(onDismiss) {
        Text(stringResource(R.string.sleep_goal), style = EbType.title, color = c.sleep.ink)
        Text(stringResource(R.string.elio_plans_every_night_toward_this_not), style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 8.dp))
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GoalTimeRow("Bed", draftBed, "goalBedRow") { picking = "bed" }
            GoalTimeRow("Wake", draftWake, "goalWakeRow") { picking = "wake" }
        }
        SleepPill("Save", { onSave(draftBed, draftWake); onDismiss() }, Modifier.padding(top = 24.dp).testTag("goalSave"))
        if (bed != null && wake != null) {
            TextLink(stringResource(R.string.clear_goal), { onClear(); onDismiss() }, Modifier.align(Alignment.CenterHorizontally).testTag("goalClear"))
        }
        TextLink(stringResource(R.string.cancel), onDismiss, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun GoalTimeRow(label: String, time: LocalTime, tag: String, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp)).background(c.sleep.tint)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = EbType.rowTitle, color = c.sleep.ink)
        Text(goalClock(time), style = EbType.rowTitle.copy(fontFeatureSettings = "tnum"), color = c.sleep.ink)
    }
}
