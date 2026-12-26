package io.github.srejitk.elio.ui.screens.you

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.ListCard
import io.github.srejitk.elio.ui.components.StatTile
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.screens.settings.appearanceName
import io.github.srejitk.elio.ui.screens.settings.drinksLine
import io.github.srejitk.elio.ui.screens.settings.goalLine
import io.github.srejitk.elio.ui.state.BodyState
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/**
 * The You tab: four body tiles, then Your plan / Devices / App and a More group, so every row Settings offers stays
 * one tap away. Row keys are the `kind` strings Settings passes to onOpen ("sleepGoal" opens the sleep-goal dialog).
 */
@Composable
fun YouScreen(settings: SettingsState, body: BodyState, onOpen: (String) -> Unit, onAppearance: () -> Unit, onOpenZepp: () -> Unit) {
    val c = ElioTheme.colors
    val p = settings.profile
    fun row(label: String, kind: String, value: String? = null, sub: String? = null) =
        @Composable { YouRow(label, sub, value, Modifier.testTag("you_$kind")) { onOpen(kind) } }

    val resting = body.tiles.firstOrNull { it.label.startsWith("Resting") }
    val weight = body.metrics?.weight?.split(" ", limit = 2)
    val vo2 = body.vo2
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.padding(top = 16.dp, bottom = 4.dp)) {
                Text(stringResource(R.string.you), style = EbType.pageTitle, color = c.text1)
                Text(stringResource(R.string.your_body_your_plan_your_settings), style = EbType.body, color = c.text2)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // BodyState carries no resting-heart baseline range or 30-day weight change, so those two tiles show no note
                StatTile("Resting heart", resting?.value ?: "\u2014", Modifier.weight(1f).testTag("you_tile_resting"), resting?.unit?.ifEmpty { null })
                StatTile("Weight", weight?.getOrNull(0) ?: "\u2014", Modifier.weight(1f).testTag("you_tile_weight"), weight?.getOrNull(1))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Sleep need", settings.sleepNeedValue.ifEmpty { "\u2014" }, Modifier.weight(1f).testTag("you_tile_need"),
                    note = settings.sleepNeedNote.ifEmpty { null })
                StatTile("VO2 max", vo2?.value ?: "\u2014", Modifier.weight(1f).testTag("you_tile_vo2"), vo2?.unit?.ifEmpty { null },
                    note = if (vo2 == null) "One 20-min run sets it" else vo2.note.ifEmpty { null }, noteColor = c.activity(Activity.WALK).ink)
            }
            // SettingsState holds no daily points budget, so the "Daily points" row is omitted
            ListCard(stringResource(R.string.your_plan_what_elio_coaches_you_towards)) {
                row("Sleep window", "sleepGoal", goalLine(p.goalBed, p.targetWake).replace(" to ", " \u2013 "), "Bed and alarm. Wind-down starts 45 min before.")()
                row("Caffeine", "caffeine", settings.caffeineLine)()
                row("Water", "water", settings.waterLine, "32 ml per kg, paced until 3 h before bed")()
            }
            ListCard(stringResource(R.string.devices)) {
                row("Health Connect", "hc", sub = settings.hcLine)()
                YouRow(stringResource(R.string.open_zepp), null, null, Modifier.testTag("you_zepp"), Icons.AutoMirrored.Filled.OpenInNew, onOpenZepp)
            }
            ListCard(stringResource(R.string.app)) {
                YouRow(stringResource(R.string.appearance), stringResource(R.string.tap_to_switch), appearanceName(settings.appearance), Modifier.testTag("you_appearance"), onClick = onAppearance)
                row("Reminders", "nudges", settings.nudgesLine.ifEmpty { null }, "Wind-down, sessions, weekly review")()
                row("Your data", "backup", sub = "Export or import a backup")()
            }
            ListCard(stringResource(R.string.more)) {
                row("Wake up at", "wake", settings.wakeLine.ifEmpty { p.targetWake?.toString() ?: "Usual \u00b7 ${settings.learnedWake}" })()
                row("Sleep need", "sleepNeed", settings.sleepNeedValue.ifEmpty { null })()
                row("Height, weight & waist", "height")()
                row("Drinks", "drinks", drinksLine(p.drinks.size))()
                row("Wind-down reminder", "reminder", settings.reminderLine.substringBefore(" before"))()
                row("All settings", "settings", sub = "Toggles, backup, version")()
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** A You row: label and wrapping hint on the left, the value on the same line at the right, then the chevron (or [icon]). */
@Composable
private fun YouRow(label: String, hint: String?, value: String?, modifier: Modifier, icon: ImageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Column(modifier.fillMaxWidth().pressClickable(role = Role.Button, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = EbType.rowTitle, color = c.text1)
                if (hint != null) Text(hint, style = EbType.axis.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal), color = c.text2)
            }
            if (value != null) Text(value, style = EbType.caption.copy(fontSize = 15.sp), color = c.text2, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 12.dp))
            Icon(icon, null, tint = c.text2, modifier = Modifier.padding(start = 8.dp).size(16.dp))
        }
    }
}
