package io.github.srejitk.elio.ui.screens.plancheck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Effect
import io.github.srejitk.elio.engine.PlanPart
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.PLAN_CHECK_DAYS
import io.github.srejitk.elio.ui.state.PlanCheckKind
import io.github.srejitk.elio.ui.state.PlanCheckUi
import io.github.srejitk.elio.ui.state.PlanPartUi
import io.github.srejitk.elio.ui.state.PlanRowUi
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/** The way in, on Trends under the overview: the answer in two lines. */
@Composable
fun PlanCheckCard(state: PlanCheckUi, onOpen: () -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().testTag("plan_check").pressClickable(onClickLabel = "Open details", role = Role.Button, onClick = onOpen)
            .clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.did_the_plan_help), style = EbType.eyebrow, color = c.text2)
            Text(state.title, style = EbType.cardTitle, color = c.text1)
            Text(state.line, style = EbType.headerDetail, color = c.text2)
        }
        Text("›", style = EbType.stepTitle, color = c.text1, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** Days on plan against the other days: the answer, then bedtime, last call and the budget one by one. */
@Composable
fun PlanCheckScreen(state: PlanCheckUi, onBack: () -> Unit) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.did_the_plan_help), HeaderLead.BACK, onBack, detail = "Last ${PLAN_CHECK_DAYS / 7} weeks")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Answer(state)
            state.parts.forEach { PartCard(it) }
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.notes.forEach { Text(it, style = EbType.headerDetail, color = c.text2) }
            }
        }
    }
}

@Composable
private fun Answer(state: PlanCheckUi) {
    val c = ElioTheme.colors
    val (tint, ink) = when (state.kind) {
        PlanCheckKind.HELPS, PlanCheckKind.MIXED -> c.okTint to c.okInk
        PlanCheckKind.WORSE -> c.caffeine.tint to c.caffeine.ink
        PlanCheckKind.UNCLEAR, PlanCheckKind.EARLY -> c.card2 to c.text2Strong
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(tint).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(state.title, style = EbType.heroHeadline.copy(lineBreak = LineBreak.Heading), color = c.text1, modifier = Modifier.semantics { heading() })
        Text(state.line, style = EbType.bodyLarge.copy(lineBreak = LineBreak.Paragraph), color = c.text2Strong)
        state.next?.let { Text(it, style = EbType.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = ink, modifier = Modifier.padding(top = 4.dp)) }
    }
}

private fun partInk(p: PlanPart, c: EbColors): Color = when (p) {
    PlanPart.BED -> c.sleep.ink
    PlanPart.COFFEE -> c.caffeine.ink
    PlanPart.BUDGET -> c.text1
}

@Composable
private fun PartCard(p: PlanPartUi) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    val ink = partInk(p.part, c)
    Column(
        Modifier.fillMaxWidth().testTag("plan_part_${p.part.name}").clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.name, style = EbType.cardTitle, color = ink, modifier = Modifier.semantics { heading() })
            Text(p.count, style = EbType.headerDetail, color = c.text2)
        }
        if (p.keptDays + p.otherDays > 0) RecentDays(p.recent, ink)
        Text(p.verdict, style = EbType.body, color = c.text1)
        if (p.rows.isNotEmpty()) Table(p.rows)
        p.latest?.let { Text(it, style = EbType.headerDetail, color = c.text2) }
    }
}

/** The last two weeks: filled is a day on plan, a ring is another day, a small dot is one with nothing recorded. */
@Composable
private fun RecentDays(recent: List<Boolean?>, ink: Color) {
    val c = ElioTheme.colors
    val said = "Last ${recent.size} days: ${recent.count { it == true }} on plan, ${recent.count { it == false }} not, ${recent.count { it == null }} not recorded."
    Column(Modifier.clearAndSetSemantics { contentDescription = said }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            recent.forEach { kept ->
                Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                    when (kept) {
                        true -> Box(Modifier.size(16.dp).clip(CircleShape).background(ink))
                        false -> Box(Modifier.size(16.dp).border(2.dp, c.outlineStrong, CircleShape))
                        null -> Box(Modifier.size(4.dp).clip(CircleShape).background(c.outlineStrong))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.n2_weeks_ago), style = EbType.axis, color = c.text2)
            Text(stringResource(R.string.yesterday), style = EbType.axis, color = c.text2)
        }
    }
}

@Composable
private fun Table(rows: List<PlanRowUi>) {
    val c = ElioTheme.colors
    Column {
        Cells("", "On plan", "Other days", c.text2, c.text2, Modifier.clearAndSetSemantics {})
        rows.forEach { r ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            val ink = when (r.effect) { Effect.BETTER -> c.okInk; Effect.WORSE -> c.caffeine.ink; Effect.UNCLEAR -> c.text1 }
            val word = when (r.effect) { Effect.BETTER -> "better"; Effect.WORSE -> "worse"; Effect.UNCLEAR -> "no clear difference" }
            Cells(r.label, r.kept, r.other, ink, c.text1,
                Modifier.heightIn(min = 40.dp).clearAndSetSemantics { contentDescription = "${r.label}: ${r.kept} on plan, ${r.other} on other days, $word" }, r.effect != Effect.UNCLEAR)
        }
    }
}

@Composable
private fun Cells(label: String, kept: String, other: String, keptInk: Color, otherInk: Color, modifier: Modifier, bold: Boolean = false) {
    val c = ElioTheme.colors
    val style = EbType.caption
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = style, color = c.text2, modifier = Modifier.weight(1.3f))
        Text(kept, style = if (bold) style.copy(fontWeight = FontWeight.Bold) else style, color = keptInk, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(other, style = style, color = otherInk, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}
