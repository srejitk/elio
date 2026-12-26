package io.github.srejitk.elio.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.data.Hydration
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.ListCard
import io.github.srejitk.elio.ui.components.ListRow
import io.github.srejitk.elio.ui.components.LocalFeedback
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.SectionTitle
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.screens.session.ConfirmDialog
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

@Composable
internal fun Eyebrow(text: String) = SectionTitle(text, Modifier.padding(top = 8.dp))

@Composable
internal fun Headline(text: String) =
    Text(text, style = EbType.title, color = ElioTheme.colors.text1, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))

@Composable
internal fun Section(label: String) =
    SectionTitle(label, Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp))

@Composable
internal fun Line(title: String, value: String?, onClick: (() -> Unit)?, tag: String, trailing: @Composable (() -> Unit)? = null) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(tag)
            .then(if (onClick != null) Modifier.pressClickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = EbType.rowTitle, color = c.text1, modifier = Modifier.weight(1f))
        if (value != null) Text(value, style = EbType.body, color = c.text2)
        if (trailing != null) Box(Modifier.padding(start = 12.dp)) { trailing() }
    }
}

/**
 * A switch row with its muted [sub] under it, laid out like every other row of a [ListCard]: no extra side padding (the card
 * already has it) and the same 1dp divider above (clipped when it is the first row).
 */
@Composable
private fun ToggleLine(label: String, sub: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().testTag(tag)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        io.github.srejitk.elio.ui.components.SwitchRow(label, checked, onChange)
        Text(sub, style = EbType.body, color = c.text2, modifier = Modifier.padding(bottom = 12.dp))
    }
}

@Composable
private fun Chevron() = Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = ElioTheme.colors.text2)

@Composable
fun SettingsScreen(
    state: SettingsState, onBack: () -> Unit, onOpen: (String) -> Unit, onOpenZepp: () -> Unit, onSounds: (Boolean) -> Unit = {}, onEveningReview: (Boolean) -> Unit = {},
    onSleepGoal: (java.time.LocalTime?, java.time.LocalTime?) -> Unit = { _, _ -> },
    /** Whether Elio listens to the strap all day; null hides the row. */
    strapLive: Boolean? = null, onStrapLive: (Boolean) -> Unit = {},
    onHabitLog: (Boolean) -> Unit = {},
    /** Save and restore a backup file; null hides the card. */
    onExport: (() -> Unit)? = null, onImport: (() -> Unit)? = null,
) {
    val c = ElioTheme.colors
    val context = LocalContext.current
    // the installed versionName when the package can be read, else the builder's fallback
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: state.version
    }
    fun row(label: String, tag: String, kind: String, value: String? = null, sub: String? = null, leading: androidx.compose.ui.graphics.vector.ImageVector? = null) =
        @Composable { ListRow(label, sub = sub, value = value, chevron = true, leading = leading, onClick = { onOpen(kind) }, modifier = Modifier.testTag(tag)) }
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.settings), HeaderLead.BACK, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ListCard {
                row("Health Connect", "row_hc", "hc", sub = state.hcLine,
                    leading = if (state.hcLine.startsWith("Synced")) io.github.srejitk.elio.ui.components.Glyphs.checkCircle else null)()
            }
            var goalOpen by remember { mutableStateOf(false) }
            if (goalOpen) {
                val p = state.profile
                SleepGoalDialog(p.goalBed.takeIf { p.goalOn }, p.targetWake.takeIf { p.goalOn },
                    { b, w -> onSleepGoal(b, w) }, { onSleepGoal(null, null) }, { goalOpen = false })
            }
            ListCard(stringResource(R.string.plan)) {
                ListRow(stringResource(R.string.sleep_goal), sub = stringResource(R.string.bed_and_wake_times_elio_plans_toward), value = goalLine(state.profile.goalBed, state.profile.targetWake),
                    chevron = true, onClick = { goalOpen = true }, modifier = Modifier.testTag("row_sleepGoal"))
                row("Wake up at", "row_wake", "wake",
                    state.wakeLine.ifEmpty { state.profile.targetWake?.toString() ?: "Usual \u00b7 ${state.learnedWake}" })()
                row("Sleep need", "row_sleepNeed", "sleepNeed", state.sleepNeedLine)()
                row("Caffeine", "row_caffeine", "caffeine", state.caffeineLine)()
                row("Drinks", "row_drinks", "drinks", drinksLine(state.profile.drinks.size))()
                row("Water goal", "row_water", "water", state.waterLine)()
                row("Wind-down reminder", "row_reminder", "reminder", state.reminderLine)()
                if (state.profile.windDownReminder) {
                    ToggleLine(stringResource(R.string.evening_review), stringResource(R.string.label_todays_moments_before_you_wind_down), state.profile.eveningReview, "row_eveningReview", onEveningReview)
                }
                ToggleLine(stringResource(R.string.habit_question), stringResource(R.string.asks_on_now_about_yesterdays_alcohol_late), state.profile.habitLog, "row_habitLog", onHabitLog)
                row("Nudges", "row_nudges", "nudges", state.nudgesLine.ifEmpty { null })()
            }
            ListCard(stringResource(R.string.body)) {
                val p = state.profile
                val sub = listOfNotNull(p.heightCm?.let { "${it.toInt()} cm" }, p.weightKg.let { "${fmtCm(it)} kg" }).joinToString(", ")
                row("Height, weight & waist", "row_height", "height", sub = sub.ifEmpty { null })()
            }
            if (strapLive != null) {
                ListCard(stringResource(R.string.heart_rate)) {
                    ToggleLine(
                        stringResource(R.string.live_heart_rate_from_strap), stringResource(R.string.elio_listens_to_your_strap_all_day),
                        strapLive, "row_strapLive", onStrapLive,
                    )
                }
            }
            ListCard(stringResource(R.string.display)) {
                row("Appearance", "row_appearance", "appearance", appearanceName(state.appearance))()
                ToggleLine(stringResource(R.string.sounds), stringResource(R.string.quiet_cues_for_logging_sessions_and_goals), state.profile.sounds, "row_sounds", onSounds)
            }
            if (onExport != null || onImport != null) {
                ListCard(stringResource(R.string.your_data)) {
                    onExport?.let { ListRow(stringResource(R.string.export_a_backup), sub = stringResource(R.string.sessions_coffee_water_and_settings_as_one), chevron = true, onClick = it, modifier = Modifier.testTag("row_export")) }
                    onImport?.let { ListRow(stringResource(R.string.import_a_backup), sub = stringResource(R.string.restores_your_settings_and_adds_history_this), chevron = true, onClick = it, modifier = Modifier.testTag("row_import")) }
                }
            }
            ListCard(stringResource(R.string.about)) {
                ListRow(stringResource(R.string.open_zepp), trailingIcon = Icons.AutoMirrored.Filled.OpenInNew, onClick = onOpenZepp, modifier = Modifier.testTag("row_zepp"))
                ListRow(stringResource(R.string.elio), value = version)
                Text(
                    io.github.srejitk.elio.ui.state.NOT_MEDICAL_ADVICE, style = EbType.body, color = c.text2,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp).testTag("notMedical"),
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

internal fun appearanceName(p: ThemePref) = when (p) {
    ThemePref.SYSTEM -> "System"; ThemePref.LIGHT -> "Light"; ThemePref.DARK -> "Dark"
}

internal fun parseCm(text: String, range: ClosedFloatingPointRange<Double>): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in range }

/** The Drinks row value: "1 drink", "0 drinks", "3 drinks". */
internal fun drinksLine(n: Int) = if (n == 1) "1 drink" else "$n drinks"

internal val HEIGHT_RANGE = 100.0..250.0
internal val WAIST_RANGE = 40.0..200.0
internal val WEIGHT_RANGE = 30.0..300.0

internal fun parseMl(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in Hydration.GOAL_RANGE }

internal fun fmtCm(v: Double?) = v?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: ""

internal val NUDGE_ROWS = listOf(
    NudgeKind.LAST_CALL to ("Last call" to "Your final coffee time, before caffeine reaches bedtime."),
    NudgeKind.PEAK to ("Peak" to "A heads-up when your energy peaks."),
    NudgeKind.STILL_UP to ("Still up" to "A nudge when you are awake past your bedtime."),
    NudgeKind.LAST_NIGHT_IN to ("Last night is in" to "When last night's sleep arrives from Zepp."),
    NudgeKind.MORNING_LIGHT to ("Morning light" to "A reminder to get daylight after waking."),
    NudgeKind.HYDRATE to ("Water" to "A reminder to drink when you are behind your goal."),
    NudgeKind.WEEKLY to ("Weekly" to "Your weekly focus, once a week."),
)

@Composable
internal fun NoteCard(title: String?, body: String, tint: Color, tag: String) {
    val c = ElioTheme.colors
    Column(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(tint).padding(16.dp).testTag(tag),
    ) {
        if (title != null) Text(title, style = EbType.rowTitle, color = c.text1)
        Text(body, style = EbType.body, color = c.text1, modifier = Modifier.padding(top = if (title != null) 4.dp else 0.dp))
    }
}

/**
 * Previews each theme with that theme's own colours (never the current theme's), so Light always shows the light
 * base and Dark the dark one whichever theme is on. System is split: light left, dark right.
 */
@Composable
internal fun Swatch(pref: ThemePref) {
    val l = EbColors.Light
    val d = EbColors.Dark
    val shape = RoundedCornerShape(12.dp)
    val mod = Modifier.size(36.dp).clip(shape).testTag("swatch_${pref.name}")
    when (pref) {
        ThemePref.LIGHT -> SwatchFace(mod.border(1.dp, l.reserve, shape), l)
        ThemePref.DARK -> SwatchFace(mod, d)
        ThemePref.SYSTEM -> Row(mod.border(1.dp, l.reserve, shape)) {
            Box(Modifier.weight(1f).fillMaxSize().background(l.base))
            Box(Modifier.weight(1f).fillMaxSize().background(d.base))
        }
    }
}

/** Theme base with a small card inset, as in the Appearance design. */
@Composable
private fun SwatchFace(mod: Modifier, c: EbColors) {
    Box(mod.background(c.base), contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 24.dp, height = 14.dp).clip(RoundedCornerShape(5.dp)).background(c.card))
    }
}

@Composable
internal fun WakeStep(label: String, desc: String, tag: String, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(c.card2)
            .pressClickable(onClickLabel = desc, onClick = onClick).semantics { contentDescription = desc }.testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = EbType.title, color = c.text1) }
}

private const val SAVE_FAILED = "Couldn't save. Try again."
