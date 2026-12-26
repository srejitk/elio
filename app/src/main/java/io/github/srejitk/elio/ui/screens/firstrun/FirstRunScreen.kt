package io.github.srejitk.elio.ui.screens.firstrun

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.data.HcAvailability
import io.github.srejitk.elio.engine.Defaults
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.TextLink
import io.github.srejitk.elio.ui.state.FirstRunExtras
import io.github.srejitk.elio.ui.state.FirstRunState
import io.github.srejitk.elio.ui.state.FirstRunStep
import io.github.srejitk.elio.ui.state.HEALTH_CONNECT_USES
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import java.time.LocalTime

/** The five First run steps; the host knows three, SLEEP and READY live in this screen after the profile. */
private const val STEPS = 5

/**
 * First run. Steps 1 to 3 follow [state]; "Continue" on About you moves to Sleep and Ready inside this screen.
 * [onProfile] fires once, when Ready is opened ("Open Now"), followed by [onDone]; [onSleep] fires on "Looks right".
 */
@Composable
fun FirstRunScreen(
    state: FirstRunState,
    onNext: () -> Unit,
    onAllowHc: () -> Unit,
    onProfile: (Int, Boolean, Double) -> Unit,
    /** Back from steps 2 and 3, by the arrow or the system gesture. Step 1 leaves the app as usual. */
    onBack: () -> Unit = {},
    extras: FirstRunExtras = FirstRunExtras(),
    onSleep: (LocalTime, Int) -> Unit = { _, _ -> },
    onDone: () -> Unit = {},
) {
    val c = ElioTheme.colors
    // typed values outlive rotation and a trip back to an earlier step
    val form = rememberSaveable(saver = ProfileForm.Saver) { ProfileForm(state.age?.toString() ?: "", state.weightKg?.let { formatKg(it) } ?: "", state.male) }
    // 0 = the host's step, 1 = Sleep, 2 = Ready (only after About you)
    var sub by rememberSaveable { mutableIntStateOf(0) }
    var alarmMin by rememberSaveable { mutableIntStateOf(-1) }
    var needOverride by rememberSaveable { mutableIntStateOf(-1) }
    val connected = state.hcGranted
    val learned = if (connected) extras.learnedNeedMin else null
    val need = if (needOverride >= 0) needOverride else learned ?: FirstRunMath.START_NEED_MIN
    val alarm = if (alarmMin >= 0) LocalTime.of(alarmMin / 60, alarmMin % 60)
    else extras.learnedWake?.takeIf { learned != null } ?: Defaults.GENERAL.wake
    val restBpm = if (connected) extras.restBpm else null
    val step = if (state.step == FirstRunStep.PROFILE && sub > 0) sub + 3 else when (state.step) {
        FirstRunStep.WELCOME -> 1; FirstRunStep.HEALTH_CONNECT -> 2; FirstRunStep.PROFILE -> 3
    }
    val back: () -> Unit = { if (state.step == FirstRunStep.PROFILE && sub > 0) { sub -= 1 } else onBack() }
    BackHandler(enabled = step > 1, onBack = back)
    val valid = form.age != null && form.weight != null && form.male != null
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        TopBar(step, if (step > 1) back else null)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (step) {
                1 -> Welcome()
                2 -> HealthConnectStep(state, extras)
                3 -> AboutYouStep(form.ageText, form.weightText, form.male, restBpm,
                    { form.ageText = it.filter(Char::isDigit) }, { form.weightText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, { form.male = it })
                4 -> SleepStep(connected, extras.nights, learned, alarm, need, { alarmMin = it.hour * 60 + it.minute }, { needOverride = it })
                else -> ReadyStep(connected, extras.nights, alarm, need, form.age, restBpm)
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (step) {
                1 -> Cta("Get started", true, onNext)
                2 -> HcActions(state, extras, onNext, onAllowHc)
                3 -> Cta(if (valid) "Continue" else "Fill in all three", valid) { sub = 1 }
                4 -> Cta("Looks right", true) { onSleep(alarm, need); sub = 2 }
                else -> Cta("Open Now", true) {
                    val age = form.age; val male = form.male; val weight = form.weight
                    if (age != null && male != null && weight != null) { onProfile(age, male, weight); onDone() }
                }
            }
        }
    }
}

private class ProfileForm(ageText: String, weightText: String, male: Boolean?) {
    var ageText by mutableStateOf(ageText)
    var weightText by mutableStateOf(weightText)
    var male by mutableStateOf(male)
    val age get() = FirstRunMath.age(this.ageText)
    val weight get() = FirstRunMath.weight(this.weightText)

    companion object {
        /** Sex is saved as 1 male, 0 female, -1 not chosen. */
        val Saver = listSaver<ProfileForm, Any>(
            save = { listOf(it.ageText, it.weightText, when (it.male) { true -> 1; false -> 0; null -> -1 }) },
            restore = { ProfileForm(it[0] as String, it[1] as String, when (it[2] as Int) { 1 -> true; 0 -> false; else -> null }) },
        )
    }
}

private fun formatKg(kg: Double) = if (kg % 1.0 == 0.0) kg.toInt().toString() else kg.toString()

/** Back (or a same-size spacer on step 1, so the bar never moves), five segments, "N of 5". */
@Composable
private fun TopBar(step: Int, onBack: (() -> Unit)?) {
    val c = ElioTheme.colors
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onBack != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
                Icon(Glyphs.back, null, tint = c.text1, modifier = Modifier.size(24.dp))
            }
        } else Box(Modifier.size(48.dp))
        Row(Modifier.weight(1f).semantics { contentDescription = "Setup progress, step $step of $STEPS" }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 1..STEPS) Box(Modifier.weight(1f).height(4.dp).background(if (i <= step) c.text1 else c.stepOff, RoundedCornerShape(2.dp)))
        }
        Text("$step of $STEPS", style = EbType.eyebrow.copy(fontWeight = FontWeight.Normal), color = c.text2, maxLines = 1, softWrap = false)
    }
}

/** The footer button: 56 high, fully round, ink; disabled it is a flat grey. */
@Composable
private fun Cta(label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(if (enabled) c.pill else c.disabled)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { if (!enabled) disabled() },
        contentAlignment = Alignment.Center,
    ) { Text(label, style = EbType.button, color = if (enabled) c.pillInk else c.text3, textAlign = TextAlign.Center) }
}

@Composable
private fun Heading(title: String, sub: String, big: Boolean = false) {
    val c = ElioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = if (big) EbType.heroLarge.copy(fontSize = 32.sp, lineHeight = 38.sp) else EbType.heroHeadline, color = c.text1)
        Text(sub, style = EbType.bodyLarge.copy(lineHeight = 23.sp), color = c.text2)
    }
}

@Composable
private fun Welcome() {
    val c = ElioTheme.colors
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Heading("Your day, planned by your body.", "Elio reads your sleep and heart rate, then tells you what each part of the day is good for. It sounds like this:", big = true)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Example("When to push", "Room for 35 min of running on top of tonight\u2019s table tennis.", c.okTint, c.okInk, c.tableTennis.fill)
            Example("When to ease off", "Coffee fits until 14:20. After that it costs you sleep.", c.caffeine.tint, c.caffeine.ink, c.caffeine.fill)
            Example("When to sleep", "Lights out at 23:30 gives you 7h 20 before your alarm.", c.sleep.tint, c.sleep.ink, c.sleep.fill)
        }
        Text(
            stringResource(R.string.examples_from_a_real_day_yours_start),
            style = EbType.label.copy(lineHeight = 17.sp, fontWeight = FontWeight.Normal), color = c.text2,
        )
    }
}

@Composable
private fun Example(label: String, text: String, tint: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color, dot: androidx.compose.ui.graphics.Color) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().background(tint, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).background(dot, CircleShape))
            Text(label, style = EbType.eyebrow, color = ink)
        }
        Text(text, style = EbType.guidance.copy(fontSize = 16.sp, lineHeight = 22.sp), color = c.text1)
    }
}

/**
 * The step's buttons. Allow does not move on by itself: the step waits for Android's answer, then the host moves on
 * when Elio has what it needs, or [FirstRunState.hcDenied] keeps the step here with a way to go on without it.
 */
@Composable
private fun HcActions(state: FirstRunState, extras: FirstRunExtras, onNext: () -> Unit, onAllowHc: () -> Unit) {
    when {
        state.hcGranted -> Cta("Continue", true, onNext)
        state.hc == HcAvailability.UNSUPPORTED -> Cta("Continue", true, onNext)
        extras.reading -> Cta("Allow Health Connect", false) {}
        else -> {
            val label = when {
                state.hc == HcAvailability.NOT_INSTALLED -> "Install Health Connect"
                state.hc == HcAvailability.UPDATE_REQUIRED -> "Update Health Connect"
                state.hcDenied -> "Try again"
                else -> "Allow Health Connect"
            }
            Cta(label, true, onAllowHc)
            if (state.hcDenied || state.hc != HcAvailability.AVAILABLE) TextLink(stringResource(R.string.continue_without_it), onNext)
        }
    }
}

/** Why the Health Connect step cannot simply ask, in plain words; null when it can. */
internal fun hcStepNote(state: FirstRunState): String? = when {
    state.hcGranted -> null
    state.hc == HcAvailability.NOT_INSTALLED ->
        "Health Connect isn\u2019t on this phone yet. Install it from Google Play, then come back here."
    state.hc == HcAvailability.UPDATE_REQUIRED ->
        "This Health Connect is too old for Elio. Update it from Google Play, then come back here."
    state.hc == HcAvailability.UNSUPPORTED ->
        "Health Connect doesn\u2019t run on this phone. Elio plans from what you log here instead."
    state.hcDenied ->
        "Elio wasn\u2019t allowed in, so it can\u2019t read your sleep yet. Try again, or go on and allow it later in You \u2192 Devices."
    else -> null
}

@Composable
private fun HealthConnectStep(state: FirstRunState, extras: FirstRunExtras) {
    val c = ElioTheme.colors
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Heading("What Elio reads and saves", "Your watch\u2019s app writes to Health Connect. You choose what Elio can use there. Only sleep and heart rate are needed.")
        Column(Modifier.fillMaxWidth().background(c.card, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
            HEALTH_CONNECT_USES.forEachIndexed { i, use ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (use.saves) "SAVES" else "READS", style = EbType.caps.copy(letterSpacing = 0.3.sp), color = if (use.saves) c.caffeine.ink else c.okInk, modifier = Modifier.width(52.dp).padding(top = 2.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(use.what, style = EbType.cardTitle.copy(fontWeight = FontWeight.Medium), color = c.text1)
                        Text(use.why, style = EbType.headerDetail, color = c.text2)
                    }
                }
            }
        }
        Text("Other apps you allow in Health Connect can see what Elio saves there.", style = EbType.body, color = c.text2)
        if (state.hcGranted) {
            Column(Modifier.fillMaxWidth().background(c.okTint, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (extras.found.isEmpty()) "\u2713 Connected." else "\u2713 Connected. Elio found:", style = EbType.cardTitle.copy(fontSize = 14.sp), color = c.okInk)
                extras.found.forEach { Text(it, style = EbType.body, color = c.text1) }
            }
        } else if (extras.reading) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), color = c.text1, trackColor = c.outline, strokeWidth = 2.dp)
                Text(stringResource(R.string.reading_your_history), style = EbType.body, color = c.text2)
            }
        } else hcStepNote(state)?.let { note ->
            Text(
                note, style = EbType.body, color = c.caffeine.ink,
                modifier = Modifier.fillMaxWidth().background(c.caffeine.tint, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 14.dp).testTag("hcNote"),
            )
        }
    }
}

object FirstRunSamples {
    val welcome = FirstRunState(FirstRunStep.WELCOME, false, null, null, null)
    val hc = FirstRunState(FirstRunStep.HEALTH_CONNECT, false, null, null, null)
    val hcDone = FirstRunState(FirstRunStep.HEALTH_CONNECT, true, null, null, null)
    val profile = FirstRunState(FirstRunStep.PROFILE, true, 38, true, 72.0)
    val found = FirstRunExtras(
        nights = 63, learnedNeedMin = 442, learnedWake = LocalTime.of(6, 50), restBpm = 64, found = listOf(
            "63 nights of sleep, back to 12 Oct", "Heart rate all day, from your watch", "14 nights of resting heart rate, median 61",
        ),
    )
}

@Preview(showBackground = true) @Composable private fun FirstRunLight() =
    ElioTheme(false) { FirstRunScreen(FirstRunSamples.welcome, {}, {}, { _, _, _ -> }) }

@Preview(showBackground = true) @Composable private fun FirstRunDark() =
    ElioTheme(true) { FirstRunScreen(FirstRunSamples.profile, {}, {}, { _, _, _ -> }) }
