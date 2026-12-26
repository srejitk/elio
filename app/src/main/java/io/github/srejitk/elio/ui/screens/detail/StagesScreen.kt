package io.github.srejitk.elio.ui.screens.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Stage
import io.github.srejitk.elio.ui.components.SubHeader
import io.github.srejitk.elio.ui.state.StageSpanUi
import io.github.srejitk.elio.ui.state.StageUi
import io.github.srejitk.elio.ui.state.StagesState
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import kotlin.math.roundToInt

@Composable
internal fun Headline(text: String) =
    Text(text, style = EbType.title, color = ElioTheme.colors.text1, modifier = Modifier.padding(bottom = 4.dp))

private fun stageName(s: Stage) = when (s) { Stage.LIGHT -> "Light"; Stage.DEEP -> "Deep"; Stage.REM -> "REM"; Stage.AWAKE -> "Awake" }

@Composable
private fun stageColor(s: Stage): Color {
    val st = ElioTheme.colors.stages
    return when (s) { Stage.DEEP -> st.deep; Stage.REM -> st.rem; Stage.LIGHT -> st.light; Stage.AWAKE -> st.awake }
}

/** Page shell for the r1 sub-screens: sub-header, then full-width scrolling content (each block sets its own insets). */
@Composable
internal fun SleepSubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(ElioTheme.colors.base).safeDrawingPadding()) {
        SubHeader(title, onBack)
        Column(Modifier.verticalScroll(rememberScrollState()), content = content)
    }
}

/** `.headline`: 28/32 title and a secondary body line, 20dp inset. */
@Composable
internal fun SleepHeadline(title: String, sub: String?) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
        Text(title, style = EbType.title, color = c.text1)
        if (!sub.isNullOrEmpty()) Text(sub, style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 8.dp))
    }
}

/** `.card-sm`: radius 20, card fill, inset ring, 12dp above, 20dp side margins. */
@Composable
internal fun SleepCardSm(padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp).fillMaxWidth().clip(shape).background(c.card)
            .border(1.dp, c.ring, shape).padding(padding),
        content = content,
    )
}

/** Stages page: header, then the detail body (the hero and metric chips arrive with the Details navigation, T54). */
@Composable
fun StagesScreen(state: StagesState, onBack: () -> Unit) {
    SleepSubPage("Sleep stages", onBack) {
        val h = state.hero
        if (h != null) SleepHeadline(h.title1, h.title2) else SleepHeadline(state.title, state.line)
        StagesDetailBody(state)
        Spacer(Modifier.height(32.dp))
    }
}

internal const val STAGES_EXPLAIN = "Deep sleep restores the body. REM helps memory and mood."

/** A lane is full strength unless another stage is picked, then it drops to a quarter. */
internal fun laneAlpha(picked: Stage?, lane: Stage): Float = if (picked == null || picked == lane) 1f else 0.25f

/** Places the child so its centre sits at [frac] of the parent width, kept inside the parent. */
internal fun Modifier.centeredAt(frac: Float): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
    layout(c.maxWidth, p.height) { p.place((frac * c.maxWidth - p.width / 2f).toInt().coerceIn(0, (c.maxWidth - p.width).coerceAtLeast(0)), 0) }
}

private val LANES = listOf(Stage.AWAKE, Stage.REM, Stage.LIGHT, Stage.DEEP)

/** "07:20" to minutes after midnight, null when empty or malformed. */
private fun clockMinutes(s: String): Int? {
    val p = s.split(":")
    val h = p.getOrNull(0)?.toIntOrNull() ?: return null
    val m = p.getOrNull(1)?.toIntOrNull() ?: return null
    return h * 60 + m
}

private fun clock(min: Int): String { val m = ((min % 1440) + 1440) % 1440; return "%02d:%02d".format(m / 60, m % 60) }

/** Where half the deep sleep was done, as a fraction of the night; null with no deep spans. */
private fun halfDeepX(spans: List<StageSpanUi>): Float? {
    val deep = spans.filter { it.stage == Stage.DEEP }.sortedBy { it.startX }
    val total = deep.sumOf { (it.endX - it.startX).toDouble() }.toFloat()
    if (total <= 0f) return null
    var run = 0f
    for (d in deep) {
        val len = d.endX - d.startX
        if (run + len >= total / 2f) return d.startX + (total / 2f - run)
        run += len
    }
    return null
}

/** Everything below the hero on Stages: last night's hypnogram and the four stage rows, or the no-stages card. */
@Composable
fun StagesDetailBody(state: StagesState) {
    val c = ElioTheme.colors
    if (state.stages.isEmpty()) {
        SleepCardSm(16.dp) {
            Text(stringResource(R.string.what_elio_uses_instead), style = EbType.cardTitle, color = c.text1)
            Text(
                stringResource(R.string.your_strap_still_sends_when_you_fell),
                style = EbType.body, color = c.text1, modifier = Modifier.padding(top = 12.dp).testTag("no-stages"),
            )
        }
        Foot("A strap that records stages adds this chart. Nothing else on Sleep changes.")
        return
    }
    var picked by rememberSaveable { mutableStateOf<Stage?>(null) }
    val bed = clockMinutes(state.startLabel); val up = clockMinutes(state.endLabel)
    val span = if (bed != null && up != null) ((up - bed + 1440) % 1440).coerceAtLeast(1) else null
    val halfX = halfDeepX(state.spans)
    val halfTime = if (halfX != null && bed != null && span != null) clock(bed + (halfX * span).toInt()) else null
    val min = { s: Stage -> state.stages.filter { it.stage == s }.sumOf { it.minutes } }
    val asleep = Stage.values().filter { it != Stage.AWAKE }.sumOf { min(it) }
    val spells = state.spans.count { it.stage == Stage.AWAKE }
    val maxAsleep = Stage.values().filter { it != Stage.AWAKE }.maxOf { min(it) }.coerceAtLeast(1)
    fun share(s: Stage) = if (asleep > 0) (min(s) * 100f / asleep).roundToInt() else 0
    fun dur(s: Stage) = if (s == Stage.AWAKE) "${min(s)} min" else Format.duration(min(s))
    val say = mapOf(
        Stage.AWAKE to "Awake \u00b7 ${min(Stage.AWAKE)} min" + (if (spells > 0) " in $spells short ${if (spells == 1) "spell" else "spells"}" else "") +
            (if (min(Stage.AWAKE) < 30) ". Nothing you would remember." else "."),
        Stage.REM to "REM \u00b7 ${dur(Stage.REM)}, ${share(Stage.REM)}% of your sleep. It grows longer towards morning, as it should.",
        Stage.LIGHT to "Light \u00b7 ${dur(Stage.LIGHT)}, ${share(Stage.LIGHT)}% of your sleep. Most of a night is light sleep.",
        Stage.DEEP to "Deep \u00b7 ${dur(Stage.DEEP)}, ${share(Stage.DEEP)}% of your sleep." + (halfTime?.let { " Half of it was done by $it." } ?: ""),
    )
    val reading = picked?.let { say.getValue(it) }
        ?: ((halfTime?.let { "Half your deep sleep landed before $it. " } ?: "") + "Tap a stage to see it on its own.")
    SleepCardSm(16.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.last_night), style = EbType.cardTitle, color = c.text1)
            if (state.startLabel.isNotEmpty() && state.endLabel.isNotEmpty()) Text("${state.startLabel} \u2013 ${state.endLabel}", style = EbType.headerDetail, color = c.text2)
        }
        val hair = c.divider
        Box(
            Modifier.fillMaxWidth().padding(top = 12.dp)
                .semantics { contentDescription = "Sleep stages from ${state.startLabel} to ${state.endLabel}. Awake ${min(Stage.AWAKE)} min." }
                .drawWithContent {
                    drawContent()
                    if (halfX != null) {
                        val x = 44.dp.toPx() + halfX * (size.width - 44.dp.toPx())
                        drawLine(c.text1, Offset(x, 0f), Offset(x, size.height - 18.dp.toPx()), 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                    }
                },
        ) {
            Column {
                LANES.forEach { stage ->
                    Row(Modifier.fillMaxWidth().height(26.dp).alpha(laneAlpha(picked, stage)).testTag("lane-${stage.name}")) {
                        Text(stageName(stage), Modifier.width(44.dp).padding(top = 6.dp), style = EbType.chartLabel.copy(fontWeight = if (picked == stage) FontWeight.Bold else FontWeight.Normal), color = c.text2, maxLines = 1)
                        val col = stageColor(stage)
                        Canvas(Modifier.weight(1f).fillMaxHeight()) {
                            drawLine(hair, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                            state.spans.filter { it.stage == stage }.forEach { sp ->
                                val a = sp.startX.coerceIn(0f, 1f) * size.width; val b = sp.endX.coerceIn(0f, 1f) * size.width
                                drawRoundRect(col, Offset(a, 4.dp.toPx()), Size((b - a).coerceAtLeast(2.dp.toPx()), size.height - 8.dp.toPx()), CornerRadius(3.dp.toPx()))
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(start = 44.dp).height(18.dp)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.dividerStrong))
                    if (bed != null && span != null) (0..22 step 2).forEach { h ->
                        val off = ((h * 60 - bed) % 1440 + 1440) % 1440
                        if (off in 1 until span) Text("%02d:00".format(h), Modifier.padding(top = 4.dp).centeredAt(off.toFloat() / span), style = EbType.chartLabel.copy(fontWeight = FontWeight.Normal), color = c.text3, maxLines = 1)
                    }
                }
            }
        }
        if (halfTime != null) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.width(10.dp).height(2.dp).padding(end = 0.dp)) {
                    drawLine(c.text1, Offset(0f, 1.dp.toPx()), Offset(size.width, 1.dp.toPx()), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
                }
                Text("Half your deep sleep was done by $halfTime", Modifier.padding(start = 6.dp), style = EbType.axis, color = c.text2)
            }
        }
        Column(Modifier.padding(top = 12.dp)) {
            LANES.forEach { stage ->
                val on = picked == stage
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("stage-row-${stage.name}")
                        .semantics { selected = on }
                        .clickable(role = Role.Button) { picked = if (on) null else stage },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(stageColor(stage)))
                    Text(stageName(stage), Modifier.width(56.dp), style = EbType.body.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium), color = c.text1, maxLines = 1)
                    Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.sunk)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth((min(stage).toFloat() / maxAsleep).coerceIn(0f, 1f)).clip(RoundedCornerShape(4.dp)).background(stageColor(stage)))
                    }
                    Text(
                        dur(stage) + if (stage == Stage.AWAKE) "" else " \u00b7 ${share(stage)}%", Modifier.widthIn(min = 92.dp),
                        style = EbType.body, color = c.text1, textAlign = TextAlign.End, maxLines = 1,
                    )
                }
            }
        }
        Text(reading, style = EbType.body, color = c.text1, modifier = Modifier.padding(top = 12.dp).testTag("stages-reading"), minLines = 2)
    }
    Foot("Stages are estimated by your strap from movement and heart rate. Read them as a rough guide to one night, not a measurement.")
}

@Composable
private fun Foot(text: String) =
    Text(text, style = EbType.label.copy(lineHeight = 17.sp), color = ElioTheme.colors.text3, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))

@Preview(showBackground = true, heightDp = 800) @Composable private fun StagesLight() = ElioTheme(false) { StagesScreen(DetailSamples.stages) {} }

@Preview(showBackground = true, heightDp = 800, backgroundColor = 0xFF151411) @Composable private fun StagesDark() = ElioTheme(true) { StagesScreen(DetailSamples.stages) {} }
