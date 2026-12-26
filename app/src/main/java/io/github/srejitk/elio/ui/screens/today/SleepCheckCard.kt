package io.github.srejitk.elio.ui.screens.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.SmallPill
import io.github.srejitk.elio.ui.components.TintPill
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.SleepCheckUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/** The hours a night can be entered as, in minutes: 0.5 h steps from 0.5 h to 10 h. */
internal val SLEEP_ENTRY_MIN: List<Int> = (1..20).map { it * 30 }

/** 30 -> "0.5 h", 60 -> "1 h", 450 -> "7.5 h". */
internal fun hoursLabel(min: Int): String = if (min % 60 == 0) "${min / 60} h" else "${min / 60}.5 h"

/**
 * Asks about a night with no recorded sleep that Elio is counting as a night awake: [onStayedUp] says it was, and
 * "I slept…" opens the hours picker, then calls [onSlept] with the minutes.
 */
@Composable
fun SleepCheckCard(check: SleepCheckUi, onStayedUp: () -> Unit, onSlept: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    var picking by remember { mutableStateOf(false) }
    SecondaryCard(modifier.testTag("sleepCheck")) {
        Text(check.title, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
        Text(check.body, style = EbType.body, color = c.text2)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallPill(stringResource(R.string.stayed_up), onStayedUp)
            TintPill(stringResource(R.string.i_slept), null, c.sleep, { picking = true })
        }
    }
    if (picking) SleepHoursSheet(onSave = { picking = false; onSlept(it) }, onDismiss = { picking = false })
}

/** A sheet to say how long you slept: pick 0.5 h to 10 h, then Save calls [onSave] once with the minutes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepHoursSheet(onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ElioTheme.colors.base,
    ) { SleepHoursContent(onSave) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SleepHoursContent(onSave: (Int) -> Unit) {
    val c = ElioTheme.colors
    var picked by remember { mutableStateOf<Int?>(null) }
    // one save per sheet: a second tap on the pill does nothing
    var sent by remember { mutableStateOf(false) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().testTag("sleepHours"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text(stringResource(R.string.last_night), style = EbType.caption, color = c.text2)
            Text(stringResource(R.string.how_long_did_you_sleep), style = EbType.title, color = c.text1)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SLEEP_ENTRY_MIN.forEach { m -> HoursChip(hoursLabel(m), picked == m) { picked = m } }
        }
        Text(stringResource(R.string.counts_in_elio_only_nothing_is_written), style = EbType.caption, color = c.text2)
        ActionPill(
            picked?.let { "Save, ${hoursLabel(it)}" } ?: "Save",
            onClick = { picked?.let { if (!sent) { sent = true; onSave(it) } } },
            enabled = picked != null && !sent, activity = null,
        )
        Box(Modifier.padding(bottom = 12.dp))
    }
}

/** Radio-style chip: sleep tint and ring when selected, reserve outline otherwise. 48dp target. */
@Composable
private fun HoursChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(999.dp)
    val surface = if (selected) Modifier.background(c.sleep.tint, shape).border(BorderStroke(1.5.dp, c.sleep.fill), shape)
    else Modifier.border(BorderStroke(1.dp, c.reserve), shape)
    Box(
        Modifier.heightIn(min = 48.dp).clip(shape).then(surface).pressClickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = if (selected) c.sleep.ink else c.text1)
    }
}
