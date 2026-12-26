package io.github.srejitk.elio.ui.screens.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.RegularityState
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Hour-of-day (e.g. 23.25 or 0.5) to "HH:mm". */
internal fun hourText(h: Float): String {
    val m = Math.round(((h % 24f) + 24f) % 24f * 60f)
    return "%02d:%02d".format(m / 60 % 24, m % 60)
}

/** Row index under pointer y for n rows of [rowPx] starting at [topPx]; null above or below the rows. */
internal fun rowIndexAt(y: Float, topPx: Float, rowPx: Float, n: Int): Int? {
    if (n <= 0 || rowPx <= 0f || y < topPx) return null
    val i = ((y - topPx) / rowPx).toInt()
    return if (i < n) i else null
}

/** Wake on the bed's continuous scale: the first clock hour after [bed] (bed 23 + wake 7 -> 31). */
internal fun wakeAfter(bed: Float, wake: Float): Float {
    var x = wake
    while (x <= bed) x += 24f
    return x
}

/** A bedtime on the evening-to-morning scale: 0:12 is 24.2, so a night's bars and windows line up. */
internal fun bedScale(b: Float): Float = if (b < 12f) b + 24f else b

/** Plain minutes as "40 min" or "1h 25". */
private fun mins(m: Int) = Format.duration(m)

/** A gap of an hour or more is rounded to 5 min and drops empty minutes: "2 h later", not "2h 00"; whole hours keep the space, as "2 h ago" does. */
internal fun shiftText(m: Int): String {
    if (m < 60) return mins(m)
    val r = ((m + 2) / 5) * 5
    return if (r % 60 == 0) "${r / 60} h" else mins(r)
}

/** "Thu 8 Oct · in bed 23:40, up 07:05 · 25 min later than usual" for night i, or a hint when nothing is picked. */
internal fun nightLine(state: RegularityState, i: Int?): String {
    if (i == null) return "Each bar is one night, from going to bed (top) to waking up (bottom). Tap a night for its times."
    val day = state.bedHours.getOrNull(i)?.first ?: state.wakeHours.getOrNull(i)?.first ?: ""
    val b = state.bedHours.getOrNull(i)?.second
    val w = state.wakeHours.getOrNull(i)?.second
    if (b == null || w == null) return "$day · nothing recorded"
    val usual = state.usualBedHour
    val vs = if (usual == null) "" else {
        val d = Math.round((bedScale(b) - bedScale(usual)) * 60f)
        when {
            d > 15 -> " · ${shiftText(d)} later than usual"
            d < -15 -> " · ${shiftText(-d)} earlier than usual"
            else -> " · close to your usual"
        }
    }
    return "$day · in bed ${hourText(b)}, up ${hourText(w)}$vs"
}

/** The chart's clock window: 21:30 to 08:30 next day, widened by whole hours to fit any night ([nights] are bed to wake on the continuous scale). */
internal fun regularityAxis(nights: List<Pair<Float, Float>>): Pair<Float, Float> {
    val lo = minOf(21.5f, nights.minOfOrNull { floor(it.first) } ?: 21.5f)
    val hi = maxOf(32.5f, nights.maxOfOrNull { ceil(it.second) } ?: 32.5f)
    return lo to hi
}

/** "±25 min" for a standard deviation in minutes: steps of 5 under 53 min, steps of 15 above. */
internal fun swingText(sdMin: Float): String {
    val r = if (sdMin < 53f) maxOf(5, (sdMin / 5f).roundToInt() * 5) else (sdMin / 15f).roundToInt() * 15
    return if (r < 60) "±$r min" else if (r % 60 == 0) "±${r / 60} h" else "±${Format.duration(r)}"
}

private fun plusMinus(sdMin: Float) = "± " + Format.duration(maxOf(5, (sdMin / 5f).roundToInt() * 5)).let { if (it.endsWith(" min")) it else it }

/** Bed and wake on the continuous scale per night, null for a night with no data. */
private fun regularityNights(state: RegularityState): List<Pair<Float, Float>?> {
    val n = maxOf(state.bedHours.size, state.wakeHours.size)
    return (0 until n).map { i ->
        val b = state.bedHours.getOrNull(i)?.second
        val w = state.wakeHours.getOrNull(i)?.second
        if (b == null || w == null) null else bedScale(b).let { it to wakeAfter(it, w) }
    }
}

/** The usual bed and wake windows on the continuous scale; null while the engine has not learnt them. */
private fun usualWindows(state: RegularityState): Pair<Pair<Float, Float>, Pair<Float, Float>>? {
    val bed = state.usualBed?.let { bedScale(it.first) to bedScale(it.second) } ?: return null
    val wake = state.usualWake?.let { wakeAfter(bed.first, it.first) to wakeAfter(bed.first, it.second) } ?: return null
    return bed to wake
}

private const val EPS = 1e-3f

/** Which nights fell outside the usual bed or wake window (amber on the chart); all false while there is no window. */
internal fun regularityAmber(state: RegularityState): List<Boolean> {
    val win = usualWindows(state)
    return regularityNights(state).map { night ->
        if (night == null || win == null) false else {
            val (bed, wake) = win
            night.first < bed.first - EPS || night.first > bed.second + EPS || night.second < wake.first - EPS || night.second > wake.second + EPS
        }
    }
}

private fun sdMin(v: List<Float>): Float? {
    if (v.size < 3) return null
    val m = v.average()
    return (sqrt(v.sumOf { (it - m) * (it - m) } / v.size) * 60).toFloat()
}

private fun median(v: List<Float>): Float {
    val s = v.sorted()
    return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2f
}

/** The three numbers under "What it means": usual bed and wake with their swing, and how many nights landed within 30 min of the usual bedtime. */
internal fun regularityNumbers(state: RegularityState): List<Pair<String, String>> {
    val known = regularityNights(state).filterNotNull()
    if (known.isEmpty()) return emptyList()
    val beds = known.map { it.first }
    val wakes = known.map { it.second }
    val usual = state.usualBedHour?.let(::bedScale) ?: median(beds)
    val near = beds.count { abs(it - usual) <= 0.5f }
    fun swing(v: List<Float>) = sdMin(v)?.let { " " + plusMinus(it) } ?: ""
    return listOf(
        "Usually in bed" to hourText(median(beds)) + swing(beds),
        "Usually up" to hourText(median(wakes)) + swing(wakes),
        "Within 30 min of usual" to "$near of ${known.size} nights",
    )
}

private const val REG_FOOT = "Steady means a swing of 25 min or less. A steady bedtime is the cheapest way to more sleep and a steadier HRV."

/** Header and hero, then [RegularityDetailBody]. */
@Composable
fun RegularityScreen(state: RegularityState, onBack: () -> Unit) = RegularityContent(state, null, onBack)

/** The screen with a night already picked (for shots and previews). */
@Composable
internal fun RegularityContent(state: RegularityState, initialSelected: Int?, onBack: () -> Unit) {
    DetailPage(stringResource(R.string.sleep_regularity), onBack) {
        DetailHero(state.hero, state.directive, null, ElioTheme.colors.sleep)
        RegularityDetailBody(state, initialSelected)
    }
}

/**
 * Below the hero: "In bed, last 14 nights" (one floating bar per night from bed to wake, the usual windows shaded, amber
 * where a night fell outside them, a dashed line at tonight's bedtime, tap a night to read it), then "What it means", the
 * three numbers and a foot.
 */
@Composable
fun RegularityDetailBody(state: RegularityState) = RegularityDetailBody(state, null)

@Composable
internal fun RegularityDetailBody(state: RegularityState, initialSelected: Int?) {
    var sel by remember(state) { mutableStateOf(initialSelected) }
    val n = maxOf(state.bedHours.size, state.wakeHours.size)
    val amber = regularityAmber(state)
    val amberDays = amber.indices.filter { amber[it] }.map { state.bedHours.getOrNull(it)?.first ?: state.wakeHours.getOrNull(it)?.first ?: "" }
    val have = regularityNights(state).count { it != null }
    val reading = when {
        sel != null -> nightLine(state, sel)
        usualWindows(state) == null -> nightLine(state, null)
        amberDays.isEmpty() -> "Every night fell inside your usual bed and wake window."
        amberDays.size <= 3 -> "Amber nights fell outside your usual bed or wake window. ${amberDays.joinToString(", ")}."
        else -> "Amber nights fell outside your usual bed or wake window. That is ${amberDays.size} of $have nights."
    }
    DetailBodyColumn {
        SecondaryCard {
            ChartCardHead("In bed, last $n nights", "Tap a night")
            Spacer(Modifier.height(10.dp))
            RegularityChart(state, amber, sel) { sel = if (it == sel) null else it }
            Spacer(Modifier.height(10.dp))
            ReadingLine(reading)
        }
        val text = listOf(state.varianceLine, state.summary).filter { it.isNotBlank() }.joinToString(" ")
        if (text.isNotEmpty()) TextCard(stringResource(R.string.what_it_means), text)
        NumbersCard(regularityNumbers(state))
        DetailFoot(REG_FOOT)
    }
}

/** Top of a "Usual bed" (above the band) or "Usual wake" (below it) label, kept inside the plot. */
internal fun usualLabelTop(isBed: Boolean, top: Float, h: Float, plotH: Float, labelH: Float, above: Float, below: Float): Float =
    (if (isBed) top - above else top + h + below).coerceIn(0f, plotH - labelH)

/**
 * 196 high: clock time down the side (21:30 to 08:30 by default), one column per night. The bar runs from bed to wake;
 * the usual bed and wake windows are shaded sleep tint; a bar outside either window is amber.
 */
@Composable
private fun RegularityChart(state: RegularityState, amber: List<Boolean>, picked: Int?, onPick: (Int) -> Unit) {
    val c = ElioTheme.colors
    val tm = rememberTextMeasurer()
    val nights = regularityNights(state)
    val n = nights.size
    val (lo, hi) = regularityAxis(nights.filterNotNull())
    val win = usualWindows(state)
    val gap = 6.dp
    Box(Modifier.fillMaxWidth().height(196.dp)) {
        Canvas(Modifier.fillMaxWidth().height(196.dp)) {
            if (n == 0) return@Canvas
            val left = 38.dp.toPx(); val plotH = 180.dp.toPx(); val plotW = size.width - left
            val gapPx = gap.toPx()
            val colW = (plotW - gapPx * (n - 1)) / n
            val small = EbType.label.copy(fontSize = 10.sp, color = c.text3)

            fun y(h: Float) = (h - lo) / (hi - lo) * plotH
            win?.let { (bed, wake) ->
                listOf(bed to "Usual bed", wake to "Usual wake").forEachIndexed { k, (w, label) ->
                    val top = y(w.first); val h = maxOf(6.dp.toPx(), y(w.second) - top)
                    drawRoundRect(c.sleep.tint, Offset(left, top), Size(plotW, h), CornerRadius(4.dp.toPx()))
                }
            }
            var h = ceil(lo / 2f) * 2f
            while (h <= hi) {
                val m = tm.measure(hourText(h), small)
                drawText(m, topLeft = Offset(0f, y(h) - m.size.height / 2f))
                drawLine(c.dividerStrong, Offset(left - 4.dp.toPx(), y(h)), Offset(left, y(h)), 1.dp.toPx())
                h += 2f
            }
            nights.forEachIndexed { i, night ->
                val x0 = left + i * (colW + gapPx)
                val on = i == picked
                val last = i == n - 1
                val letter = (state.bedHours.getOrNull(i)?.first ?: "").firstOrNull()?.toString() ?: ""
                val lm = tm.measure(letter, small.copy(color = if (last) c.text1 else c.text3, fontWeight = if (last) FontWeight.Bold else FontWeight.Normal))
                drawText(lm, topLeft = Offset(x0 + (colW - lm.size.width) / 2f, 182.dp.toPx()))
                if (night == null) return@forEachIndexed
                val bx = x0 + 2.dp.toPx(); val bw = colW - 4.dp.toPx()
                val top = y(night.first); val bh = maxOf(2.dp.toPx(), y(night.second) - top)
                val r = minOf(6.dp.toPx(), bw / 2f)
                val alpha = if (picked == null || on) 1f else 0.35f
                if (on) {
                    drawRoundRect(c.text1, Offset(bx - 4.dp.toPx(), top - 4.dp.toPx()), Size(bw + 8.dp.toPx(), bh + 8.dp.toPx()), CornerRadius(r + 4.dp.toPx()))
                    drawRoundRect(c.card, Offset(bx - 2.dp.toPx(), top - 2.dp.toPx()), Size(bw + 4.dp.toPx(), bh + 4.dp.toPx()), CornerRadius(r + 2.dp.toPx()))
                }
                drawRoundRect((if (amber.getOrNull(i) == true) c.caffeine.fill else c.stages.rem).copy(alpha = alpha), Offset(bx, top), Size(bw, bh), CornerRadius(r))
            }
            // Labels go on after the bars, each on a card-colour pill, so a night bar never covers them.
            win?.let { (bed, wake) ->
                listOf(bed to "Usual bed", wake to "Usual wake").forEachIndexed { k, (w, label) ->
                    val top = y(w.first); val h = maxOf(6.dp.toPx(), y(w.second) - top)
                    val m = tm.measure(label, EbType.label.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.sleep.ink))
                    val ly = usualLabelTop(k == 0, top, h, plotH, m.size.height.toFloat(), 13.dp.toPx(), 2.dp.toPx())
                    val lx = size.width - 4.dp.toPx() - m.size.width
                    drawRoundRect(c.card, Offset(lx - 3.dp.toPx(), ly), Size(m.size.width + 6.dp.toPx(), m.size.height.toFloat()), CornerRadius(3.dp.toPx()))
                    drawText(m, topLeft = Offset(lx, ly))
                }
            }
            state.targetBed?.let { tb ->
                val t = bedScale(tb)
                if (t in lo..hi) {
                    val ty = y(t)
                    drawLine(c.text1, Offset(left, ty), Offset(size.width, ty), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                    val m = tm.measure("Tonight ${hourText(tb)}", EbType.label.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.text1))
                    drawRoundRect(c.card, Offset(left + 4.dp.toPx(), ty - 15.dp.toPx()), Size(m.size.width + 8.dp.toPx(), m.size.height.toFloat()), CornerRadius(3.dp.toPx()))
                    drawText(m, topLeft = Offset(left + 8.dp.toPx(), ty - 15.dp.toPx()))
                }
            }
        }
        Row(Modifier.padding(start = 38.dp).fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(n) { i ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().testTag("reg-night-$i")
                        .semantics { contentDescription = nightLine(state, i); selected = i == picked }
                        .pressClickable(role = Role.Tab, scale = 1f) { onPick(i) },
                )
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 800) @Composable private fun RegLight() = ElioTheme(false) { RegularityScreen(DetailSamples.regularityWithGaps) {} }

@Preview(showBackground = true, heightDp = 800, backgroundColor = 0xFF151411) @Composable private fun RegDark() = ElioTheme(true) { RegularityScreen(DetailSamples.regularity) {} }
