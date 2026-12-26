package io.github.srejitk.elio.ui.screens.why

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.Scene
import io.github.srejitk.elio.ui.components.SceneSkeleton
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.Skeleton
import io.github.srejitk.elio.ui.components.StateEmpty
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.ContributorUi
import io.github.srejitk.elio.ui.state.WhyState
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import io.github.srejitk.elio.ui.theme.MotionTokens

private val BudgetLine = Regex("""([\d,]+) pts today, usual ([\d,]+)""")

/** Today's (1) or the usual (2) budget in a line like "1,240 pts today, usual 1,300", commas and all. */
internal fun budgetLinePts(line: String, group: Int): Int? =
    BudgetLine.find(line)?.groupValues?.get(group)?.replace(",", "")?.toIntOrNull()

/** The hatched reserve is drawn at most this wide (pts on the zoomed ruler); its label always says the real size. */
private const val ReserveDrawMax = 25

/**
 * [usual] and [today] default to the numbers in [WhyState.budgetLine] ("900 pts today, usual 940"); the scene ruler is
 * drawn only when both are known. [loading] shows skeletons with no numbers, [error] swaps the scene for a calm retry.
 */
@Composable
fun WhyScreen(state: WhyState, onBack: () -> Unit, onRoute: (String) -> Unit) = WhyScreen(state, onBack, onRoute, loading = false)

@Composable
fun WhyScreen(
    state: WhyState, onBack: () -> Unit, onRoute: (String) -> Unit,
    loading: Boolean = false, error: Boolean = false,
    usual: Int? = state.usualPts ?: budgetLinePts(state.budgetLine, 2),
    today: Int? = state.todayPts ?: budgetLinePts(state.budgetLine, 1),
    foot: String = state.foot, reserve: Int = state.reservePts, onRetry: () -> Unit = {},
) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.why_todays_plan), HeaderLead.BACK, onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            when {
                error -> Scene(330.dp) {
                    StateEmpty(stringResource(R.string.couldnt_reach_health_connect), stringResource(R.string.your_plan_uses_last_nights_data_itll), stringResource(R.string.try_again), onRetry)
                }
                loading -> {
                    SceneSkeleton(200.dp)
                    Column(Modifier.padding(horizontal = 20.dp).padding(top = 20.dp).testTag("whySkeleton")) {
                        Box(Modifier.fillMaxWidth(.82f)) { Skeleton(28.dp, 8.dp) }
                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.fillMaxWidth(.92f)) { Skeleton(18.dp, 8.dp) }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth(.64f)) { Skeleton(18.dp, 8.dp) }
                        Spacer(Modifier.height(24.dp))
                        Skeleton(76.dp, 28.dp)
                        Spacer(Modifier.height(1.dp))
                        Skeleton(76.dp, 28.dp)
                    }
                }
                else -> {
                    Scene(200.dp) { if (usual != null && today != null) BudgetRuler(usual, today, reserve, cutLabel(state.contributors)) }
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(state.directive, style = EbType.title, color = c.text1, modifier = Modifier.padding(top = 20.dp))
                        if (state.spentLine.isNotEmpty()) Text(state.spentLine, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1, modifier = Modifier.testTag("whySpent"))
                        if (state.summary.isNotEmpty()) Text(state.summary, style = EbType.body, color = c.text2)
                        Spacer(Modifier.height(8.dp))
                        SecondaryCard {
                            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                                Text(stringResource(R.string.what_set_todays_budget), style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
                                Text(stringResource(R.string.pts), Modifier.padding(end = 28.dp), style = EbType.label, color = c.text2)
                            }
                            state.contributors.forEach { ContributorRow(it, onRoute) }
                        }
                        if (foot.isNotEmpty()) Text(foot, style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

/** Names the ruler's cut after the row it came from, or "Held back" when several rows share it. */
internal fun cutLabel(rows: List<ContributorUi>): String = rows.filter { it.delta < 0 }.let { if (it.size == 1) it[0].title else "Held back" }

/**
 * Zoomed budget ruler: solid bar fading in from the left, hatched reserve, dashed cut back to usual. It shows the last
 * 90 pts at 3.5dp per pt, or more at a smaller scale when the cut would not fit.
 */
@Composable
private fun BudgetRuler(usual: Int, today: Int, reserve: Int, cutName: String) {
    val c = ElioTheme.colors
    val tm = rememberTextMeasurer()
    val cut = (usual - today).coerceAtLeast(0)
    val span = maxOf(90, (cut + ReserveDrawMax) * 3 / 2)
    val lo = usual - span
    val scale = 90 * 3.5f / span
    val lbl = EbType.label.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.text2)
    Canvas(Modifier.fillMaxWidth().height(200.dp)) {
        val d = density
        fun p(v: Int) = (20 + (v - lo) * scale) * d
        val by = 84 * d; val bh = 36 * d; val g = 3 * d
        val solidTo = today - reserve.coerceAtMost(ReserveDrawMax)
        val sx = p(solidTo) - g
        // fade-in solid bar
        drawRoundRect(
            Brush.horizontalGradient(listOf(c.text2.copy(alpha = 0f), c.text2), startX = 20 * d, endX = 90 * d),
            Offset(20 * d, by), Size(sx - 20 * d, bh), CornerRadius(4 * d),
        )
        // hatched reserve
        if (reserve > 0) {
            val rl = p(solidTo) + .75f * d; val rw = p(today) - p(solidTo) - 1.5f * d
            val rect = androidx.compose.ui.geometry.Rect(rl, by + .75f * d, rl + rw, by + bh - .75f * d)
            clipRectPath(rect) {
                var x = rect.left - bh
                while (x < rect.right + bh) { drawLine(c.reserve, Offset(x, rect.bottom), Offset(x + rect.height, rect.top), 1.2f * d); x += 5.6f * d }
            }
            drawRoundRect(c.reserveStrong, rect.topLeft, rect.size, CornerRadius(4 * d), style = Stroke(1.5f * d))
        }
        if (cut > 0) {
            drawRoundRect(
                c.reserveStrong, Offset(p(today) + g, by + .75f * d), Size(p(usual) - p(today) - g, bh - 1.5f * d), CornerRadius(10 * d),
                style = Stroke(1.5f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * d, 3 * d))),
            )
        }
        fun lead(x: Float, y1: Float, y2: Float) = drawLine(c.reserveStrong, Offset(x, y1), Offset(x, y2), 1.2f * d, StrokeCap.Round)
        fun label(t: String, cx: Float, y: Float, style: TextStyle = lbl, anchorEnd: Boolean = false) {
            val r = tm.measure(t, style)
            drawText(r, topLeft = Offset(if (anchorEnd) cx - r.size.width else cx - r.size.width / 2f, y - r.size.height * .78f))
        }
        listOf(80, 55, 30, 5).map { usual - it * span / 90 }.forEach {
            lead(p(it), by + bh + 2 * d, by + bh + 8 * d); label("$it", p(it), by + bh + 22 * d)
        }
        if (cut > 0) { lead(p(usual), by - 8 * d, by); label("Usual ${Format.count(usual)}", p(usual), by - 12 * d) }
        if (reserve > 0) {
            val rx = (p(solidTo) + p(today)) / 2
            lead(rx, by + bh + 28 * d, by + bh + 38 * d); label("Reserve $reserve", rx, by + bh + 52 * d)
        }
        if (cut > 0) {
            val cx = (p(today) + p(usual)) / 2
            lead(cx, by + bh + 4 * d, by + bh + 38 * d)
            val strong = lbl.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text1)
            val name = tm.measure(cutName, lbl); val num = tm.measure("\u2212$cut", strong)
            val right = 372 * d
            val y = by + bh + 52 * d - name.size.height * .78f
            drawText(name, topLeft = Offset(right - name.size.width, y))
            drawText(num, topLeft = Offset(right - name.size.width - 6 * d - num.size.width, by + bh + 52 * d - num.size.height * .78f))
        }
        // now marker
        val xt = p(today); val pw = 80 * d; val px = minOf(xt - pw / 2, 374 * d - pw)
        drawLine(c.text1, Offset(xt, 52 * d), Offset(xt, by), 2 * d, StrokeCap.Round)
        drawRoundRect(c.pill, Offset(px, 30 * d), Size(pw, 22 * d), CornerRadius(11 * d))
        val t = tm.measure("Today ${Format.count(today)}", lbl.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.pillInk))
        drawText(t, topLeft = Offset(px + (pw - t.size.width) / 2, 41 * d - t.size.height / 2f))
    }
}

private fun DrawScope.clipRectPath(r: androidx.compose.ui.geometry.Rect, block: DrawScope.() -> Unit) {
    val path = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(r, CornerRadius(4 * density))) }
    clipPath(path) { block() }
}

@Composable
private fun ContributorRow(u: ContributorUi, onRoute: (String) -> Unit) {
    val c = ElioTheme.colors
    val route = u.route
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 55.dp)
            .then(if (route != null) Modifier.pressClickable(scale = MotionTokens.PRESS_SCALE_CARD, role = Role.Button) { onRoute(route) } else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(u.title, style = EbType.rowTitle, color = c.text1)
            Text(u.value, style = EbType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2)
        }
        // a cut shows in the warm accent; zeros stay muted so the row that moved today stands out
        val tone = when {
            u.delta != 0 -> c.text1
            else -> c.text2
        }
        Text(
            u.effect.removeSuffix(" pts"), Modifier.padding(start = 12.dp).widthIn(min = 28.dp),
            style = EbType.rowTitle.copy(fontWeight = if (u.delta != 0) FontWeight.Bold else FontWeight.SemiBold), color = tone, textAlign = TextAlign.End,
        )
        if (route != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.details), tint = c.text2, modifier = Modifier.padding(start = 12.dp).size(16.dp))
        else Spacer(Modifier.width(28.dp))
    }
}

/** Design sample states (why.html), also used by the shot test. */
object WhyDesign {
    private fun rows(rec: String, recSub: String) = listOf(
        ContributorUi("Recovery signal", recSub, rec, "hrv", if (rec == "0") 0 else -30),
        ContributorUi("Sleep", "7h 29 last night, need met", "0", "sleep"),
        ContributorUi("Resting heart", "61 bpm, normal", "0", null),
        ContributorUi("Legs", "Fresh, no hard sessions in 2 days", "0", null),
    )
    val default = WhyState("30 less today, while your recovery catches up.", "300 pts today, usual 330",
        rows("\u221230", "Week average 53 ms, under your 55\u201364 ms range"),
        reservePts = 20, foot = defaultFoot,
        summary = "This week\u2019s HRV average sits below your usual range. One easy day helps it back.")
    const val defaultFoot = "Your budget goes back to usual once the week\u2019s average is back in range."
    val nodata = WhyState("Your usual budget today.", "330 pts today, usual 330", rows("0", "Based on earlier nights"),
        reservePts = 20, foot = nodataFoot,
        summary = "No fresh recovery reading, so nothing is held back.")
    const val nodataFoot = "Your budget adjusts again when a new recovery reading comes in."
}

@Preview(showBackground = true) @Composable private fun WhyLight() = ElioTheme(false) { WhyScreen(WhySamples.wed21, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun WhyDark() = ElioTheme(true) { WhyScreen(WhyDesign.default, {}, {}, foot = WhyDesign.defaultFoot) }
