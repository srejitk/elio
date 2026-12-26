package io.github.srejitk.elio.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.data.WindDownCue
import io.github.srejitk.elio.engine.CaffeineEngine
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.BottomBar
import io.github.srejitk.elio.ui.components.DayStrip
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.ElioSnackbar
import io.github.srejitk.elio.ui.components.Field
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.ListRow
import io.github.srejitk.elio.ui.components.LocalFeedback
import io.github.srejitk.elio.ui.components.RadioRow
import io.github.srejitk.elio.ui.components.Scene
import io.github.srejitk.elio.ui.components.SelectChip
import io.github.srejitk.elio.ui.components.StepperRow
import io.github.srejitk.elio.ui.components.StripMark
import io.github.srejitk.elio.ui.components.SwitchRow
import io.github.srejitk.elio.ui.components.TextLink
import io.github.srejitk.elio.ui.screens.session.ConfirmDialog
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.state.WeekBuilder
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** "22:45" less [min] minutes as "HH:mm"; null when [hhmm] is empty or not a time. */
internal fun minusMinutes(hhmm: String, min: Int): String? =
    runCatching { java.time.LocalTime.parse(hhmm).minusMinutes(min.toLong()) }.getOrNull()?.let { "%02d:%02d".format(it.hour, it.minute) }

/** Shifts the saved bedtime line by the same minutes as the wake draft moved; null when either is unknown. */
internal fun shiftedBed(bedLine: String, savedWake: LocalTime, draftWake: LocalTime): String? {
    val bed = runCatching { LocalTime.parse(bedLine) }.getOrNull() ?: return null
    var d = ChronoUnit.MINUTES.between(savedWake, draftWake)
    if (d > 720) d -= 1440 else if (d < -720) d += 1440
    return bed.plusMinutes(d).toString()
}

private const val SAVE_FAILED = "Couldn't save. Try again."

/** Hour on the strip's axis (from [from], wrapping past midnight) for an "HH:mm" line. */
private fun stripHour(hhmm: String, from: Int): Float? = runCatching { LocalTime.parse(hhmm) }.getOrNull()?.let { stripHour(it, from) }

private fun stripHour(t: LocalTime, from: Int): Float {
    val h = t.hour + t.minute / 60f
    return if (h < from) h + 24f else h
}

private fun hm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

/** Minutes between a 95 mg coffee's last call and bed for these settings, when nothing else was drunk today. */
private fun lastCallGapMin(halfLifeH: Double, thresholdMg: Int): Long {
    val bed = Instant.EPOCH.plusSeconds(86_400L * 3)
    val last = CaffeineEngine(halfLifeH, thresholdMg.toDouble()).lastCall(95.0, bed)
    return Duration.between(last, bed).toMinutes()
}

private val CardShape = RoundedCornerShape(24.dp)

/** Round-6 card: radius 24, card fill, 1dp ring, padding 20. */
@Composable
private fun SheetCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    Column(modifier.fillMaxWidth().clip(CardShape).background(c.card).border(1.dp, c.ring, CardShape).padding(20.dp), content = content)
}

/** Round-6 list card: radius 24, rows draw their own top divider and the first is clipped. */
@Composable
private fun RowsCard(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    Column(modifier.fillMaxWidth().clip(CardShape).background(c.card).border(1.dp, c.ring, CardShape).padding(horizontal = 20.dp)) {
        if (title != null) Text(title, style = EbType.caption, color = c.text2, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
        Column(
            Modifier.clipToBounds().layout { m, cons ->
                val p = m.measure(cons)
                val up = 1.dp.roundToPx()
                layout(p.width, (p.height - up).coerceAtLeast(0)) { p.place(0, -up) }
            },
            content = content,
        )
    }
}

/** One choice of several as a row of select chips (36 in 48 dp targets), scrolling sideways when they do not fit. */
@Composable
private fun ChoiceChips(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, o -> SelectChip(o, i == selected, { onSelect(i) }) }
    }
}

@Composable
private fun Heading(eyebrow: String, title: String) {
    val c = ElioTheme.colors
    Column(Modifier.padding(top = 4.dp, bottom = 16.dp)) {
        Text(eyebrow, style = EbType.label, color = c.text2)
        Text(title, style = EbType.title, color = c.text1, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun NoteText(text: String, tag: String, top: Int = 14) =
    Text(text, style = EbType.body, color = ElioTheme.colors.text2, modifier = Modifier.padding(top = top.dp).testTag(tag))

/** A [DayStrip] that also reads as one sentence to a screen reader (and to tests). */
@Composable
private fun Strip(fromH: Int, marks: List<StripMark>, description: String, tag: String) {
    Box(Modifier.padding(top = 16.dp).semantics { contentDescription = description }.testTag(tag)) { DayStrip(fromH, 34, marks) }
}

/** A row whose whole width toggles, with an optional muted [sub] under the label. */
@Composable
private fun ToggleRow(label: String, sub: String?, checked: Boolean, tag: String, topDivider: Boolean, onChange: (Boolean) -> Unit) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().testTag(tag).toggleable(value = checked, role = Role.Switch, onValueChange = onChange)) {
        if (topDivider) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        if (sub == null) SwitchRow(label, checked, onChange) else Box(Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            SwitchRow("", checked, onChange, Modifier.matchParentSize(), name = label)
            Column(Modifier.padding(end = 68.dp, top = 8.dp, bottom = 8.dp).align(Alignment.CenterStart)) {
                Text(label, style = EbType.rowTitle, color = c.text1)
                Text(sub, style = EbType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2)
            }
        }
    }
}

/** Round 48dp minus/plus on the track fill, for the half-life row where the label sits either side. */
@Composable
private fun RoundStep(plus: Boolean, desc: String, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(c.track).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Icon(if (plus) Icons.Filled.Add else Icons.Filled.Remove, null, tint = c.text1, modifier = Modifier.size(22.dp)) }
}

/**
 * A detail page that edits a local draft. Nothing is stored until Save. While [dirty] a bottom bar offers Save (the single
 * filled pill, off while [valid] is false or a save is in flight) and a Discard link, and Back asks before leaving.
 * [onDiscard] puts the page's own draft state back to the saved values. [snack] sits just above the bar.
 */
@Composable
private fun DraftShell(
    title: String,
    saved: Profile,
    draft: Profile,
    dirty: Boolean,
    valid: Boolean,
    onSave: (Profile) -> Boolean,
    onDiscard: () -> Unit,
    onBack: () -> Unit,
    snack: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val c = ElioTheme.colors
    val feedback = LocalFeedback.current
    var askDiscard by remember { mutableStateOf(false) }
    // Blocks a second tap while the first save is in flight; clears when the saved profile changes or the save fails.
    var saving by remember(saved) { mutableStateOf(false) }
    val leave: () -> Unit = { if (dirty) askDiscard = true else onBack() }
    BackHandler(enabled = dirty) { askDiscard = true }
    val save: () -> Unit = {
        if (!saving && valid && dirty) {
            saving = true
            val ok = try { onSave(draft) } catch (e: Exception) { false }
            if (ok) {
                feedback.confirm()
                feedback.show("Saved")
            } else {
                saving = false
                feedback.reject()
                feedback.show(SAVE_FAILED)
            }
        }
    }
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(title, HeaderLead.BACK, leave)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) { content() }
        if (snack != null) Box(Modifier.padding(bottom = 12.dp)) { snack() }
        if (dirty) Box(Modifier.testTag("draftBar")) { BottomBar {
            Text(stringResource(R.string.not_saved_yet), style = EbType.caption, color = c.text2, modifier = Modifier.padding(bottom = 4.dp).testTag("draftNote"))
            ActionPill(stringResource(R.string.save), null, save, Modifier.testTag("draftSave"), enabled = valid && !saving)
            TextLink(stringResource(R.string.discard), onDiscard, Modifier.testTag("draftDiscard"))
        } }
    }
    if (askDiscard) ConfirmDialog(
        title = "Discard changes?", text = "Your edits have not been saved.",
        confirmLabel = "Discard", dismissLabel = "Keep editing",
        onConfirm = { askDiscard = false; onDiscard(); onBack() },
        onDismiss = { askDiscard = false },
    )
}

/**
 * The setting sheets. [initialDraft] and [savedNote] exist so a state the design shows mid-edit (changed, just saved)
 * can be drawn without tapping; the app leaves both null.
 */
@Composable
fun SettingsDetailScreen(
    kind: String, state: SettingsState, onSave: (Profile) -> Boolean, onBack: () -> Unit,
    initialDraft: Profile? = null, savedNote: String? = null,
) {
    val c = ElioTheme.colors
    val feedback = LocalFeedback.current
    val p = state.profile
    // Re-seeded from the saved profile whenever it changes (after Save, or a Discard).
    var draft by remember(kind, p) { mutableStateOf(initialDraft ?: p) }
    val dirty = draft != p
    val reset = { draft = p }
    val bed = runCatching { LocalTime.parse(state.bedLine) }.getOrNull()
    when (kind) {
        "wake" -> {
            val savedWake = p.targetWake ?: state.learnedWake
            val target = draft.targetWake ?: state.learnedWake
            val moved = shiftedBed(state.bedLine, savedWake, target)
            val snack: (@Composable () -> Unit)? = savedNote?.let { n -> { ElioSnackbar(n, stringResource(R.string.undo), reset) } }
            DraftShell("Wake-up time", p, draft, dirty, true, onSave, reset, onBack, snack) {
                Heading("Plan", "When do you want to be up? Bedtime follows.")
                RowsCard {
                    StepperRow(
                        stringResource(R.string.wake_up_at), target.toString(),
                        onMinus = { draft = draft.copy(targetWake = target.minusMinutes(15)) },
                        onPlus = { draft = draft.copy(targetWake = target.plusMinutes(15)) },
                        modifier = Modifier.testTag("wakeStep"),
                    )
                    ListRow(
                        stringResource(R.string.use_my_usual), value = state.learnedWake.toString(),
                        onClick = { draft = draft.copy(targetWake = null) }, modifier = Modifier.testTag("wakeUsual"),
                    )
                }
                val marks = buildList {
                    if (moved != null && dirty) stripHour(state.bedLine, 18)?.let { add(StripMark(it, Glyphs.moon, "", ghost = true)) }
                    if (dirty) stripHour(savedWake.toString(), 18)?.let { add(StripMark(it, Glyphs.sun, "", ghost = true)) }
                    if (moved != null) stripHour(moved, 18)?.let { add(StripMark(it, Glyphs.moon, "Target $moved")) }
                    stripHour(target.toString(), 18)?.let { add(StripMark(it, Glyphs.sun, "Up $target")) }
                    if (moved != null && state.tonightBed.isNotEmpty() && state.tonightBed != moved && state.tonightBed != state.bedLine)
                        stripHour(state.tonightBed, 18)?.let { add(StripMark(it, Glyphs.moon, "Tonight ${state.tonightBed}")) }
                }
                Strip(18, marks, "Bed by about ${moved ?: state.bedLine}, up at $target", "wakeNote")
                NoteText(
                    if (dirty) "Eased in over 2 weeks, about 15 min a night." else "Elio eases bedtime earlier a little each night.",
                    "wakeEase",
                )
            }
        }
        "sleepNeed" -> DraftShell("Sleep need", p, p, false, true, onSave, reset, onBack) {
            Heading("Plan", "Learned from your nights.")
            RowsCard {
                ListRow(state.sleepNeedLine, value = stringResource(R.string.learned), modifier = Modifier.testTag("sleepNeedValue"))
            }
            NoteText("Your bedtime and your sleep debt. Elio updates this as your nights change.", "sleepNeedNote")
        }
        "caffeine" -> DraftShell("Caffeine", p, draft, dirty, true, onSave, reset, onBack) {
            val choices = CaffeineEngine.THRESHOLD_CHOICES
            Heading("Plan", "How does coffee hit you? Last call follows.")
            // the segments are the bedtime thresholds, named as the Caffeine row names them
            ChoiceChips(
                choices.map { WeekBuilder.sensitivityName(it) },
                choices.indexOf(draft.caffeineThresholdMg).coerceAtLeast(0),
                { draft = draft.copy(caffeineThresholdMg = choices[it]) },
                Modifier.testTag("sensitivity"),
            )
            NoteText("Sensitive matches the advice to stop 8–9 hours before bed.", "sensitiveHint", top = 10)
            SheetCard(Modifier.padding(top = 16.dp)) {
                Text(stringResource(R.string.half_life), style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.short_label), style = EbType.label, color = c.text2, modifier = Modifier.weight(1f))
                    RoundStep(false, stringResource(R.string.shorter)) {
                        draft = draft.copy(caffeineHalfLifeH = (CaffeineEngine.clampHalfLife(draft.caffeineHalfLifeH) - 1).coerceAtLeast(2.0))
                    }
                    val hl = draft.caffeineHalfLifeH
                    Text(
                        buildAnnotatedString {
                            append(if (hl % 1.0 == 0.0) hl.toInt().toString() else hl.toString())
                            withStyle(SpanStyle(fontSize = 15.sp, color = c.text2)) { append(" h") }
                        },
                        style = EbType.rowTitle.copy(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
                        color = c.text1, modifier = Modifier.widthIn(min = 72.dp).testTag("halfLifeValue"),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    RoundStep(true, stringResource(R.string.longer)) {
                        draft = draft.copy(caffeineHalfLifeH = (CaffeineEngine.clampHalfLife(draft.caffeineHalfLifeH) + 1).coerceAtMost(12.0))
                    }
                    Text(stringResource(R.string.long_label), style = EbType.label, color = c.text2, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            // with no coffee yet today the gap before bed depends only on these two settings, so it can follow the draft
            val gap = remember(draft.caffeineHalfLifeH, draft.caffeineThresholdMg) { lastCallGapMin(draft.caffeineHalfLifeH, draft.caffeineThresholdMg) }
            val gapWas = remember(p.caffeineHalfLifeH, p.caffeineThresholdMg) { lastCallGapMin(p.caffeineHalfLifeH, p.caffeineThresholdMg) }
            val gapH = "%.1f".format(java.util.Locale.ROOT, gap / 60.0)
            if (bed != null) {
                val last = hm(bed.minusMinutes(gap))
                val marks = buildList {
                    if (gap != gapWas) add(StripMark(stripHour(bed.minusMinutes(gapWas), 16), Glyphs.cup, "", ghost = true))
                    add(StripMark(stripHour(bed.minusMinutes(gap), 16), Glyphs.cup, "Last call $last"))
                    add(StripMark(stripHour(bed, 16), Glyphs.moon, "Bed ${hm(bed)}"))
                }
                Strip(16, marks, "Last call $last, about $gapH h before bed", "caffeineNote")
            }
            NoteText("Smoking can shorten it. The pill and pregnancy can lengthen it.", "caffeineSmoking")
        }
        "reminder" -> DraftShell("Wind-down reminder", p, draft, dirty, true, onSave, reset, onBack) {
            Heading("Plan", "Ease off before bed. Get a nudge.")
            RowsCard {
                ToggleRow("Remind me", null, draft.windDownReminder, "reminderToggle", false) {
                    feedback.toggle(it); draft = draft.copy(windDownReminder = it)
                }
            }
            if (draft.windDownReminder) {
                val lead = WindDownCue.lead(draft.windDownLeadMin)
                Text(
                    stringResource(R.string.when_do_you_start), style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1,
                    modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
                )
                ChoiceChips(
                    WindDownCue.LEAD_CHOICES.map { "$it min" }, WindDownCue.LEAD_CHOICES.indexOf(lead).coerceAtLeast(0),
                    { draft = draft.copy(windDownLeadMin = WindDownCue.LEAD_CHOICES[it]) }, Modifier.testTag("lead"),
                )
                RowsCard("First move", Modifier.padding(top = 16.dp)) {
                    RadioRow("Just the reminder", null, WindDownCue.action(draft.windDownAction) == null, { draft = draft.copy(windDownAction = null) }, Modifier.testTag("cue_none"))
                    WindDownCue.ACTIONS.forEach { a ->
                        RadioRow(a.label, null, draft.windDownAction == a.id, { draft = draft.copy(windDownAction = a.id) }, Modifier.testTag("cue_${a.id}"))
                    }
                }
                val at = bed?.minusMinutes(lead.toLong())?.let { hm(it) }
                val action = WindDownCue.action(draft.windDownAction)
                if (bed != null && at != null) {
                    Strip(
                        16,
                        listOf(
                            StripMark(stripHour(bed.minusMinutes(lead.toLong()), 16), Glyphs.bell, "Wind-down $at · Bed ${hm(bed)}"),
                            StripMark(stripHour(bed, 16), Glyphs.moon, ""),
                        ),
                        "Wind-down at $at, bed at ${hm(bed)}", "reminderStrip",
                    )
                }
                val said = action?.imperative?.replaceFirstChar { it.lowercase() } ?: "wind down"
                NoteText(
                    if (at != null) "At $at, I’ll remind you to $said." else "$lead min before bed, I’ll remind you to $said.",
                    "reminderNote",
                )
            } else {
                NoteText("No reminder. Turn it on to get a nudge before bed.", "reminderNote")
            }
        }
        "height" -> {
            var h by remember(p.heightCm) { mutableStateOf(fmtCm(p.heightCm)) }
            var w by remember(p.waistCm) { mutableStateOf(fmtCm(p.waistCm)) }
            var kg by remember(p.weightKg) { mutableStateOf(fmtCm(p.weightKg)) }
            val hBad = h.isNotBlank() && parseCm(h, HEIGHT_RANGE) == null
            val wBad = w.isNotBlank() && parseCm(w, WAIST_RANGE) == null
            val kgBad = parseCm(kg, WEIGHT_RANGE) == null
            val valid = !hBad && !wBad && !kgBad
            val heightDraft = p.copy(
                heightCm = parseCm(h, HEIGHT_RANGE), waistCm = parseCm(w, WAIST_RANGE),
                weightKg = parseCm(kg, WEIGHT_RANGE) ?: p.weightKg,
            )
            val bodyDirty = !valid || heightDraft != p
            DraftShell("Height, weight & waist", p, heightDraft, bodyDirty, valid, onSave, { h = fmtCm(p.heightCm); w = fmtCm(p.waistCm); kg = fmtCm(p.weightKg) }, onBack) {
                Heading("Body", "Your measurements. Waist is optional.")
                SheetCard {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Field("Height", h, "cm", if (hBad) "Enter 100 to 250 cm." else null, { h = it }, Modifier.merged("heightField"))
                        Field("Weight", kg, "kg", if (kgBad) "Enter 30 to 300 kg." else null, { kg = it }, Modifier.merged("weightField"))
                        Field("Waist (optional)", w, "cm", if (wBad) "Enter 40 to 200 cm." else null, { w = it }, Modifier.merged("waistField"), placeholder = "Not set")
                    }
                }
                NoteText("Used for BMI and waist-to-height.", "heightNote")
            }
        }
        "water" -> {
            var ml by remember(p.waterGoalMl) { mutableStateOf(p.waterGoalMl?.toString() ?: "") }
            val bad = ml.isNotBlank() && parseMl(ml) == null
            val waterDraft = p.copy(waterGoalMl = parseMl(ml))
            DraftShell("Water goal", p, waterDraft, bad || waterDraft != p, !bad, onSave, { ml = p.waterGoalMl?.toString() ?: "" }, onBack) {
                Heading("Water", "How much water a day?")
                SheetCard {
                    Field("Daily goal", ml, "ml", if (bad) "Enter 500 to 6,000 ml." else null, { ml = it.filter(Char::isDigit).take(4) }, Modifier.merged("waterField"),
                        placeholder = "%,d (your usual)".format(java.util.Locale.US, state.waterUsualMl))
                }
                NoteText("About 32 ml per kg. Leave empty to use your usual, ${Format.ml(state.waterUsualMl)}.", "waterNote")
            }
        }
        "drinks" -> {
            var list by remember(p.drinks) { mutableStateOf(p.drinks) }
            var adding by remember { mutableStateOf(false) }
            var editing by remember { mutableStateOf<Int?>(null) }
            var name by remember { mutableStateOf("") }
            var mg by remember { mutableStateOf("") }
            val mgVal = mg.toIntOrNull()
            val mgBad = mg.isNotBlank() && mgVal !in 1..500
            val active = name.isNotBlank() || mg.isNotBlank()
            val complete = name.isNotBlank() && mgVal != null && !mgBad
            val drinksDraft = p.copy(drinks = if (complete && editing == null) list + io.github.srejitk.elio.data.Drink(name.trim(), mgVal) else list)
            DraftShell("Drinks", p, drinksDraft, drinksDraft != p || (active && !complete && editing == null), !mgBad && (editing != null || !active || complete), onSave,
                { list = p.drinks; name = ""; mg = ""; adding = false; editing = null }, onBack) {
                Heading("Plan", "What do you drink? Tap one to change it.")
                RowsCard {
                    list.forEachIndexed { i, d ->
                        ListRow(d.name, value = "${d.mg} mg", chevron = true, onClick = { editing = i; adding = false; name = d.name; mg = d.mg.toString() },
                            modifier = Modifier.testTag("drink_$i"))
                    }
                }
                if (adding || editing != null) {
                    SheetCard(Modifier.padding(top = 16.dp)) {
                        Field("Name", name, null, null, { v -> name = v.filter { it != '\n' }.let { t -> t.offsetByCodePoints(0, minOf(24, t.codePointCount(0, t.length))).let { e -> t.substring(0, e) } } },
                            Modifier.merged("drinkName"))
                        Field("Caffeine", mg, "mg", if (mgBad) "Enter 1 to 500 mg." else null, { mg = it.filter(Char::isDigit).take(3) },
                            Modifier.padding(top = 12.dp).merged("drinkMg"))
                        editing?.let { i ->
                            Row(Modifier.padding(top = 8.dp)) {
                                TextLink(stringResource(R.string.update), {
                                    if (complete) {
                                        list = list.mapIndexed { j, d -> if (j == i) io.github.srejitk.elio.data.Drink(name.trim(), mgVal) else d }
                                        editing = null; name = ""; mg = ""
                                    }
                                }, Modifier.testTag("drinkUpdate"))
                                TextLink(stringResource(R.string.remove_drink), {
                                    list = list.filterIndexed { j, _ -> j != i }
                                    editing = null; name = ""; mg = ""
                                }, Modifier.testTag("drinkRemove"))
                            }
                        }
                    }
                } else TextLink(stringResource(R.string.add_drink), { adding = true }, Modifier.padding(top = 8.dp).testTag("addDrink"))
                NoteText("A cup of coffee is about 95 mg.", "drinksNote")
            }
        }
        "nudges" -> DraftShell("Nudges", p, draft, dirty, true, onSave, reset, onBack) {
            Heading("Notifications", "Which nudges do you want?")
            RowsCard {
                NUDGES.forEachIndexed { i, (k, copy) ->
                    ToggleRow(copy.first, copy.second, k.name !in draft.nudgesOff, "nudge_${k.name}", i > 0) { v ->
                        feedback.toggle(v)
                        draft = draft.copy(nudgesOff = if (v) draft.nudgesOff - k.name else draft.nudgesOff + k.name)
                    }
                }
            }
            NoteText("Elio sends a few a day at most.", "nudgesNote")
        }
        "appearance" -> {
            // The page previews the draft theme at once; it only sticks after Save, and Discard goes back to the saved one.
            val current = ElioTheme.colors.base == EbColors.Dark.base
            val dark = when (draft.theme) {
                ThemePref.SYSTEM -> if (p.theme == ThemePref.SYSTEM) current else isSystemInDarkTheme()
                ThemePref.LIGHT -> false
                ThemePref.DARK -> true
            }
            ElioTheme(dark) {
                DraftShell("Appearance", p, draft, dirty, true, onSave, reset, onBack) {
                    Heading("Display", "Light, dark, or follow your phone.")
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ThemePref.values().forEach { t ->
                            ThemeCard(t, draft.theme == t) { draft = draft.copy(theme = t) }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.merged(tag: String) = testTag(tag)

private val NUDGES = listOf(
    NudgeKind.LAST_CALL to ("Last call" to "When caffeine would still be up at bed"),
    NudgeKind.PEAK to ("Peak" to "When your sharpest window starts"),
    NudgeKind.STILL_UP to ("Still up" to "If you’re up 30 min past bed"),
    NudgeKind.LAST_NIGHT_IN to ("Last night is in" to "When your sleep has synced"),
    NudgeKind.MORNING_LIGHT to ("Morning light" to "A nudge to get daylight early"),
    NudgeKind.HYDRATE to ("Water" to "If you’re behind by mid-afternoon"),
    NudgeKind.WEEKLY to ("Weekly" to "Sunday summary"),
)

/** `.ap-card`: a live preview of the real scene in that theme, then the name and a radio dot. */
@Composable
private fun ThemeCard(pref: ThemePref, selected: Boolean, onClick: () -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.card)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.text1 else c.ring, shape)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { this.selected = selected }.padding(6.dp).testTag("theme_${pref.name}"),
    ) {
        Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(18.dp))) {
            when (pref) {
                ThemePref.LIGHT -> ElioTheme(false) { ScenePreview() }
                ThemePref.DARK -> ElioTheme(true) { ScenePreview() }
                ThemePref.SYSTEM -> {
                    ElioTheme(false) { ScenePreview() }
                    Box(Modifier.fillMaxSize().clip(RightOf(0.44f))) { ElioTheme(true) { ScenePreview() } }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(appearanceName(pref), style = EbType.rowTitle, color = c.text1)
                Text(
                    when (pref) { ThemePref.SYSTEM -> "Follows your phone"; ThemePref.LIGHT -> "Always light"; ThemePref.DARK -> "Always dark" },
                    style = EbType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2,
                )
            }
            Box(Modifier.size(24.dp).border(2.dp, if (selected) c.pill else c.reserveStrong, CircleShape), contentAlignment = Alignment.Center) {
                if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(c.pill))
            }
        }
    }
}

private class RightOf(private val from: Float) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rectangle(Rect(size.width * from, 0f, size.width, size.height))
}

/** The Today scene at small size: the lit sky, the day's dashed curve and the now marker. */
@Composable
private fun ScenePreview() {
    val c = ElioTheme.colors
    Scene(112.dp) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(0f, h * 0.9f)
                cubicTo(w * 0.2f, h * 0.9f, w * 0.28f, h * 0.45f, w * 0.44f, h * 0.45f)
                cubicTo(w * 0.62f, h * 0.45f, w * 0.78f, h * 0.88f, w, h * 0.88f)
            }
            drawPath(path, c.text2, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
            val x = w * 0.44f
            drawLine(c.text1, Offset(x, h * 0.4f), Offset(x, h * 0.93f), 2.dp.toPx())
            drawCircle(c.card, 5.dp.toPx(), Offset(x, h * 0.45f))
            drawCircle(c.text1, 3.dp.toPx(), Offset(x, h * 0.45f))
        }
    }
}
