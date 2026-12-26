package io.github.srejitk.elio.ui.screens.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Defaults
import io.github.srejitk.elio.engine.SleepProcessor
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.FirstRunColors
import java.time.LocalTime
import java.util.Locale
import kotlin.math.floor

/** The numbers behind First run steps 3 to 5, kept pure so they can be tested. */
object FirstRunMath {
    const val DEFAULT_AGE = 35
    val ALARM_MIN = 4 * 60
    val ALARM_MAX = 11 * 60
    const val NEED_MIN = 360
    const val NEED_MAX = 600

    /** The sleep need the engine starts from, so the first plan matches what First run promised. */
    const val START_NEED_MIN = (SleepProcessor.PRIOR_NEED * 60).toInt()

    /** Resting heart rate assumed until the watch has measured it (LoadEngine.hrParams with no nights). */
    const val START_REST_BPM = 60

    private fun roundHalfUp(x: Double): Int = floor(x + 0.5).toInt()

    /** LoadEngine.hrParams: max = round(208 - 0.7 x age); age 35 until a valid one is typed. */
    fun maxBpm(age: Int?): Int = roundHalfUp(208 - 0.7 * (age ?: DEFAULT_AGE))

    /** The four zone bounds: round(rest + {.5,.6,.7,.8}[k] x (max - rest)). */
    fun zones(age: Int?, restBpm: Int): List<Int> {
        val max = maxBpm(age)
        return listOf(0.5, 0.6, 0.7, 0.8).map { roundHalfUp(restBpm + it * (max - restBpm)) }
    }

    /** 32 ml per kg, to the nearest 50, kept between 1000 and 4000. Null until a weight is valid. */
    fun waterMl(kg: Double?): Int? =
        kg?.let { (roundHalfUp(it * 32 / 50) * 50).coerceIn(1000, 4000) }

    fun waterText(ml: Int?): String = if (ml == null) "—" else String.format(Locale.UK, "%,d ml", ml)

    /** Alarm minus the need, rounded to 5 minutes. */
    fun lightsOut(alarm: LocalTime, needMin: Int): LocalTime {
        val bed = alarm.hour * 60 + alarm.minute + 1440 - needMin
        val r = roundHalfUp(bed / 5.0) * 5
        return LocalTime.of(Math.floorMod(r, 1440) / 60, Math.floorMod(r, 1440) % 60)
    }

    /** Age 13 to 100, whole years; null when it does not qualify. */
    fun age(text: String): Int? = text.trim().takeIf { Regex("\\d+").matches(it) }?.toIntOrNull()?.takeIf { it in 13..100 }

    /** Weight 30 to 300 kg, comma or point decimal; null when it does not qualify. */
    fun weight(text: String): Double? =
        text.trim().takeIf { Regex("\\d+([.,]\\d+)?").matches(it) }?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in 30.0..300.0 }

    /** "7h 22" */
    fun dur(min: Int): String = "${min / 60}h ${(min % 60).toString().padStart(2, '0')}"

    fun hm(t: LocalTime): String = String.format(Locale.UK, "%02d:%02d", t.hour, t.minute)
}

private fun stepAlarm(a: LocalTime, delta: Int): LocalTime {
    val m = (a.hour * 60 + a.minute + delta).coerceIn(FirstRunMath.ALARM_MIN, FirstRunMath.ALARM_MAX)
    return LocalTime.of(m / 60, m % 60)
}

@Composable
private fun StepHeading(title: String, sub: String) {
    val c = ElioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = EbType.heroHeadline, color = c.text1)
        Text(sub, style = EbType.bodyLarge.copy(lineHeight = 23.sp), color = c.text2)
    }
}

// ---- Step 3: About you ----

@Composable
fun AboutYouStep(
    age: String, weight: String, male: Boolean?, restBpm: Int?,
    onAge: (String) -> Unit, onWeight: (String) -> Unit, onSex: (Boolean) -> Unit,
) {
    val c = ElioTheme.colors
    val ageV = FirstRunMath.age(age)
    val kgV = FirstRunMath.weight(weight)
    var ageTouched by remember { mutableStateOf(false) }
    var kgTouched by remember { mutableStateOf(false) }
    val ageBad = ageTouched && age.trim().isNotEmpty() && ageV == null
    val kgBad = kgTouched && weight.trim().isNotEmpty() && kgV == null
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepHeading("Three things about you.", "They set your heart-rate zones and your water goal. Watch them change as you type.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField("Age", "Age in years", age, "years", ageBad, KeyboardType.Number, Modifier.weight(1f)) { ageTouched = true; onAge(it.take(3)) }
            NumberField("Weight", "Weight in kilograms", weight, "kg", kgBad, KeyboardType.Decimal, Modifier.weight(1f)) { kgTouched = true; onWeight(it.take(5)) }
        }
        if (ageBad || kgBad) {
            Text(
                if (ageBad) "Age between 13 and 100." else "Weight between 30 and 300 kg.",
                style = EbType.headerDetail, color = c.walk.ink, modifier = Modifier.padding(horizontal = 4.dp).offset(y = (-8).dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.sex), style = EbType.headerDetail, color = c.text2, modifier = Modifier.padding(horizontal = 4.dp))
            Row(Modifier.fillMaxWidth().semantics { contentDescription = "Sex" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Male" to true, "Female" to false).forEach { (label, v) ->
                    val on = male == v
                    Box(
                        Modifier.weight(1f).height(48.dp).background(if (on) c.pill else c.card, RoundedCornerShape(16.dp))
                            .clickable(role = Role.RadioButton) { onSex(v) },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, style = EbType.button.copy(fontSize = 15.sp), color = if (on) c.pillInk else c.text1) }
                }
            }
            Text(stringResource(R.string.how_hard_minutes_are_weighted_into_points), style = EbType.label, color = c.text2, modifier = Modifier.padding(horizontal = 4.dp))
        }
        ZonesCard(ageV, kgV, restBpm)
    }
}

@Composable
private fun NumberField(
    label: String, description: String, value: String, unit: String, bad: Boolean, keyboard: KeyboardType,
    modifier: Modifier, onChange: (String) -> Unit,
) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.background(c.card, shape).then(if (bad) Modifier.border(2.dp, c.walk.fill, shape) else Modifier)
            .heightIn(min = 64.dp).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = EbType.headerDetail, color = c.text2)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                textStyle = EbType.cardFigure.copy(fontSize = 26.sp, color = c.text1),
                cursorBrush = SolidColor(c.text1),
                modifier = Modifier.weight(1f).semantics { contentDescription = description },
                decorationBox = { inner -> Box { if (value.isEmpty()) Text("—", style = EbType.cardFigure.copy(fontSize = 26.sp), color = c.text3); inner() } },
            )
            Text(unit, style = EbType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun ZonesCard(age: Int?, kg: Double?, restBpm: Int?) {
    val c = ElioTheme.colors
    val max = FirstRunMath.maxBpm(age)
    val b = FirstRunMath.zones(age, restBpm ?: FirstRunMath.START_REST_BPM)
    val ramp = if (c.isDark) FirstRunColors.zoneRampDark else ColorMath.ttLightRamp
    val ranges = listOf("under ${b[0]}", "${b[0]}–${b[1] - 1}", "${b[1]}–${b[2] - 1}", "${b[2]}–${b[3] - 1}", "${b[3]}+")
    val restLine = (if (age == null) "Shown for age 35 until you enter yours. " else "Max is estimated from age; Elio refines it from your hardest sessions. ") +
        (if (restBpm != null) "Resting $restBpm = your nights’ median ${restBpm - 3}, plus 3." else "Resting ${FirstRunMath.START_REST_BPM} until your watch measures it.")
    Column(
        Modifier.fillMaxWidth().alpha(if (age == null) 0.55f else 1f).background(c.card, RoundedCornerShape(24.dp)).padding(16.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Your zones" },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.your_heart_rate_zones_bpm), style = EbType.cardTitle, color = c.text1, modifier = Modifier.weight(1f))
            Text(if (age == null) "enter your age" else "max ~$max bpm", style = EbType.headerDetail, color = c.text2)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (i in 0 until 5) {
                val shape = when (i) {
                    0 -> RoundedCornerShape(9.dp, 3.dp, 3.dp, 9.dp)
                    4 -> RoundedCornerShape(3.dp, 9.dp, 9.dp, 3.dp)
                    else -> RoundedCornerShape(3.dp)
                }
                val ink = if (i >= 3) c.card else if (c.isDark) c.text1 else FirstRunColors.zoneInkLight
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(28.dp).background(ramp[i], shape), contentAlignment = Alignment.Center) {
                        Text("Z${i + 1}", style = EbType.chartLabel.copy(fontWeight = FontWeight.Bold), color = ink)
                    }
                    Text(ranges[i], style = EbType.chartLabel.copy(fontWeight = FontWeight.Normal), color = c.text2, maxLines = 1, overflow = TextOverflow.Clip, textAlign = TextAlign.Center)
                }
            }
        }
        Text(restLine, style = EbType.headerDetail, color = c.text2)
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.water_goal), style = EbType.cardTitle, color = c.text1)
            Text(FirstRunMath.waterText(FirstRunMath.waterMl(kg)), style = EbType.cardTitle, color = c.meditation.ink)
        }
        Text(stringResource(R.string.n32_ml_per_kg_paced_from_waking), style = EbType.headerDetail, color = c.text2, modifier = Modifier.offset(y = (-6).dp))
    }
}

// ---- Step 4: Sleep ----

@Composable
fun SleepStep(
    connected: Boolean, nights: Int?, learnedNeedMin: Int?, alarm: LocalTime, needMin: Int,
    onAlarm: (LocalTime) -> Unit, onNeed: (Int) -> Unit,
) {
    val c = ElioTheme.colors
    val learned = connected && nights != null && learnedNeedMin != null
    val bed = FirstRunMath.lightsOut(alarm, needMin)
    val title = if (learned) "Your nights, from Health Connect." else "When does your alarm go?"
    val sub = if (learned) "Across $nights nights you sleep best with about ${FirstRunMath.dur(learnedNeedMin!!)}. Change anything that looks wrong."
    else "Elio needs a couple of weeks to learn how much sleep you need. Until then it starts from ${FirstRunMath.dur(FirstRunMath.START_NEED_MIN)}."
    val needHint = when {
        !learned -> "A starting guess"
        needMin == learnedNeedMin -> "Learned from $nights nights"
        else -> "Changed by you · learned ${FirstRunMath.dur(learnedNeedMin!!)}"
    }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepHeading(title, sub)
        Column(Modifier.fillMaxWidth().background(c.card, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
            StepperRow(
                stringResource(R.string.alarm), if (learned) "Your usual wake time" else "Weekdays", FirstRunMath.hm(alarm),
                "Alarm 15 minutes earlier", "Alarm 15 minutes later",
                { onAlarm(stepAlarm(alarm, -15)) }, { onAlarm(stepAlarm(alarm, 15)) },
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            StepperRow(
                stringResource(R.string.sleep_you_need), needHint, FirstRunMath.dur(needMin),
                "Need 15 minutes less", "Need 15 minutes more",
                { onNeed((needMin - 15).coerceAtLeast(FirstRunMath.NEED_MIN)) }, { onNeed((needMin + 15).coerceAtMost(FirstRunMath.NEED_MAX)) },
            )
        }
        NightCard(alarm, needMin, bed)
    }
}

@Composable
private fun StepperRow(label: String, hint: String, value: String, downDesc: String, upDesc: String, onDown: () -> Unit, onUp: () -> Unit) {
    val c = ElioTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = EbType.cardTitle.copy(fontWeight = FontWeight.Medium), color = c.text1)
            Text(hint, style = EbType.label.copy(fontWeight = FontWeight.Normal), color = c.text2)
        }
        StepButton("−", downDesc, onDown)
        Text(value, style = EbType.cardFigure, color = c.text1, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.width(64.dp))
        StepButton("+", upDesc, onUp)
    }
}

@Composable
private fun StepButton(glyph: String, description: String, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(
        Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).background(c.sunk, CircleShape), contentAlignment = Alignment.Center) {
            Text(glyph, style = EbType.cardFigure.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium), color = c.text1)
        }
    }
}

/** Hours on the axis 21:00 to 09:00 (33). */
private const val AX0 = 21f
private const val AX1 = 33f

private fun axisFraction(h: Float): Float = ((h - AX0) / (AX1 - AX0)).coerceIn(0f, 1f)

@Composable
private fun NightCard(alarm: LocalTime, needMin: Int, bed: LocalTime) {
    val c = ElioTheme.colors
    var bedH = bed.hour + bed.minute / 60f
    if (bedH < 12f) bedH += 24f
    val windH = bedH - 0.75f
    val wakeH = alarm.hour + alarm.minute / 60f + 24f
    val windT = FirstRunMath.lightsOut(alarm, needMin).minusMinutes(45)
    val windL = axisFraction(windH); val bedL = axisFraction(bedH); val wakeL = axisFraction(wakeH)
    val aria = "Wind-down from ${FirstRunMath.hm(windT)}, lights out ${FirstRunMath.hm(bed)}, alarm ${FirstRunMath.hm(alarm)}, ${FirstRunMath.dur(needMin)} of sleep."
    Column(
        Modifier.fillMaxWidth().background(c.sleep.tint, RoundedCornerShape(24.dp)).padding(16.dp).semantics(mergeDescendants = true) { contentDescription = "Your night" },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.so_lights_out_at), style = EbType.eyebrow, color = c.sleep.ink)
            Text(FirstRunMath.hm(bed), style = EbType.heroLarge.copy(letterSpacing = (-0.6).sp), color = c.text1)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp).semantics { contentDescription = aria }) {
            val w = maxWidth
            Box(Modifier.offset(y = 18.dp).fillMaxWidth().height(10.dp).background(c.sleep.fill.copy(alpha = 0.12f), RoundedCornerShape(5.dp)))
            Box(
                Modifier.offset(x = w * windL, y = 18.dp).width(w * (bedL - windL)).height(10.dp)
                    .background(c.sleepLight, RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp)),
            )
            Box(
                Modifier.offset(x = w * bedL, y = 18.dp).width(w * (wakeL - bedL)).height(10.dp)
                    .background(c.sleepDeep, RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp)),
            )
            Mark("Wind-down ${FirstRunMath.hm(windT)}", w * windL, 0f, 0.dp, c.sleep.ink)
            Mark("Lights out", w * bedL, 0.5f, 34.dp, c.sleep.ink)
            Mark("Alarm ${FirstRunMath.hm(alarm)}", w * wakeL, 1f, 0.dp, c.text1)
        }
        Text(stringResource(R.string.wind_down_starts_45_min_before_lights), style = EbType.headerDetail, color = c.sleep.ink)
    }
}

/** A chart label anchored at [x]: [frac] 0 starts there, 0.5 centres on it, 1 ends there. */
@Composable
private fun Mark(text: String, x: Dp, frac: Float, top: Dp, ink: Color) {
    Text(
        text, style = EbType.chartLabel, color = ink, maxLines = 1, softWrap = false,
        modifier = Modifier.offset(y = top).layout { m, cons ->
            val p = m.measure(cons.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
            layout(0, p.height) { p.place(x.roundToPx() - (p.width * frac).toInt(), 0) }
        },
    )
}

// ---- Step 5: Ready ----

@Composable
fun ReadyStep(connected: Boolean, nights: Int?, alarm: LocalTime, needMin: Int, age: Int? = null, restBpm: Int? = null) {
    val c = ElioTheme.colors
    val bed = FirstRunMath.lightsOut(alarm, needMin)
    val rest = restBpm ?: FirstRunMath.START_REST_BPM
    val max = FirstRunMath.maxBpm(age)
    val b = FirstRunMath.zones(age, rest)
    data class Know(val known: Boolean, val label: String, val value: String, val note: String, val bar: Boolean = false)
    val knows = listOf(
        if (connected && nights != null) Know(true, "Sleep need", FirstRunMath.dur(needMin), "From $nights nights in Health Connect")
        else Know(false, "Sleep need", FirstRunMath.dur(needMin), "A starting guess. Learned from your nights over two weeks"),
        Know(true, "Bedtime", FirstRunMath.hm(bed), "Alarm ${FirstRunMath.hm(alarm)} minus your need"),
        Know(true, "Heart-rate zones", "${b[0]}–$max bpm", if (restBpm != null) "Resting heart rate from your last 14 nights" else "Resting heart rate assumed $rest until your watch measures it"),
        Know(false, "Daily points", "${Defaults.GENERAL.startPts}", "Day 1 of 7. A starting budget until then; after, it’s your usual day plus 15%", bar = true),
        Know(false, "VO2 max", "—", "One 20-min run with your strap sets it"),
    )
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepHeading("You’re set. Here’s what Elio knows on day one.", "Plans get more personal each day. Nothing here needs you to do anything.")
        Column(Modifier.fillMaxWidth().background(c.card, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
            knows.forEachIndexed { i, k ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(28.dp).background(if (k.known) c.okTint else c.caffeine.tint, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (k.known) "✓" else "◷", style = EbType.chartLabel.copy(fontSize = 14.sp), color = if (k.known) c.okInk else c.caffeine.ink)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(k.label, style = EbType.cardTitle.copy(fontWeight = FontWeight.Medium), color = c.text1, modifier = Modifier.weight(1f))
                            Text(k.value, style = EbType.cardTitle, color = c.text1, maxLines = 1, softWrap = false)
                        }
                        Text(k.note, style = EbType.label.copy(fontWeight = FontWeight.Normal), color = c.text2)
                        if (k.bar) {
                            Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                for (d in 0 until 7) Box(Modifier.weight(1f).height(4.dp).background(if (d < 1) c.sleepDeep else c.sleepTrack, RoundedCornerShape(2.dp)))
                            }
                        }
                    }
                }
            }
        }
    }
}
