package io.github.srejitk.elio.ui.screens.meditation

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.KeepScreenOn
import io.github.srejitk.elio.ui.components.SubHeader
import io.github.srejitk.elio.ui.state.MeditationMode
import io.github.srejitk.elio.ui.state.MeditationState
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.NightTheme
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/** mm:ss as the design's timer reads it; 372 -> "06:12". */
internal fun timerText(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

private const val BREATH_SEC = 10
private const val IN_SEC = 4

/** Orb scale at [t] seconds into a breath: 0.62 to 1 over the 4 s in-breath, back over the 6 s out-breath. */
internal fun orbScale(t: Float): Float {
    val p = if (t < IN_SEC) t / IN_SEC else 1f - (t - IN_SEC) / (BREATH_SEC - IN_SEC)
    val e = p * p * (3 - 2 * p) // smoothstep, an ease in and out
    return .62f + .38f * e
}

private fun animationsOff(context: android.content.Context): Boolean =
    runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

@Composable
private fun Orb(state: MeditationState, bpm: Int?) {
    val n = ElioTheme.colors.night
    val running = state.mode == MeditationMode.RUNNING
    val off = animationsOff(LocalContext.current)
    val t by if (running && !off) {
        rememberInfiniteTransition(label = "breath").animateFloat(0f, BREATH_SEC.toFloat(), infiniteRepeatable(tween(BREATH_SEC * 1000, easing = LinearEasing)), label = "t")
    } else animateFloatAsState(0f, label = "t0")
    val inBreath = t < IN_SEC
    val secsLeft = if (inBreath) ceil(IN_SEC - t).toInt() else ceil(BREATH_SEC - t).toInt()
    val scale = when {
        running && off -> if (inBreath) 1f else .62f
        running -> orbScale(t)
        else -> .66f
    }
    val desc = when {
        running -> (if (inBreath) "Breathe in" else "Breathe out") + ". " + timerText(state.totalSec - state.remainingSec) + " of 10 minutes."
        else -> "Heart rate ${bpm ?: 0} bpm"
    }
    Box(Modifier.size(248.dp).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            if (running && !off) {
                val hs = .7f + .42f * (scale - .62f) / .38f
                val ha = (.35f * (scale - .62f) / .38f)
                drawCircle(Brush.radialGradient(0f to n.accent.copy(alpha = 0f), .45f to n.accent.copy(alpha = 0f), .70f to n.accent.copy(alpha = .55f * ha / .35f), .72f to n.accent.copy(alpha = 0f), center = center, radius = r), r * hs, center)
            }
            val rr = r * scale
            drawCircle(n.glow, rr * 1.18f, center)
            drawCircle(
                Brush.radialGradient(0f to n.orbInner, .48f to n.orbMid, 1f to n.orbOuter, center = Offset(center.x, size.height * .4f), radius = rr * 1.15f),
                rr, center,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (running) (if (inBreath) "In" else "Out") else (bpm ?: 0).toString(),
                style = EbType.numeralNight.copy(fontSize = if (running) 34.sp else 44.sp, lineHeight = 40.sp), color = Color.White,
            )
            Text(if (running) secsLeft.toString() else "bpm now", style = EbType.label.copy(fontSize = 13.sp), color = Color.White.copy(alpha = .75f))
        }
    }
}

/** Heart rate (bpm) [sec] seconds into a sit that began at [h0]; eases toward 61 with a faint wobble. */
private fun hrAt(sec: Float, h0: Int): Float = 61f + (h0 - 61f) * exp(-sec / 260f) + .8f * sin(sec / 37f) * minOf(1f, sec / 60f)

private fun titleSub(state: MeditationState): Pair<String, String> {
    val sub = "A slower body is a better start to tonight."
    return when (state.mode) {
        MeditationMode.READY -> "Ten quiet minutes." to "Sit comfortably and settle in."
        MeditationMode.RUNNING -> "Breathe out longer than in." to "Nothing to do but breathe."
        MeditationMode.FINISHED -> {
            val a = state.hrStart
            val b = state.hrNow
            val ended = state.remainingSec > 0
            (if (ended) "Done. Nicely settled."
            else if (a != null && b != null && a > b) "Heart rate eased by ${a - b} bpm."
            else "Ten minutes done.") to sub
        }
    }
}

@Composable
private fun Progress(state: MeditationState, elapsedSec: Int) {
    val n = ElioTheme.colors.night
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().semantics { contentDescription = "Time ${timerText(elapsedSec)} of ${timerText(state.totalSec)}" }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val el = elapsedSec / 60f
            for (i in 0 until 10) {
                val f = (el - i * (state.totalSec / 600f)).coerceIn(0f, 1f)
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(n.divider)) {
                    Box(Modifier.fillMaxWidth(f).height(6.dp).background(n.accent))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.minute_1), style = EbType.label, color = n.faint)
            Text("${timerText(elapsedSec)} of ${timerText(state.totalSec)}", style = EbType.label, color = n.faint)
            Text(stringResource(R.string.minute_10), style = EbType.label, color = n.faint)
        }
    }
}

@Composable
private fun HrBars(state: MeditationState) {
    val n = ElioTheme.colors.night
    val bars = state.hrBars
    val rest = state.restingBpm ?: 61
    val h0 = state.hrStart ?: bars.firstOrNull() ?: 68
    val lo = 56f
    val hi = max(76f, h0 + 4f)
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        val slots = 31
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (slots - 1)) / slots
        val hgt = size.height
        for (i in 0 until slots) {
            val v = bars.getOrNull(i)
            val h = if (v == null) 2.dp.toPx() else ((v - lo) / (hi - lo) * hgt).coerceIn(2.dp.toPx(), hgt)
            val col = when {
                v == null -> n.divider
                i == bars.lastIndex -> n.ink
                else -> n.barBase
            }
            drawRoundRect(col, Offset(i * (w + gap), hgt - h), Size(w, h), CornerRadius(2.dp.toPx(), 2.dp.toPx()))
        }
        val ry = hgt - (rest - lo) / (hi - lo) * hgt
        drawLine(n.ink.copy(alpha = .7f), Offset(0f, ry), Offset(size.width, ry), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
    }
}

@Composable
private fun HrCard(state: MeditationState, elapsedSec: Int) {
    val n = ElioTheme.colors.night
    val ready = state.mode == MeditationMode.READY
    val finished = state.mode == MeditationMode.FINISHED
    val start = state.hrStart
    val now = state.hrNow
    val rest = state.restingBpm ?: 61
    val line = when {
        ready -> "${start ?: 0} bpm · resting before you start"
        finished -> "${start ?: 0} → ${now ?: start ?: 0} bpm"
        else -> "Started ${start ?: 0} · now ${now ?: start ?: 0}"
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(n.card).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.heart_rate), style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = n.ink)
            Text(line, style = EbType.label.copy(fontSize = 13.sp), color = n.text2, modifier = Modifier.padding(start = 8.dp), textAlign = TextAlign.End)
        }
        if (!ready) {
            Box(Modifier.semantics { contentDescription = "Heart rate during the session, every 20 seconds, against your resting $rest." }) { HrBars(state) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(12.dp, 2.dp)) {
                    drawLine(n.ink.copy(alpha = .7f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
                }
                Text("Your resting heart rate, $rest · a bar every 20 s", style = EbType.label.copy(fontSize = 11.sp), color = n.faint, modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (ready) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.it_costs_nothing), style = EbType.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = n.text1)
                    Text(stringResource(R.string.your_pts_stay_where_they_are), style = EbType.label.copy(fontSize = 13.sp), color = n.text2)
                }
                Text(stringResource(R.string.n0_pts), style = EbType.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = n.text1)
            }
        }
        if (finished) {
            Column {
                CardRow("Time", timerText(elapsedSec))
                CardRow("Heart rate", "${start ?: 0} → ${now ?: start ?: 0} bpm")
            }
        }
    }
}

@Composable
private fun CardRow(label: String, value: String) {
    val n = ElioTheme.colors.night
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(n.divider))
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = EbType.caption, color = n.text2)
            Text(value, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = n.text1)
        }
    }
}

@Composable
private fun NightPill(label: String, onClick: () -> Unit) {
    val n = ElioTheme.colors.night
    Box(
        Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(30.dp)).background(n.accent).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = EbType.rowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = n.pillInk) }
}

@Composable
private fun MeditationBody(state: MeditationState, onStart: () -> Unit, onEndEarly: () -> Unit, onDone: () -> Unit, doneLabel: String) {
    val n = ElioTheme.colors.night
    val (title, sub) = titleSub(state)
    val elapsedSec = (state.totalSec - state.remainingSec).coerceIn(0, state.totalSec)
    val running = state.mode == MeditationMode.RUNNING
    val ready = state.mode == MeditationMode.READY
    val settled = running && elapsedSec > 45
    val bg by animateColorAsState(if (settled) n.bgSettled else n.bg, tween(2000), label = "bg")
    val chrome by animateFloatAsState(if (settled) .35f else 1f, tween(1200), label = "chrome")
    val progressA by animateFloatAsState(if (settled) .55f else 1f, tween(1200), label = "progress")
    val pace by animateFloatAsState(if (running) 1f else 0f, tween(1000), label = "pace")
    val bpm = if (state.mode == MeditationMode.FINISHED) state.hrNow ?: state.hrStart else state.hrStart
    KeepScreenOn(running)
    Column(Modifier.fillMaxSize().background(bg).safeDrawingPadding()) {
        Box(Modifier.alpha(chrome)) { SubHeader(stringResource(R.string.meditation), onDone) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 14.dp).heightIn(min = 84.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = EbType.title.copy(fontSize = 26.sp, lineHeight = 32.sp), color = n.text1)
                Text(sub, style = EbType.rowTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.Normal), color = n.text2)
            }
            Spacer(Modifier.height(16.dp))
            Orb(state, bpm)
            Text(stringResource(R.string.in_for_4_out_for_6_6), style = EbType.label.copy(fontSize = 13.sp), color = n.faint, modifier = Modifier.padding(top = 18.dp).height(18.dp).alpha(pace))
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!ready) Box(Modifier.alpha(progressA)) { Progress(state, elapsedSec) }
                HrCard(state, elapsedSec)
            }
            Spacer(Modifier.height(12.dp))
        }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 18.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (state.mode) {
                MeditationMode.READY -> {
                    NightPill("Start 10 min", onStart)
                    Text(
                        stringResource(R.string.a_bell_starts_and_ends_it_the), style = EbType.label, color = n.faint,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                MeditationMode.RUNNING -> Box(
                    Modifier.alpha(chrome).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onEndEarly).padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(R.string.end_early), style = EbType.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = n.faint) }
                MeditationMode.FINISHED -> NightPill(doneLabel, onDone)
            }
        }
    }
}

@Composable
fun MeditationScreen(state: MeditationState, onStart: () -> Unit, onEndEarly: () -> Unit, onDone: () -> Unit, doneLabel: String = "Back to Now") {
    NightTheme { MeditationBody(state, onStart, onEndEarly, onDone, doneLabel) }
}

object MeditationSamples {
    private fun bars(h0: Int, upToSec: Int) = (0..upToSec step 20).map { kotlin.math.round(hrAt(it.toFloat(), h0)).toInt() }
    val ready = MeditationState(MeditationMode.READY, 600, 600, 68, 68, "", emptyList(), 61)
    val running = MeditationState(MeditationMode.RUNNING, 600, 228, 68, 64, "", bars(68, 372), 61)

    /** Past 45 s: the background has darkened and the chrome has stepped back. */
    val settled = MeditationState(MeditationMode.RUNNING, 600, 540, 68, 67, "", bars(68, 60), 61)
    val finished = MeditationState(MeditationMode.FINISHED, 600, 0, 68, 62, "Ten minutes done.", bars(68, 600), 61)
    val endedEarly = MeditationState(MeditationMode.FINISHED, 600, 228, 68, 64, "", bars(68, 372), 61)
}

@Preview(showBackground = true) @Composable private fun MedRunning() = ElioTheme(false) { MeditationScreen(MeditationSamples.running, {}, {}, {}) }

@Preview(showBackground = true) @Composable private fun MedFinished() = ElioTheme(true) { MeditationScreen(MeditationSamples.finished, {}, {}, {}) }
