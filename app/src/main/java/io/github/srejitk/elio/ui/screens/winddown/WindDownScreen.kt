package io.github.srejitk.elio.ui.screens.winddown

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.ActionKind
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.FlatCard
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.TextLink
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.screens.settings.SleepGoalDialog
import io.github.srejitk.elio.ui.state.ReadyCheckUi
import io.github.srejitk.elio.ui.state.WindDownRow
import io.github.srejitk.elio.ui.state.WindDownState
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.NightTheme
import java.time.LocalTime

/** Unknown states render as "next". */
internal fun rowState(s: String): String = if (s == "done" || s == "now") s else "next"

/** Which glyph marks a row. */
internal enum class MarkerIcon { BELL, CUP, BREATHE, MOON, DOT }

/** The marker glyph comes from what the row is, never from where it sits in the list. */
internal fun markerIcon(kind: ActionKind): MarkerIcon = when (kind) {
    ActionKind.WIND_DOWN -> MarkerIcon.BELL
    ActionKind.LAST_CALL -> MarkerIcon.CUP
    ActionKind.BREATHE -> MarkerIcon.BREATHE
    ActionKind.BED -> MarkerIcon.MOON
    else -> MarkerIcon.DOT
}

/** The callout's second line: "Now" only for the row that is due (state "now"), else its time. */
internal fun calloutSub(r: WindDownRow): String = if (r.state == "now") "Now" else r.time

internal enum class WindPhase { BEFORE, DURING, PAST, UNKNOWN }

/** The big line: [label] over [num] [unit]; [num] is null when the clock is unknown. */
internal data class WindHero(val phase: WindPhase, val label: String, val num: String?, val unit: String)

/** "23:30" to minutes since midnight; null when it is not a time. */
internal fun parseMin(t: String?): Int? {
    val p = t?.trim()?.split(":") ?: return null
    if (p.size != 2) return null
    val h = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    return if (h in 0..23 && m in 0..59) h * 60 + m else null
}

/** This long after a bedtime past midnight the clock belongs to the evening before the next one. */
private const val NIGHT_MIN = 6 * 60

/**
 * Minutes on the line [bed] is on, so the night reads in one piece across midnight: small clock readings after an evening
 * bedtime count as the next day, and the evening before a bedtime past midnight counts back from it.
 */
private fun unwrap(min: Int, bed: Int): Int = when {
    bed >= 12 * 60 -> if (min < 6 * 60) min + 1440 else min
    min >= bed + NIGHT_MIN -> min - 1440
    else -> min
}

private fun clock(min: Int): String = Math.floorMod(min, 1440).let { "%02d:%02d".format(it / 60, it % 60) }

private fun windStartMin(s: WindDownState, bed: Int): Int =
    parseMin(s.rows.firstOrNull { it.kind == ActionKind.WIND_DOWN }?.time ?: s.rows.firstOrNull()?.time)?.let { unwrap(it, bed) } ?: (bed - 45)

/** Before the wind-down: "starts in N min"; from then to bed: "Bed in N min"; after: "Past your bedtime +N min". */
internal fun windHero(s: WindDownState): WindHero {
    val bed = parseMin(s.bedtime)
    val raw = s.clockMin ?: parseMin(s.nowLabel)
    if (bed == null || raw == null) return WindHero(WindPhase.UNKNOWN, s.directive, null, "")
    val now = unwrap(raw, bed)
    val start = windStartMin(s, bed)
    return when {
        now >= bed + 1 -> WindHero(WindPhase.PAST, "Past your bedtime", "+${now - bed}", "min")
        now < start && start - now >= 120 -> WindHero(WindPhase.BEFORE, "Wind-down starts at", clock(start), "")
        now < start -> WindHero(WindPhase.BEFORE, "Wind-down starts in", "${start - now}", "min")
        else -> WindHero(WindPhase.DURING, "Bed in", "${(bed - now).coerceAtLeast(0)}", "min")
    }
}

/** How full the link below row [i] is, 0..1: done rows are full, the due row fills toward the next, the rest are empty. */
internal fun linkFill(rows: List<WindDownRow>, i: Int, clockMin: Int?, bed: Int?): Float {
    val r = rows[i]
    if (rowState(r.state) == "done") return 1f
    if (rowState(r.state) != "now") return 0f
    val a = parseMin(r.time) ?: return 0f
    val b = parseMin(rows.getOrNull(i + 1)?.time) ?: return 0f
    val now = clockMin ?: return 0f
    val ref = bed ?: b
    val from = unwrap(a, ref)
    return ((unwrap(now, ref) - from).toFloat() / (unwrap(b, ref) - from).coerceAtLeast(1)).coerceIn(0f, 1f)
}

/** The grey line under the due row; the row's kind says what to do there. */
internal fun rowDetail(r: WindDownRow, past: Boolean, planLine: String): String = when {
    r.kind == ActionKind.WIND_DOWN -> planLine.ifEmpty { "Phone on charge across the room, lights low." }
    r.kind == ActionKind.BREATHE -> "Six breaths a minute brings your heart rate down before you lie down. Start it below."
    r.kind == ActionKind.BED && past -> "Each 15 min from here comes off tonight's sleep."
    r.kind == ActionKind.BED -> "Bed now gives you the full night before your alarm."
    else -> ""
}

@Composable
private fun HeroBlock(s: WindDownState, hero: WindHero) {
    val n = ElioTheme.colors.night
    val ink = if (hero.phase == WindPhase.PAST) n.warnInk else n.ink
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 14.dp).testTag("windHero"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(hero.label, style = EbType.eyebrow.copy(fontSize = EbType.eyebrow.fontSize), color = ink, modifier = Modifier.testTag("heroLabel"))
        if (hero.num != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                Text(hero.num, style = EbType.numeralNight, color = n.text1, modifier = Modifier.testTag("heroNum"))
                if (hero.unit.isNotEmpty()) Text(hero.unit, style = EbType.cardFigure.copy(fontWeight = FontWeight.Medium), color = n.text2, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
        val line = s.subLine.ifEmpty { "Bed by ${s.bedtime}" }
        Text(line, style = EbType.guidance, color = n.text1, modifier = Modifier.padding(top = 6.dp).testTag("heroLine"))
        if (s.needLine.isNotEmpty()) Text(s.needLine, style = EbType.body, color = n.text2, modifier = Modifier.padding(top = 6.dp).testTag("needLine"))
    }
}

@Composable
private fun TimelineCard(s: WindDownState, hero: WindHero) {
    val n = ElioTheme.colors.night
    val bed = parseMin(s.bedtime)
    var colPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val colDp = maxOf(44.dp, with(density) { colPx.toDp() })
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(n.card).padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp).testTag("tonight")) {
        s.rows.forEachIndexed { i, r ->
            val st = rowState(r.state)
            val linked = i < s.rows.lastIndex
            val fill = if (linked) linkFill(s.rows, i, s.clockMin ?: parseMin(s.nowLabel), bed) else 0f
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    .drawBehind {
                        if (linked) {
                            val x = (colDp + 18.dp).toPx(); val w = 2.dp.toPx()
                            val top = 30.dp.toPx(); val len = size.height + 12.dp.toPx() - top
                            drawRoundRect(n.track, Offset(x, top), Size(w, len), CornerRadius(1.dp.toPx()))
                            if (fill > 0f) drawRoundRect(n.accent, Offset(x, top), Size(w, len * fill), CornerRadius(1.dp.toPx()))
                        }
                    }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top,
            ) {
                Text(
                    r.time, Modifier.widthIn(min = colDp).onSizeChanged { if (it.width > colPx) colPx = it.width },
                    softWrap = false, maxLines = 1, textAlign = TextAlign.End,
                    style = EbType.caption.copy(fontSize = EbType.caption.fontSize, lineHeight = EbType.cardTitle.lineHeight, fontWeight = if (st == "now") FontWeight.SemiBold else FontWeight.Normal),
                    color = if (st == "next") n.textMuted else n.text1,
                )
                val dotBg = when (st) { "done" -> n.accent; "now" -> n.bg; else -> n.card }
                val dotBorder = if (st == "next") n.dotNext else n.accent
                Box(
                    Modifier.padding(top = 4.dp).size(14.dp)
                        .drawBehind { if (st == "now") drawCircle(n.glow, radius = size.minDimension / 2 + 3.5.dp.toPx()) }
                        .background(dotBg, CircleShape).border(2.dp, dotBorder, CircleShape)
                        .testTag("dot-$st"),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        r.text, style = EbType.bodyLarge.copy(fontWeight = if (st == "now") FontWeight.SemiBold else FontWeight.Normal),
                        color = if (st == "done") n.textMuted else n.text1,
                        textDecoration = if (st == "done") TextDecoration.LineThrough else TextDecoration.None,
                    )
                    val d = if (st == "now") rowDetail(r, hero.phase == WindPhase.PAST, s.planLine) else ""
                    if (d.isNotEmpty()) Text(d, style = EbType.caption.copy(fontWeight = FontWeight.Normal), color = n.text2)
                }
            }
        }
    }
}

@Composable
private fun ChecksCard(checks: List<ReadyCheckUi>) {
    val n = ElioTheme.colors.night
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(n.card).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp).testTag("readyChecks")) {
        Text(stringResource(R.string.ready_for_sleep), style = EbType.eyebrow, color = n.text2, modifier = Modifier.padding(bottom = 4.dp))
        checks.forEachIndexed { i, k ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(n.divider))
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).background(if (k.ok) n.tint else n.warnTint, CircleShape), contentAlignment = Alignment.Center) {
                    if (k.ok) Icon(Glyphs.check, null, tint = n.ink, modifier = Modifier.size(14.dp))
                    else Text("!", style = EbType.chip.copy(fontWeight = FontWeight.ExtraBold), color = n.warnInk)
                }
                Column(Modifier.weight(1f)) {
                    Text(k.title, style = EbType.bodyLarge.copy(fontSize = EbType.cardTitle.fontSize, lineHeight = EbType.cardTitle.lineHeight), color = n.text1)
                    Text(k.detail, style = EbType.headerDetail, color = n.text2)
                }
                Text(k.state, style = EbType.chip, color = if (k.ok) n.ink else n.warnInk)
            }
        }
    }
}

/** The 60 dp breathe pill: a fill that grows and shrinks over a 10 s cycle is the pace. */
@Composable
private fun BreathePill(onClick: () -> Unit, progress: Float, still: Boolean = false) {
    val n = ElioTheme.colors.night
    val tri = 1f - kotlin.math.abs(2f * progress - 1f)
    val eased = tri * tri * (3f - 2f * tri)
    val frac = if (still) 0.45f else 0.4f + 0.6f * eased
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.fillMaxWidth().height(60.dp).clip(shape).background(n.tint)
            .pressClickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Breathe for 10 minutes, 6 breaths a minute" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(frac).background(n.accent.copy(alpha = 0.45f)))
        Text(stringResource(R.string.breathe_for_10_min), style = EbType.buttonLarge, color = n.text1)
    }
}

@Composable
private fun Goodnight(lineAt: String, onUndo: () -> Unit) {
    val n = ElioTheme.colors.night
    Column(
        Modifier.fillMaxSize().background(n.goodnightBg).clickable(enabled = false, onClick = {}).padding(32.dp).testTag("goodnight"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Icon(Glyphs.moon, null, tint = n.goodnightMoon, modifier = Modifier.size(40.dp))
        Text(stringResource(R.string.goodnight), style = EbType.cardFigure, color = n.goodnightTitle)
        Text("Lights out at $lineAt. Elio stays quiet until your alarm.", style = EbType.bodyLarge.copy(fontSize = EbType.cardTitle.fontSize, fontWeight = FontWeight.Normal), color = n.goodnightLine, textAlign = TextAlign.Center)
        Box(Modifier.padding(top = 18.dp).heightIn(min = 48.dp).pressClickable(role = Role.Button, onClick = onUndo).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.not_yet_undo), style = EbType.button.copy(fontSize = EbType.caption.fontSize), color = n.goodnightLine)
        }
    }
}

@Composable
fun WindDownScreen(
    state: WindDownState, onStart: () -> Unit, onBack: () -> Unit, onPlan: () -> Unit = {},
    nowLabel: String = state.nowLabel, subLine: String = state.subLine,
    /** Saves a sleep goal picked from the no-goal card (bed, wake). */
    onSetGoal: (LocalTime?, LocalTime?) -> Unit = { _, _ -> },
) = NightTheme {
    val c = ElioTheme.colors
    val n = c.night
    val s = state.copy(subLine = subLine)
    val hero = windHero(s)
    var inBed by remember { mutableStateOf(false) }
    val off = LocalAnimationsOff.current
    val cycle = if (off) 0f else {
        val t = rememberInfiniteTransition(label = "pace")
        val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(10_000, easing = LinearEasing), RepeatMode.Restart), label = "p")
        p
    }
    val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
    val actions: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BreathePill(onStart, cycle, off)
            Box(Modifier.fillMaxWidth().heightIn(min = 18.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (cycle < 0.5f) "Breathe in · the fill is the pace" else "Breathe out · 6 breaths a minute",
                    style = EbType.axis, color = n.text2, textAlign = TextAlign.Center, modifier = Modifier.testTag("breatheCaption"),
                )
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).pressClickable(role = Role.Button, onClick = { inBed = true }).testTag("inBed"), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.im_in_bed), style = EbType.button, color = n.ink)
            }
        }
    }
    Box(Modifier.fillMaxSize().background(c.base)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            ElioHeader(stringResource(R.string.wind_down_2), HeaderLead.BACK, onBack, trailing = {
                if (nowLabel.isNotEmpty()) Text(nowLabel, style = EbType.bodyLarge.copy(fontSize = EbType.guidance.fontSize), color = n.text2, modifier = Modifier.testTag("clock"))
            })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                HeroBlock(s, hero)
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimelineCard(s, hero)
                    if (s.checks.isNotEmpty()) ChecksCard(s.checks)
                    if (s.noGoal) {
                        var goalOpen by remember { mutableStateOf(false) }
                        if (goalOpen) SleepGoalDialog(null, null, { b, w -> onSetGoal(b, w) }, {}, { goalOpen = false })
                        FlatCard(Modifier.testTag("noGoalCard")) {
                            Text(stringResource(R.string.set_a_sleep_goal_so_elio_plans), style = EbType.body, color = c.text1)
                            Spacer(Modifier.height(8.dp))
                            ActionPill(stringResource(R.string.set_goal), null, { goalOpen = true }, Modifier.testTag("setGoal"))
                        }
                    }
                    // the if-then plan: set once in Settings, shown here where it is acted on
                    FlatCard {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                s.planLine.ifEmpty { "Pick a first move for the evening, so winding down is one clear step." },
                                style = EbType.body, color = if (s.planLine.isEmpty()) c.text2 else c.text1,
                                modifier = Modifier.weight(1f).testTag("planLine"),
                            )
                            TextLink(if (s.planLine.isEmpty()) "Set it" else "Change", onPlan, Modifier.testTag("planEdit"))
                        }
                    }
                    Text(s.tomorrowLine, style = EbType.body, color = c.text2, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                }
                if (bigText) actions()
            }
            if (!bigText) actions()
        }
        if (inBed) Goodnight(nowLabel.ifEmpty { s.bedtime }) { inBed = false }
    }
}

private fun mins(h: Int, m: Int = 0) = h * 60 + m

private fun fixtureRows(vararg states: String) = listOf(
    WindDownRow("22:45", "Start winding down", states[0], 0, ActionKind.WIND_DOWN),
    WindDownRow("23:15", "Slow breathing, 10 min", states[1], 0, ActionKind.BREATHE),
    WindDownRow("23:30", "In bed, lights out", states[2], 0, ActionKind.BED),
)

private const val fixturePlan = "At 22:45, 45 min before bed, I will put my phone down."
private const val fixtureTomorrow = "Tomorrow: up by 07:30, 8h 00m in bed."

private fun hm(min: Int) = "%02d:%02d".format((min / 60) % 24, min % 60)
private fun dur(min: Int) = "${min / 60}h ${"%02d".format(min % 60)}"

private val fixtureChecks = listOf(
    ReadyCheckUi("Caffeine at bedtime", "~12 mg · sleep-safe is under 40", "Clear", true),
    ReadyCheckUi("Heart rate", "68 bpm now · resting is 61", "Settling", false),
    ReadyCheckUi("Last hard effort", "Table tennis ended 20:45, 2h 45 before bed", "Clear", true),
)

object WindDownSamples {
    private const val bed = 23 * 60 + 30
    private const val alarm = 24 * 60 + 6 * 60 + 50
    private const val need = 7 * 60 + 22

    /** The tonight state at [clock] minutes: rows, hero line and clock follow the board's rules. */
    private fun at(clock: Int, checks: List<ReadyCheckUi> = fixtureChecks): WindDownState {
        val cur = listOf(mins(22, 45), mins(23, 15), bed).indexOfLast { clock >= it }
        val past = clock >= bed + 1
        val states = (0..2).map { i -> if (past) (if (i < 2) "done" else "now") else if (i < cur) "done" else if (i == cur) "now" else "next" }
        val from = if (past) clock else bed
        val sleep = alarm - from
        val line = when {
            past -> "Lights out now still gives you ${dur(sleep)} before your 06:50 alarm" + if (sleep < need) ", ${need - sleep} min under your need." else "."
            cur < 0 -> "Bed by 23:30 gives you ${dur(sleep)} before your 06:50 alarm. You need about ${dur(need)}."
            else -> "Lights out at 23:30 gives you ${dur(sleep)} before your 06:50 alarm."
        }
        return WindDownState(
            "Bed by 23:30. Wind down from 22:45.", "23:30", fixtureRows(*states.toTypedArray()), fixtureTomorrow, cur >= 0, fixturePlan,
            nowLabel = hm(clock), subLine = line, checks = checks, clockMin = clock,
        )
    }

    /** 22:20, before the wind-down. */
    val state = at(mins(22, 20))

    /** 22:50, Bed in 40 min, first step due. */
    val bedIn40 = at(mins(22, 50))

    /** Wind-down has started: slow breathing is due. */
    val active = at(mins(23, 20))

    /** 23:41, past the bedtime. */
    val pastBed = at(mins(23, 41))

    /** A late coffee and a racing heart: both checks amber. */
    val highCaffeine = at(
        mins(22, 50),
        listOf(
            ReadyCheckUi("Caffeine at bedtime", "~85 mg at 23:30 · above the 40 mg sleep-safe line", "High", false),
            ReadyCheckUi("Heart rate", "78 bpm · 17 above resting. Breathing brings it down", "Settling", false),
            fixtureChecks[2],
        ),
    )

    /** The device case at 12:22, hours before the wind-down. */
    val device = at(mins(12, 22)).copy(
        rows = listOf(
            WindDownRow("14:00", "Energy dip", "next", 0, ActionKind.DIP),
            WindDownRow("17:00", "Last call for coffee", "next", 0, ActionKind.LAST_CALL),
            WindDownRow("22:45", "Start winding down", "next", 0, ActionKind.WIND_DOWN),
            WindDownRow("23:15", "Slow breathing, 10 min", "next", 0, ActionKind.BREATHE),
            WindDownRow("23:30", "In bed, lights out", "next", 0, ActionKind.BED),
        ),
        subLine = "Next: energy dip at 14:00.",
    )

    /** A goal shorter than the need. */
    val short = state.copy(needLine = "Your goal gives 7h 00m. Elio thinks you need 7h 25m.")

    /** No goal set: the card offers one. */
    val noGoal = state.copy(noGoal = true)
}

val windDownDefault = WindDownSamples.state
val windDownLate = WindDownSamples.active

@Preview @Composable private fun WindDownLight() = ElioTheme(false) { WindDownScreen(WindDownSamples.state, {}, {}) }

@Preview @Composable private fun WindDownDark() = ElioTheme(true) { WindDownScreen(WindDownSamples.pastBed, {}, {}) }
