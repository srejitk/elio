package io.github.srejitk.elio.ui.screens.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.HeroCard
import io.github.srejitk.elio.ui.components.RangeMini
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.SubHeader
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.components.sparklineDescription
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.MoverDirection
import io.github.srejitk.elio.ui.state.MoverUi
import io.github.srejitk.elio.ui.state.SeriesDetailState
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** "14 Oct", or "Today" for [today]. */
internal fun shortDate(d: LocalDate, today: LocalDate?): String =
    if (d == today) "Today" else "${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)}"

/** "Wed 14 Oct", or "Today" for [today]: the label a tapped point shows. */
internal fun pointDate(d: LocalDate, today: LocalDate?): String =
    if (d == today) "Today" else "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)} ${shortDate(d, null)}"

/** A few dated x ticks for the series; first and last only ("30 days ago" / "Today") when it carries no dates. */
internal fun seriesTicks(state: SeriesDetailState): List<Pair<Int, String>> {
    val n = state.series.size
    if (n < 2) return emptyList()
    if (state.dates.size != n) return listOf(0 to "$n days ago", n - 1 to "Today")
    return io.github.srejitk.elio.ui.components.tickIndices(n).map { it to shortDate(state.dates[it], state.today) }
}

/** Where a value sits on the HRV chart's 44-68 ms axis: 0 at the bottom, 1 at the top, clamped. */
internal fun hrvFrac(v: Float): Float = ((v - HRV_LO) / (HRV_HI - HRV_LO)).coerceIn(0f, 1f)

private const val HRV_LO = 44f
private const val HRV_HI = 68f

/** A night outside the user's usual range; never true while there is no range yet. */
internal fun hrvOutside(v: Float, low: Float?, high: Float?): Boolean = low != null && high != null && (v < low || v > high)

/** Index of the lowest night among the last 14 (the first of equal ones, as the board does); null for no nights. */
internal fun hrvLowestNight(series: List<Float>): Int? {
    if (series.isEmpty()) return null
    val from = maxOf(0, series.size - 14)
    var best = from
    for (i in from until series.size) if (series[i] < series[best]) best = i
    return best
}

/** How far along the 90-day window a reading from [date] sits: 1 for today, 0 for 89 days ago or earlier. */
internal fun vo2DotFrac(date: LocalDate, today: LocalDate): Float =
    (1f - ChronoUnit.DAYS.between(date, today) / 89f).coerceIn(0f, 1f)

private const val HRV_FOOT = "HRV is the small variation between heartbeats, read while you sleep. " +
    "Higher than your own usual is better; comparing with other people is not useful."
private const val VO2_FOOT = "VO2 max is how much oxygen your body can use at full effort. " +
    "It is the best single sign of fitness, and it moves over months."
private const val HRV_NO_DEVICE_TEXT = "Resting heart rate and how much you slept tell most of the same story: a higher resting heart " +
    "after a short night means go lighter. Your plan still adjusts each morning."
private const val HRV_NO_DEVICE_FOOT = "A strap that records HRV adds this chart and a personal range."

// ---- the screens: header and hero, then the body --------------------------------------------------------

/** Page shell: back header, then the scrolling content. */
@Composable
internal fun DetailPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(ElioTheme.colors.base).safeDrawingPadding()) {
        SubHeader(title, onBack)
        Column(Modifier.verticalScroll(rememberScrollState()), content = content)
    }
}

/** The family-tinted hero: eyebrow and key value, then the two title lines. Falls back to [title]/[sub] without a [hero]. */
@Composable
internal fun DetailHero(hero: DetailHeroUi?, title: String, sub: String?, family: ActivityColors, modifier: Modifier = Modifier) {
    HeroCard(modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), tint = family.tint) {
        if (hero != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(hero.eyebrow, style = EbType.eyebrow, color = family.ink, modifier = Modifier.weight(1f))
                if (hero.key.isNotEmpty()) Text(
                    buildAnnotatedString {
                        append(hero.key)
                        if (hero.unit != null) withStyle(SpanStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium)) { append(" ${hero.unit}") }
                    },
                    style = EbType.rowTitle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold), color = family.ink,
                )
            }
        }
        Text(hero?.title1 ?: title, style = EbType.title, color = family.ink, modifier = Modifier.padding(top = if (hero != null) 10.dp else 0.dp))
        val t2 = hero?.title2 ?: sub
        if (!t2.isNullOrEmpty()) Text(t2, style = EbType.bodyLarge.copy(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold), color = family.ink)
    }
}

@Composable
fun SeriesDetailScreen(state: SeriesDetailState, onBack: () -> Unit) = SeriesDetailScreen(state, onBack, onStartRun = null)

@Composable
fun SeriesDetailScreen(state: SeriesDetailState, onBack: () -> Unit, onStartRun: (() -> Unit)?) {
    val vo2 = state.title == "VO2 max" || state.value.label == "VO2 max"
    DetailPage(state.title, onBack) {
        DetailHero(state.hero, state.headline, state.rangeLine.takeIf { state.hero == null }, ElioTheme.colors.meditation)
        if (vo2) Vo2DetailBody(state, onStartRun) else HrvDetailBody(state, onStartRun)
    }
}

// ---- shared body pieces ----------------------------------------------------------------------------------

@Composable
internal fun DetailBodyColumn(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

/** A chart card's head: 15/600 title and the 12 muted hint on the right. */
@Composable
internal fun ChartCardHead(title: String, hint: String?) {
    val c = ElioTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = EbType.cardTitle, color = c.text1, modifier = Modifier.weight(1f))
        if (!hint.isNullOrEmpty()) Text(hint, style = EbType.label, color = c.text3)
    }
}

/** The 14/20 reading under a chart; announces changes. */
@Composable
internal fun ReadingLine(text: String) {
    Text(text, style = EbType.body, color = ElioTheme.colors.text1, modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).semantics { liveRegion = LiveRegionMode.Polite })
}

/** A titled paragraph card ("What it means"). */
@Composable
internal fun TextCard(title: String, text: String) {
    val c = ElioTheme.colors
    SecondaryCard {
        Text(title, style = EbType.cardTitle, color = c.text1)
        Text(text, style = EbType.body, color = c.text2Strong, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Label left, value right, a hairline between rows. */
@Composable
internal fun NumbersCard(rows: List<Pair<String, String>>) {
    if (rows.isEmpty()) return
    val c = ElioTheme.colors
    SecondaryCard {
        rows.forEachIndexed { i, (label, value) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, style = EbType.body, color = c.text2, modifier = Modifier.weight(1f))
                Text(value, style = EbType.body.copy(fontWeight = FontWeight.Medium), color = c.text1)
            }
        }
    }
}

@Composable
internal fun DetailFoot(text: String) {
    if (text.isBlank()) return
    Text(text, style = EbType.label.copy(lineHeight = 17.sp), color = ElioTheme.colors.text3, modifier = Modifier.padding(horizontal = 4.dp))
}

/**
 * "What moves it" and "How to get more readings": a titled list of rows, each with an up or down arrow. A row whose [link]
 * is non-null is a button reading that link text ("Show that night"); others are plain.
 */
@Composable
internal fun MoversCard(title: String, movers: List<MoverUi>, link: (MoverUi) -> String? = { null }, onLink: (MoverUi) -> Unit = {}) {
    if (movers.isEmpty()) return
    val c = ElioTheme.colors
    SecondaryCard {
        Text(title, style = EbType.cardTitle, color = c.text1, modifier = Modifier.padding(bottom = 6.dp))
        movers.forEach { mv ->
            val l = link(mv)
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            Row(
                Modifier.fillMaxWidth().then(if (l != null) Modifier.pressClickable(role = Role.Button) { onLink(mv) } else Modifier).padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MoverBadge(mv.direction)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(mv.title, style = EbType.cardTitle, color = c.text1)
                    if (mv.line.isNotEmpty()) Text(mv.line, style = EbType.body, color = c.text2Strong)
                    if (l != null) Text(l, style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = c.meditation.ink, modifier = Modifier.heightIn(min = 24.dp))
                }
            }
        }
    }
}

/** 26 dp circle with an arrow: up reads green (it raises the number), down reads red. */
@Composable
private fun MoverBadge(direction: MoverDirection?) {
    val c = ElioTheme.colors
    val (bg, ink) = when (direction) {
        MoverDirection.UP -> c.okTint to c.okInk
        MoverDirection.DOWN -> c.walk.tint to c.walk.ink
        null -> c.sunk to c.text2
    }
    val up = direction != MoverDirection.DOWN
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(bg)
            .semantics { contentDescription = when (direction) { MoverDirection.UP -> "Raises it"; MoverDirection.DOWN -> "Lowers it"; null -> "" } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(13.dp)) {
            val w = size.width; val h = size.height
            val a = if (up) h * .8f else h * .2f; val b = if (up) h * .2f else h * .8f
            val dir = if (up) 1f else -1f
            val st = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(Path().apply { moveTo(w / 2f, a); lineTo(w / 2f, b) }, ink, style = st)
            drawPath(Path().apply { moveTo(w * .25f, b + dir * h * .25f); lineTo(w / 2f, b); lineTo(w * .75f, b + dir * h * .25f) }, ink, style = st)
        }
    }
}

// ---- HRV ---------------------------------------------------------------------------------------------------

/**
 * Below the hero: "Last 30 nights" (each night a dot on a 44-68 ms axis, your usual range shaded teal, the 7-night average
 * a line, tap a night to read it), "What moves it" (the rows that name the lowest night can show it on the chart), the
 * numbers and a foot. A strap with no HRV gets "What Elio uses instead".
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun HrvDetailBody(state: SeriesDetailState, onStartRun: (() -> Unit)? = null) {
    if (state.series.isEmpty()) {
        DetailBodyColumn {
            TextCard(stringResource(R.string.what_elio_uses_instead), state.explainer.ifBlank { HRV_NO_DEVICE_TEXT })
            DetailFoot(HRV_NO_DEVICE_FOOT)
        }
        return
    }
    val all = state.series
    val low = state.bandLow
    val high = state.bandHigh
    val hasBand = low != null && high != null
    var range by remember { mutableIntStateOf(0) }
    val can90 = all.size > 30 && hasBand
    val n = if (can90 && range == 0) 30 else all.size
    val from = all.size - n
    val data = all.drop(from)
    val dates = state.dates.takeIf { it.size == all.size }?.drop(from)
    val trend = state.trend.takeIf { it.size == all.size }?.drop(from)
    // keyed on the data too: a sync that changes the nights must not leave the pick on the wrong one
    var sel by remember(n, data) { mutableStateOf<Int?>(null) }
    val lowI = hrvLowestNight(data)
    val unit = "ms"

    fun read(i: Int): String {
        val who = when {
            i == data.lastIndex -> "Last night"
            dates != null -> pointDate(dates[i], null)
            else -> "Night ${i + 1}"
        }
        val v = data[i]
        val side = if (!hasBand) "" else if (v < low!!) ", below your range" else if (v > high!!) ", above your range" else ", in your range"
        val avg = trend?.getOrNull(i)?.let { " 7-night average ${it.roundToInt()} $unit." } ?: ""
        return "$who · ${v.roundToInt()} $unit$side.$avg"
    }

    DetailBodyColumn {
        SecondaryCard {
            ChartCardHead("Last $n nights", "Tap a night")
            if (can90) Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.CenterEnd) { RangeMini(listOf("30 days", "90 days"), range) { range = it } }
            Spacer(Modifier.height(10.dp))
            HrvChart(state, data, dates, trend, sel, low.takeIf { hasBand }, high.takeIf { hasBand }, ::read) { sel = if (it == sel) null else it }
            if (hasBand) {
                Spacer(Modifier.height(10.dp))
                HrvLegend()
            }
            Spacer(Modifier.height(10.dp))
            ReadingLine(
                sel?.let(::read) ?: state.rangeLine
                    ?: "Elio learns your normal range after 14 nights with HRV. ${data.size} so far.",
            )
        }
        NumbersCard(state.stats)
        MoversCard(
            state.moversTitle, state.movers,
            link = { mv ->
                if (lowI == null || !mv.line.startsWith("Your lowest")) null else if (sel == lowI) "Shown on the chart" else "Show that night"
            },
            onLink = { sel = lowI },
        )
        DetailFoot(state.explainer.ifBlank { HRV_FOOT })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HrvLegend() {
    val c = ElioTheme.colors
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        @Composable
        fun item(mark: @Composable () -> Unit, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            mark(); Text(text, style = EbType.label.copy(fontSize = 11.sp), color = c.text2)
        }
        item({ Box(Modifier.size(7.dp).clip(CircleShape).background(c.text3)) }, "A night")
        item({ Box(Modifier.size(7.dp).clip(CircleShape).background(c.caffeine.line)) }, "Outside your usual")
        item({ Box(Modifier.size(width = 12.dp, height = 2.dp).clip(CircleShape).background(c.meditation.ink.copy(alpha = .55f))) }, "7-night average")
    }
}

/** 150 high: y axis 44-68 ms with ticks at 50 and 60, left padding 26. */
@Composable
private fun HrvChart(
    state: SeriesDetailState, data: List<Float>, dates: List<LocalDate>?, trend: List<Float>?, sel: Int?,
    low: Float?, high: Float?, read: (Int) -> String, onPick: (Int) -> Unit,
) {
    val c = ElioTheme.colors
    val tm = rememberTextMeasurer()
    val n = data.size
    val ticks = seriesTicks(state.copy(series = data, dates = dates ?: emptyList(), trend = emptyList()))
    val dense = n > 45
    Box(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = sparklineDescription("HRV", data, "ms", low, high) }) {
        Canvas(Modifier.fillMaxSize()) {
            val left = 26.dp.toPx(); val plotW = size.width - left; val plotH = 132.dp.toPx()
            val axis = EbType.label.copy(fontSize = 10.sp, color = c.text3)

            fun x(i: Int) = left + (i + .5f) / n * plotW
            fun y(v: Float) = plotH * (1f - hrvFrac(v))
            sel?.let { drawRect(c.meditation.ink.copy(alpha = .07f), Offset(left + sel.toFloat() / n * plotW, 0f), Size(plotW / n, plotH)) }
            if (low != null && high != null) {
                drawRoundRect(c.meditation.tint, Offset(left, y(high)), Size(plotW, y(low) - y(high)), CornerRadius(4.dp.toPx()))
                val m = tm.measure("Your usual ${low.roundToInt()}–${high.roundToInt()} ms", EbType.label.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.meditation.ink))
                drawText(m, topLeft = Offset(size.width - 4.dp.toPx() - m.size.width, (y(high) - 14.dp.toPx()).coerceAtLeast(0f)))
            }
            listOf(50, 60).forEach { v ->
                val m = tm.measure("$v", axis)
                drawText(m, topLeft = Offset(0f, y(v.toFloat()) - m.size.height / 2f))
            }
            if (trend != null && n >= 2) {
                val p = Path()
                trend.forEachIndexed { i, v -> if (i == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v)) }
                drawPath(p, c.meditation.ink.copy(alpha = .55f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            data.forEachIndexed { i, v ->
                val last = i == n - 1
                val chosen = sel == i
                val r = (if (dense && !chosen && !last) 1.5.dp else if (last || chosen) 5.5.dp else 3.5.dp).toPx()
                val col = if (hrvOutside(v, low, high)) c.caffeine.line else if (last) c.meditation.ink else c.text3
                val at = Offset(x(i), y(v))
                if (chosen) { drawCircle(c.text1, r + 4.dp.toPx(), at); drawCircle(c.card, r + 2.dp.toPx(), at) } else if (last) drawCircle(c.card, r + 3.dp.toPx(), at)
                drawCircle(col, r, at)
            }
            ticks.forEachIndexed { k, (i, label) ->
                val m = tm.measure(label, axis.copy(fontWeight = if (i == n - 1) FontWeight.Bold else FontWeight.Normal, color = if (i == n - 1) c.text1 else c.text3))
                val w = m.size.width.toFloat()
                val tx = when (k) { 0 -> x(i) - w * .3f; ticks.lastIndex -> x(i) - w * .7f; else -> x(i) - w / 2f }
                drawText(m, topLeft = Offset(tx.coerceIn(0f, size.width - w), 136.dp.toPx()))
            }
        }
        Row(Modifier.padding(start = 26.dp).fillMaxWidth().height(132.dp)) {
            repeat(n) { i ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().testTag("hrv-night-$i")
                        .semantics { contentDescription = read(i); selected = i == sel }
                        .pressClickable(role = Role.Tab, scale = 1f) { onPick(i) },
                )
            }
        }
    }
}

// ---- VO2 max -------------------------------------------------------------------------------------------------

/**
 * Below the hero: "Last 90 days" with one dot and a ghost dashed line (each outdoor run can add a dot), the numbers, and
 * "How to get more readings". With no estimate yet the card says so and the title becomes "How to get a reading"; a
 * "Start a run" pill follows when [onStartRun] is set.
 */
@Composable
fun Vo2DetailBody(state: SeriesDetailState, onStartRun: (() -> Unit)? = null) {
    val has = state.series.isNotEmpty()
    val unit = state.value.unit.ifBlank { "ml/kg/min" }
    val lastDate = state.dates.lastOrNull().takeIf { state.dates.size == state.series.size }
    val reading = if (has) {
        val who = lastDate?.let { pointDate(it, null) + " · " } ?: ""
        val tail = if (state.series.size > 1) "It changes slowly, so look at months, not days."
        else "It changes slowly, so one reading is a starting point, not a trend."
        "$who${state.value.value} $unit${if (lastDate != null) ", from an outdoor run" else ""}. $tail"
    } else {
        "VO2 max is estimated from outdoor runs with GPS. Elio has not had one yet."
    }
    DetailBodyColumn {
        SecondaryCard {
            ChartCardHead(stringResource(R.string.last_90_days), if (has && lastDate != null) "From your run on ${pointDate(lastDate, null)}" else null)
            Spacer(Modifier.height(10.dp))
            Vo2Chart(state, has)
            Spacer(Modifier.height(10.dp))
            ReadingLine(reading)
        }
        if (has) NumbersCard(state.stats)
        MoversCard(state.moversTitle, state.movers)
        if (!has && onStartRun != null) ActionPill(stringResource(R.string.start_a_run), onClick = onStartRun, modifier = Modifier.fillMaxWidth())
        DetailFoot(state.explainer.ifBlank { VO2_FOOT })
    }
}

@Composable
private fun Vo2Chart(state: SeriesDetailState, has: Boolean) {
    val c = ElioTheme.colors
    val tm = rememberTextMeasurer()
    val today = state.today
    val axisLabels = if (today != null) listOf(shortDate(today.minusDays(89), null), shortDate(today.minusDays(43), null), "Today")
    else listOf("90 days ago", "", "Today")
    val ghost = if (has) "Each outdoor run can add a dot here" else "Your first estimate lands here after an outdoor run"
    val dots = if (!has) emptyList() else if (state.dates.size == state.series.size && today != null) state.dates.map { vo2DotFrac(it, today) } else listOf(.978f)
    Box(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = if (has) "VO2 max, ${state.value.value} ${state.value.unit}, one chart for the last 90 days" else "VO2 max, no estimate yet" }) {
        Canvas(Modifier.fillMaxSize()) {
            val left = 26.dp.toPx(); val plotW = size.width - left; val mid = 66.dp.toPx()
            drawLine(c.outline, Offset(left, mid), Offset(size.width, mid), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            dots.forEach { f ->
                val at = Offset(left + f * plotW, mid)
                drawCircle(c.card, 8.5.dp.toPx(), at)
                drawCircle(c.meditation.ink, 5.5.dp.toPx(), at)
            }
            val axis = EbType.label.copy(fontSize = 10.sp, color = c.text3)
            axisLabels.forEachIndexed { k, s ->
                if (s.isEmpty()) return@forEachIndexed
                val m = tm.measure(s, axis.copy(fontWeight = if (k == 2) FontWeight.Bold else FontWeight.Normal, color = if (k == 2) c.text1 else c.text3))
                val tx = when (k) { 0 -> left; 1 -> left + (plotW - m.size.width) / 2f; else -> size.width - m.size.width }
                drawText(m, topLeft = Offset(tx, 136.dp.toPx()))
            }
        }
        Text(ghost, style = EbType.label, color = c.text3, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.TopCenter).padding(start = 26.dp, top = 76.dp))
    }
}

@Preview(showBackground = true, heightDp = 800) @Composable private fun HrvLight() = ElioTheme(false) { SeriesDetailScreen(DetailSamples.hrv, onBack = {}) }

@Preview(showBackground = true, heightDp = 800, backgroundColor = 0xFF151411) @Composable private fun Vo2Dark() = ElioTheme(true) { SeriesDetailScreen(DetailSamples.vo2, onBack = {}) }
