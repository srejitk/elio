package io.github.srejitk.elio.ui.screens.week

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.BottomBar
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.Eyebrow
import io.github.srejitk.elio.ui.components.FlatCard
import io.github.srejitk.elio.ui.components.ForecastChip
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.HeroCard
import io.github.srejitk.elio.ui.components.ListCard
import io.github.srejitk.elio.ui.components.ListRow
import io.github.srejitk.elio.ui.components.Scene
import io.github.srejitk.elio.ui.components.SceneCallout
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.Stat3
import io.github.srejitk.elio.ui.components.SubHeader
import io.github.srejitk.elio.ui.components.elioContentSize
import io.github.srejitk.elio.ui.components.growFromBaseline
import io.github.srejitk.elio.ui.components.selectedRing
import io.github.srejitk.elio.ui.state.DayBlockKind
import io.github.srejitk.elio.ui.state.DayBlockUi
import io.github.srejitk.elio.ui.state.DayDetailState
import io.github.srejitk.elio.ui.state.DayTileUi
import io.github.srejitk.elio.ui.state.DayTone
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import java.time.LocalDate

/** One block on the day's line: [startHour] on the 08:00 to 04:00 axis (hours past midnight, 24+ is after midnight). */
data class DayMark(val startHour: Float, val durationMin: Int, val activity: Activity? = Activity.WALK)

/**
 * The scene's line. [bedHour] and [bedLabel] put the moon at the right end ("Bed 05:10"); [bigIndex] and [bigLabel] name the biggest block.
 * Forecast: [planned] draws dashed, [forecastBudgetLabel] is the budget caption ("Budget about 330").
 */
data class DayLine(
    val marks: List<DayMark> = emptyList(), val bedHour: Float? = null, val bedLabel: String? = null,
    val bigIndex: Int = -1, val bigLabel: String? = null, val forecastBudgetLabel: String? = null,
)

private const val T0 = 8f
private const val T1 = 30f
private const val X0 = 20f
private const val X1 = 370f
private const val LY = 88f
private const val BX = 20f
private const val BW = 350f
private const val BY = 146f
private const val BH = 24f

private fun hx(t: Float) = X0 + (t - T0) * (X1 - X0) / (T1 - T0)

@Composable
fun DayDetailScreen(state: DayDetailState, onBack: () -> Unit) = DayDetailScreen(state, onBack, onPrev = {})

@Composable
fun DayDetailScreen(
    state: DayDetailState, onBack: () -> Unit,
    onPrev: () -> Unit = {}, onNext: () -> Unit = {}, onSession: (String) -> Unit = {}, onNight: () -> Unit = {}, onPlan: () -> Unit = {},
    line: DayLine = state.line, forecast: Boolean = false, headline: String? = state.headline, sub: String? = state.sub,
    plannedLabel: String? = null, nightSub: String? = state.nightSub, planActionLabel: String = "Plan strength", why: String? = null,
    onDay: (LocalDate) -> Unit = {}, onToday: () -> Unit = {},
) {
    if (!forecast && state.strip.isNotEmpty()) {
        PastDay(state, onBack, onPrev, onNext, onSession, onNight, onDay, onToday, headline, sub, nightSub)
        return
    }
    val c = ElioTheme.colors
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            SubHeader(state.title, onBack, trailing = {
                NavChevron(false, stringResource(R.string.previous_day), onPrev)
                NavChevron(true, stringResource(R.string.next_day), onNext)
            })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                val big = line.bigLabel != null || forecast
                val sceneH = if (big) 206.dp else 158.dp
                Scene(sceneH) {
                    DayScene(state, line, forecast, plannedLabel, big)
                    if (forecast) ForecastChip(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 20.dp))
                }
                if (headline != null) {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                        Text(headline, style = EbType.title.copy(fontSize = 28.sp, lineHeight = 32.sp), color = c.text1)
                        if (sub != null) Text(sub, style = EbType.body.copy(fontSize = 15.sp), color = c.text2, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    if (!forecast) {
                        Box(Modifier.elioContentSize()) { ListCard(stringResource(R.string.activities)) {
                            if (state.rows.isEmpty()) Text(stringResource(R.string.no_workouts), style = EbType.body, color = c.text2, modifier = Modifier.padding(vertical = 12.dp))
                            val shown = if (expanded) state.rows else state.rows.take(3)
                            shown.forEach { r -> ListRow(r.title, r.subtitle, "${Format.count(r.pts)} pts", chevron = r.canOpen, onClick = if (r.canOpen) ({ onSession(r.id) }) else null) }
                            val more = state.rows.size - 3
                            if (more > 0 && !expanded) ListRow(state.moreLine ?: "$more more walks", chevron = true, onClick = { expanded = true })
                        } }
                        if (state.slept != null) {
                            ListCard(stringResource(R.string.that_night)) {
                                ListRow(state.slept, nightSub ?: listOfNotNull(state.bed?.let { "In bed $it" }, state.wake?.let { "up $it" }).joinToString(" · "),
                                    chevron = true, onClick = onNight)
                            }
                        } else if (state.sleepLine.isNotEmpty()) {
                            ListCard(stringResource(R.string.that_night)) { ListRow(state.sleepLine) }
                        }
                    }
                    val stats = if (state.stats.isNotEmpty()) state.stats else listOfNotNull(("Points" to Format.count(state.spentPts)), state.budgetPts?.let { "Budget" to Format.count(it) })
                    FlatCard { Stat3(stats.take(3)) }
                    if (forecast && why != null) FlatCard { Text(why, style = EbType.body, color = c.text2) }
                }
                if (forecast) Box(Modifier.height(96.dp))
            }
        }
        if (forecast) Box(Modifier.align(Alignment.BottomCenter)) { BottomBar { ActionPill(planActionLabel, onClick = onPlan, modifier = Modifier.fillMaxWidth()) } }
    }
}

@Composable
private fun NavChevron(next: Boolean, desc: String, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        Icon(if (next) Glyphs.chevron else Glyphs.back, null, tint = c.text1, modifier = Modifier.size(24.dp))
    }
}

private fun DrawScope.dashed() = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))

@Composable
private fun DayScene(state: DayDetailState, line: DayLine, forecast: Boolean, plannedLabel: String?, big: Boolean) {
    val c = ElioTheme.colors
    val cut = if (big) 0f else 48f
    val walk = c.walk
    val sleep = c.sleep
    val str = c.strength
    val total = maxOf(state.spentPts, state.budgetPts ?: 0, 1)
    val scaleMax = maxOf(450f, total * 1.05f)
    val budget = state.budgetPts
    fun px(p: Int) = BX + p / scaleMax * BW
    val hourStyle = EbType.caption.copy(fontSize = 12.sp, lineHeight = 16.sp)

    fun segColor(a: Activity?): Color = when (a) {
        Activity.WALK -> walk.fill
        null, Activity.EVERYDAY -> c.everyday
        Activity.TABLE_TENNIS -> c.tableTennis.fill
        Activity.BADMINTON -> c.badminton.fill
        else -> str.fill
    }

    // the callout's stem, and where the bed label may sit so the stem never runs through it
    val tm = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val callMark = if (forecast) line.marks.firstOrNull() else line.marks.getOrNull(line.bigIndex)
    val callCx = callMark?.let { hx(it.startHour) + maxOf(it.durationMin / 60f * (X1 - X0) / (T1 - T0), if (forecast) 20f else 6f) / 2 }
    val bedLay = bedLabelLayout(
        line.bedHour?.let { hx(it) }, line.bedLabel?.let { with(density) { tm.measure(it, hourStyle.copy(fontWeight = FontWeight.SemiBold)).size.width.toDp().value } } ?: 0f,
        callCx?.takeIf { line.bigLabel != null || forecast },
    )
    // the callout takes its colour from the session it points at, as the line's own block does
    val callColors = if (forecast) str else when (callMark?.activity) {
        Activity.WALK, null, Activity.EVERYDAY -> walk
        Activity.TABLE_TENNIS -> c.tableTennis
        Activity.BADMINTON -> c.badminton
        else -> str
    }

    Canvas(Modifier.fillMaxSize()) {
        fun y(v: Float) = (v - cut).dp.toPx()
        fun x(v: Float) = v.dp.toPx()
        val lineEnd = x(X1)
        drawLine(c.reserveStrong, Offset(x(X0), y(LY)), Offset(lineEnd, y(LY)), strokeWidth = 2.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = if (forecast) dashed() else null)
        listOf(8f, 12f, 16f, 20f, 24f, 28f).forEach { h ->
            drawLine(c.reserveStrong.copy(alpha = .6f), Offset(x(hx(h)), y(LY + 8)), Offset(x(hx(h)), y(LY + 13)), 1.dp.toPx())
        }
        if (!forecast) {
            line.marks.forEach { m ->
                val a = hx(m.startHour)
                val w = maxOf(m.durationMin / 60f * (X1 - X0) / (T1 - T0), 6f)
                drawRoundRect(segColor(m.activity), Offset(x(a), y(LY - 6)), Size(x(w), 12.dp.toPx()), CornerRadius(6.dp.toPx()))
            }
        } else {
            line.marks.forEach { m ->
                val a = hx(m.startHour)
                val w = maxOf(m.durationMin / 60f * (X1 - X0) / (T1 - T0), 20f)
                drawRoundRect(str.tint, Offset(x(a), y(LY - 8)), Size(x(w), 16.dp.toPx()), CornerRadius(8.dp.toPx()))
                drawRoundRect(str.fill, Offset(x(a), y(LY - 8)), Size(x(w), 16.dp.toPx()), CornerRadius(8.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = dashed()))
            }
        }
        line.bigIndex.takeIf { it in line.marks.indices && line.bigLabel != null }?.let { i ->
            val m = line.marks[i]
            val cx = hx(m.startHour) + maxOf(m.durationMin / 60f * (X1 - X0) / (T1 - T0), 6f) / 2
            drawLine(segColor(m.activity), Offset(x(cx), y(50f)), Offset(x(cx), y(bedLay.stemEnd)), 1.5.dp.toPx())
        }
        if (forecast) line.marks.firstOrNull()?.let { m ->
            val cx = hx(m.startHour) + maxOf(m.durationMin / 60f * (X1 - X0) / (T1 - T0), 20f) / 2
            drawLine(str.fill, Offset(x(cx), y(50f)), Offset(x(cx), y(bedLay.stemEnd)), 1.5.dp.toPx(), pathEffect = dashed())
        }
        line.bedHour?.let { b ->
            val bx = x(hx(b))
            if (forecast) {
                drawCircle(sleep.tint, 11.dp.toPx(), Offset(bx, y(LY)))
                drawCircle(sleep.fill, 11.dp.toPx(), Offset(bx, y(LY)), style = Stroke(1.5.dp.toPx(), pathEffect = dashed()))
            } else drawCircle(sleep.fill, 11.dp.toPx(), Offset(bx, y(LY)))
        }
        // points bar
        val bt = x(px(budget ?: state.spentPts))
        val r = (BH / 2).dp.toPx()
        val top = y(BY); val h = BH.dp.toPx(); val left = x(BX)
        if (forecast) {
            drawRoundRect(c.text1.copy(alpha = .09f), Offset(left, top), Size(bt - left, h), CornerRadius(8.dp.toPx()))
            drawRoundRect(c.text1.copy(alpha = .35f), Offset(left, top), Size(bt - left, h), CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = dashed()))
            val planned = state.segments.filter { it.planned }.sumOf { it.pts }
            if (planned > 0) drawRoundRect(str.tint, Offset(left + 1.dp.toPx(), top + 1.dp.toPx()), Size(x(px(planned)) - left - 2.dp.toPx(), h - 2.dp.toPx()), CornerRadius(7.dp.toPx()))
        } else {
            val over = budget != null && state.spentPts > budget
            if (!over) drawRoundRect(c.text1.copy(alpha = .09f), Offset(left, top), Size(bt - left, h), CornerRadius(10.dp.toPx()))
            val barEnd = x(px(state.spentPts))
            fun drawBar() {
                var cursor = left
                val segs = state.segments.filter { !it.planned && it.pts > 0 }
                segs.forEachIndexed { i, s ->
                    val end = if (i == segs.lastIndex) barEnd else minOf(x(px(segs.take(i + 1).sumOf { it.pts })), barEnd)
                    val rad = if (i == 0 || i == segs.lastIndex) r else 4.dp.toPx()
                    drawRoundRect(segColor(s.activity), Offset(cursor, top), Size(maxOf(end - cursor - 1.dp.toPx(), 1f), h), CornerRadius(rad))
                    cursor = end
                }
            }
            if (over) {
                clipRect(0f, 0f, bt, size.height) { drawBar() }
                clipRect(bt, 0f, size.width, size.height) { drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), androidx.compose.ui.graphics.Paint().apply { alpha = .45f }); drawBar(); drawContext.canvas.restore() }
                val p = Path().apply {
                    moveTo(bt, top + .75.dp.toPx()); lineTo(barEnd - r, top + .75.dp.toPx())
                    arcTo(androidx.compose.ui.geometry.Rect(barEnd - 2 * r + .75.dp.toPx(), top + .75.dp.toPx(), barEnd - .75.dp.toPx(), top + h - .75.dp.toPx()), -90f, 180f, false)
                    lineTo(bt, top + h - .75.dp.toPx())
                }
                drawPath(p, c.reserveStrong, style = Stroke(1.5.dp.toPx()))
            } else drawBar()
        }
        drawLine(c.text1, Offset(bt, y(BY - 5)), Offset(bt, y(BY + BH + 5)), 2.dp.toPx(), pathEffect = if (forecast) dashed() else null)
    }
    // labels
    @Composable fun at(xv: Float, yv: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
        Box(modifier.offset(xv.dp, (yv - cut).dp)) { content() }
    listOf(8f to "08:00", 12f to "12:00", 16f to "16:00", 20f to "20:00", 24f to "00:00", 28f to "04:00").forEachIndexed { i, (h, l) ->
        val w = 44f
        at(if (i == 0) hx(h) else hx(h) - w / 2, LY + 15) { Text(l, style = hourStyle, color = c.text2, maxLines = 1, softWrap = false) }
    }
    at(BX, BY - 19) { Text(stringResource(R.string.points_that_day), style = hourStyle, color = c.text2, maxLines = 1) }
    val over = budget != null && state.spentPts > budget
    if (over && !forecast && budget != null) at(px(state.spentPts) - 80f, BY - 19, Modifier.width80()) {
        Text("${Format.count(state.spentPts - budget)} over", style = hourStyle.copy(fontWeight = FontWeight.SemiBold), color = c.text1, maxLines = 1,
            modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
    if (budget != null) {
        val cap = if (forecast) (line.forecastBudgetLabel ?: "Budget about $budget") else "Budget $budget"
        at((px(budget) - 70f).coerceAtMost(250f), BY + BH + 12, Modifier.width(140.dp)) {
            Text(cap, style = hourStyle.copy(fontWeight = FontWeight.SemiBold), color = c.text1, maxLines = 1,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    if (line.bedHour != null) {
        val bx = hx(line.bedHour)
        at(bx - 6.6f, LY - 6.6f) { Icon(Glyphs.moon, null, tint = if (forecast) sleep.ink else sleep.pillInk, modifier = Modifier.size(13.dp)) }
        line.bedLabel?.let { at(bedLay.right - 120f, LY - 32, Modifier.width(120.dp)) {
            Text(it, style = hourStyle.copy(fontWeight = FontWeight.SemiBold), color = sleep.ink, maxLines = 1,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        } }
    }
    val label = if (forecast) plannedLabel else line.bigLabel
    val mark = if (forecast) line.marks.firstOrNull() else line.marks.getOrNull(line.bigIndex)
    if (label != null && mark != null) {
        val cx = hx(mark.startHour) + maxOf(mark.durationMin / 60f * (X1 - X0) / (T1 - T0), if (forecast) 20f else 6f) / 2
        val w = label.length * 7.4f + 24f
        at((cx - w / 2).coerceIn(20f, 370f - w), 20f) {
            SceneCallout(label, null, callColors)
        }
    }
}

/** The bed label's right edge and where the callout's stem ends. */
internal class BedLabelLayout(val right: Float, val stemEnd: Float)

/**
 * "Bed by 05:10" is right-aligned to the moon. When the callout's stem at [stemX] would run through it, move the label to the
 * left of the stem, else to its right, else (no room either side) stop the stem above the label.
 */
internal fun bedLabelLayout(bedX: Float?, textW: Float, stemX: Float?): BedLabelLayout {
    val right = if (bedX == null) 0f else minOf(bedX + 14f, 370f)
    val clear = LY - 12
    if (bedX == null || stemX == null || stemX !in (right - textW - 4f)..(right + 4f)) return BedLabelLayout(right, clear)
    return when {
        stemX - 6f - textW >= X0 -> BedLabelLayout(stemX - 6f, clear)
        stemX + 6f + textW <= 374f -> BedLabelLayout(stemX + 6f + textW, clear)
        else -> BedLabelLayout(right, LY - 36f)
    }
}

private fun Modifier.width80() = this.then(Modifier.size(80.dp, 20.dp))

// ---- A past day (round 6) ----

/** The tile for the day on show: the selected flag, never today's own tile. */
internal fun selectedTile(state: DayDetailState): Int =
    state.strip.indexOfFirst { it.selected && !it.today }

@Composable
private fun PastDay(
    state: DayDetailState, onBack: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit, onSession: (String) -> Unit, onNight: () -> Unit,
    onDay: (LocalDate) -> Unit, onToday: () -> Unit, headline: String?, sub: String?, nightSub: String?,
) {
    val c = ElioTheme.colors
    val sel = selectedTile(state)
    val todayAt = state.strip.indexOfFirst { it.today }
    val first = sel == 0
    // the day after the last one before today opens Now
    val nextIsToday = sel >= 0 && sel + 1 == todayAt
    val ago = if (sel >= 0 && todayAt >= 0) {
        val n = java.time.temporal.ChronoUnit.DAYS.between(state.strip[sel].date, state.strip[todayAt].date)
        (if (n == 1L) "Yesterday" else "$n days ago") + " \u00b7 from your watch and strap"
    } else "From your watch and strap"
    Box(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            ElioHeader(state.title, HeaderLead.BACK, onBack, detail = ago, leadLabel = stringResource(R.string.back_to_trends), trailing = {
                Box(Modifier.alpha(if (first) .3f else 1f)) { NavChevron(false, stringResource(R.string.day_before)) { if (!first) onPrev() } }
                NavChevron(true, stringResource(R.string.day_after)) { if (nextIsToday) onToday() else onNext() }
            }, titleMaxLines = 2, detailMaxLines = 2)
            WeekStrip(state.strip, sel, onDay, onToday)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Verdict(state, headline, sub)
                DayLineCard(state)
                PointsCard(state, onSession)
                NightCard(state, nightSub, onNight)
                if (state.metrics.isNotEmpty()) MetricsCard(state.metrics)
            }
        }
    }
}

@Composable
private fun WeekStrip(strip: List<DayTileUi>, sel: Int, onDay: (LocalDate) -> Unit, onToday: () -> Unit) {
    val c = ElioTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        strip.forEachIndexed { i, t ->
            val on = i == sel
            val shape = RoundedCornerShape(16.dp)
            val ink = if (on) c.card else if (t.today) c.text2 else c.text1
            val base = Modifier.weight(1f).heightIn(min = 62.dp).clip(shape)
            val look = when {
                t.today -> base.border(1.5.dp, c.text1.copy(alpha = .25f), shape)
                on -> base.background(c.text1)
                else -> base.background(c.card).border(1.dp, c.chipRing, shape)
            }
            Column(
                look.clickable(role = Role.Button, onClick = { if (t.today) onToday() else onDay(t.date) })
                    .semantics { contentDescription = if (t.today) "Today, ${t.dow} ${t.day}" else "${t.dow} ${t.day}"; selected = on }
                    .testTag("tile-${t.date}").padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(t.dow.take(2), style = EbType.chartLabel, color = ink.copy(alpha = if (t.today) 1f else .8f))
                Text(t.day, style = EbType.headerTitle.copy(fontWeight = FontWeight.Bold, lineHeight = 18.sp), color = ink)
                if (t.today) Text(stringResource(R.string.today_2), style = EbType.chartMicro.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp, letterSpacing = .3.sp), color = ink, maxLines = 1)
                else Box(Modifier.padding(top = 3.dp).size(22.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(if (on) c.card.copy(alpha = .2f) else c.track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(t.fill.coerceIn(0f, 1f)).background(if (t.over) c.caffeine.fill else if (on) c.card else c.text3))
                }
            }
        }
    }
}

@Composable
private fun Verdict(state: DayDetailState, headline: String?, sub: String?) {
    val c = ElioTheme.colors
    val (tint, ink) = when (state.tone) {
        DayTone.AMBER -> c.caffeine.tint to c.caffeine.ink
        DayTone.SLEEP -> c.sleep.tint to c.sleep.ink
        DayTone.OK -> c.onTargetTint to c.okInk
    }
    HeroCard(tint = tint) {
        if (state.eyebrow.isNotEmpty()) Eyebrow(state.eyebrow, ink)
        if (headline != null) Text(headline, style = EbType.pageTitle, color = c.text1, modifier = Modifier.padding(top = 6.dp))
        if (sub != null) Text(sub, style = EbType.body.copy(fontSize = 15.sp, lineHeight = 21.sp), color = c.text2Strong, modifier = Modifier.padding(top = 6.dp))
    }
}

private const val LINE_H = 28f
internal const val DAY_TAG_W = 120f

/** Left edge (dp) of a [tagW] dp tag kept inside a chart [chartW] dp wide. */
internal fun dayTagLeft(left: Float, chartW: Float, tagW: Float = DAY_TAG_W): Float = left.coerceIn(0f, maxOf(0f, chartW - tagW))

/** True when a start-aligned tag of [tagW] dp at [left] would run past the chart's right edge (so it is end-aligned instead). */
internal fun dayTagOverflows(left: Float, chartW: Float, tagW: Float = DAY_TAG_W): Boolean = left + tagW > chartW

@Composable
private fun DayLineCard(state: DayDetailState) {
    val c = ElioTheme.colors
    var picked by remember(state.eyebrow) { mutableStateOf<Int?>(null) }
    val blocks = state.blocks
    SecondaryCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.midnight_to_04_00), style = EbType.cardTitle, color = c.text1)
            Text(stringResource(R.string.tap_a_block), style = EbType.chartLabel, color = c.text3)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp).height(108.dp)) {
            val w = maxWidth
            val density = androidx.compose.ui.platform.LocalDensity.current
            val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
            val tagStyle = EbType.chartMicro.copy(fontWeight = FontWeight.Bold)
            fun x(h: Float) = w * (h / LINE_H)
            listOf(0f, 6f, 12f, 18f, 24f).forEach { h ->
                Box(Modifier.absoluteOffset(x(h), 16.dp).width(1.dp).height(76.dp).background(c.divider))
                val label = "%02d:00".format((h.toInt() % 24))
                Text(label, style = EbType.chartMicro, color = c.text3, maxLines = 1, softWrap = false,
                    modifier = Modifier.absoluteOffset(if (h == 0f) 0.dp else x(h) - 20.dp, 92.dp).width(if (h == 0f) 40.dp else 40.dp),
                    textAlign = if (h == 0f) TextAlign.Start else TextAlign.Center)
            }
            Box(Modifier.absoluteOffset(0.dp, 80.dp).fillMaxWidth().height(1.dp).background(c.dividerStrong))
            blocks.forEachIndexed { i, b ->
                val bw = (x(b.endH) - x(b.startH)).coerceAtLeast(6.dp)
                val hh = when (b.kind) {
                    DayBlockKind.SESSION -> (b.ppm * 6.5f).coerceIn(10f, 62f).dp
                    else -> 24.dp
                }
                val color = when (b.kind) {
                    DayBlockKind.NIGHT -> c.sleep.fill
                    DayBlockKind.BED -> c.sleepLight
                    DayBlockKind.SESSION -> b.activity?.let { a -> if (a == Activity.EVERYDAY) c.everyday else c.activity(a).fill } ?: c.everyday
                }
                val shape = when (b.kind) {
                    DayBlockKind.NIGHT -> RoundedCornerShape(6.dp, 6.dp, 2.dp, 2.dp)
                    DayBlockKind.BED -> RoundedCornerShape(topStart = 6.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 2.dp)
                    DayBlockKind.SESSION -> RoundedCornerShape(4.dp, 4.dp, 1.dp, 1.dp)
                }
                // a 48 dp wide, 48 dp tall hit area under each block, the block itself sitting on the baseline
                val hitW = maxOf(bw, 48.dp)
                val hitH = maxOf(hh, 48.dp)
                val on = picked == i
                Box(
                    Modifier.absoluteOffset(x(b.startH) - (hitW - bw) / 2, 80.dp - hitH).size(hitW, hitH)
                        .alpha(if (picked == null || on) 1f else .3f)
                        .clickable(role = Role.Button, onClickLabel = null) { picked = if (on) null else i }
                        .semantics { contentDescription = b.reading; selected = on }.testTag("block-$i"),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(Modifier.size(bw, hh).growFromBaseline(i).selectedRing(on, c.text1, 4.dp).clip(shape).background(color))
                }
            }
            blocks.filter { it.tag != null }.forEach { b ->
                val top = if (b.kind == DayBlockKind.BED) 41.dp else 0.dp
                val ink = when (b.kind) { DayBlockKind.BED -> c.sleep.ink; else -> b.activity?.let { c.activity(it).ink } ?: c.text1 }
                val cx = x((b.startH + b.endH) / 2)
                val tagW = maxOf(DAY_TAG_W, with(density) { textMeasurer.measure(b.tag!!, tagStyle).size.width.toDp().value }).coerceAtMost(w.value)
                val bedEdge = b.kind == DayBlockKind.BED && dayTagOverflows(x(b.startH).value, w.value, tagW)
                val left = (if (b.kind == DayBlockKind.BED) x(b.startH) else if (b.startH / LINE_H > .7f) cx - tagW.dp else cx - (tagW / 2).dp)
                    .let { dayTagLeft(it.value, w.value, tagW).dp }
                val align = if (bedEdge) TextAlign.End else if (b.kind == DayBlockKind.BED) TextAlign.Start else if (b.startH / LINE_H > .7f) TextAlign.End else TextAlign.Center
                Text(b.tag!!, style = tagStyle, color = ink, maxLines = 1, softWrap = false,
                    textAlign = align, modifier = Modifier.absoluteOffset(left, top).width(tagW.dp))
            }
        }
        val text = picked?.let { blocks.getOrNull(it)?.reading } ?: state.readingDefault
        Text(text, style = EbType.body, color = c.text1, modifier = Modifier.padding(top = 10.dp).heightIn(min = 40.dp).testTag("reading"))
    }
}

@Composable
private fun PointsCard(state: DayDetailState, onSession: (String) -> Unit) {
    val c = ElioTheme.colors
    val budget = state.budgetPts
    SecondaryCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.points), style = EbType.cardTitle, color = c.text1)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Format.count(state.spentPts), style = EbType.cardFigure.copy(fontSize = 20.sp, lineHeight = 26.sp), color = c.text1)
                if (budget != null) Text(" of ${Format.count(budget)} budget", style = EbType.headerDetail, color = c.text2, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        val span = maxOf(budget ?: 0, state.spentPts, 1)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp).height(14.dp)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)).background(c.track))
            val segs = state.segments.filter { !it.planned && it.pts > 0 }
            if (segs.isNotEmpty()) Row(Modifier.fillMaxHeight().width(maxWidth * (state.spentPts.toFloat() / span).coerceIn(0f, 1f)).clip(RoundedCornerShape(7.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                segs.forEach { sg ->
                    Box(Modifier.weight(sg.pts.toFloat()).fillMaxHeight().background(if (sg.activity == null || sg.activity == Activity.EVERYDAY) c.everyday else c.activity(sg.activity).fill))
                }
            }
            if (budget != null) Box(Modifier.absoluteOffset(maxWidth * (budget.toFloat() / span) - 1.dp, (-4).dp).width(2.dp).height(22.dp).clip(RoundedCornerShape(1.dp)).background(c.text1))
        }
        if (state.pointsNote.isNotEmpty()) {
            val over = budget != null && state.spentPts > budget
            Text(state.pointsNote, style = EbType.headerDetail, color = if (over) c.caffeine.ink else c.text2, modifier = Modifier.padding(top = 10.dp))
        }
        Column(Modifier.padding(top = 10.dp)) {
            state.rows.forEach { r ->
                val dot = if (r.activity == Activity.EVERYDAY) c.everyday else c.activity(r.activity).fill
                val m = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                Row(
                    (if (r.canOpen) m.clickable(role = Role.Button) { onSession(r.id) }.testTag("row-${r.id}") else m),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = EbType.cardTitle, color = c.text1)
                        Text(r.subtitle, style = EbType.headerDetail, color = c.text2)
                    }
                    Text("${Format.count(r.pts)} pts", style = EbType.cardTitle, color = c.text1)
                    Box(Modifier.width(16.dp)) { if (r.canOpen) Icon(Glyphs.chevron, null, tint = c.text3, modifier = Modifier.size(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun NightCard(state: DayDetailState, nightSub: String?, onNight: () -> Unit) {
    val c = ElioTheme.colors
    val asleep = state.asleepMin
    if (state.slept == null || asleep == null) {
        SecondaryCard { Text(state.nightTitle, style = EbType.cardTitle, color = c.text1); Text(state.sleepLine, style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 6.dp)) }
        return
    }
    SecondaryCard(Modifier.clickable(role = Role.Button, onClick = onNight).testTag("night-card")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(state.nightTitle, style = EbType.cardTitle, color = c.text1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sleep_details), style = EbType.chip, color = c.sleep.ink)
                Icon(Glyphs.chevron, null, tint = c.sleep.ink, modifier = Modifier.size(14.dp))
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Text(state.slept, style = EbType.heroLarge.copy(fontSize = 30.sp, lineHeight = 34.sp), color = c.text1)
            if (nightSub != null) Text(nightSub, style = EbType.body.copy(fontWeight = FontWeight.SemiBold),
                color = if (state.nightShortMin > 45) c.caffeine.ink else c.text2, modifier = Modifier.weight(1f).padding(bottom = 3.dp))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp).height(10.dp)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(c.sleep.tint))
            Box(Modifier.fillMaxHeight().width(maxWidth * (asleep / 540f).coerceIn(0f, 1f)).clip(RoundedCornerShape(5.dp))
                .background(if (asleep >= state.needMin) c.sleep.fill else c.sleepLight))
            Box(Modifier.absoluteOffset(maxWidth * (state.needMin / 540f).coerceIn(0f, 1f) - 1.dp, (-4).dp).width(2.dp).height(18.dp).clip(RoundedCornerShape(1.dp)).background(c.sleep.fill))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(listOfNotNull(state.bed?.let { "In bed $it" }, state.wake?.let { "up $it" }).joinToString(" \u00b7 "), style = EbType.axis, color = c.text2)
            Text("Need ${Format.duration(state.needMin)}", style = EbType.axis, color = c.text2)
        }
    }
}

@Composable
private fun MetricsCard(metrics: List<Pair<String, String>>) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).border(1.dp, c.ring, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
        metrics.forEachIndexed { i, (label, value) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, style = EbType.body, color = c.text2)
                Text(value, style = EbType.body.copy(fontWeight = FontWeight.Medium), color = if (value.contains("below")) c.caffeine.ink else c.text1,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
}
