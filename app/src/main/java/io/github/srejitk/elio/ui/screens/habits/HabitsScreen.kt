package io.github.srejitk.elio.ui.screens.habits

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitChange
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.HABIT_DAYS
import io.github.srejitk.elio.ui.state.HabitAnswerUi
import io.github.srejitk.elio.ui.state.HabitReadUi
import io.github.srejitk.elio.ui.state.HabitRowUi
import io.github.srejitk.elio.ui.state.HabitsKind
import io.github.srejitk.elio.ui.state.HabitsUi
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import java.time.LocalDate

/** What the user's nights show about their habits, a week of days to log or correct, then each habit on its own. */
@Composable
fun HabitsScreen(state: HabitsUi, onAnswer: (LocalDate, Set<Habit>?) -> Unit, onBack: () -> Unit) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.habits), HeaderLead.BACK, onBack, detail = "Last ${HABIT_DAYS / 7} weeks")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Answer(state)
            LogDays(state, onAnswer)
            state.reads.forEach { ReadCard(it) }
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.notes.forEach { Text(it, style = EbType.headerDetail, color = c.text2) }
            }
        }
    }
}

@Composable
private fun Answer(state: HabitsUi) {
    val c = ElioTheme.colors
    val (tint, ink) = when (state.kind) {
        HabitsKind.WORSE, HabitsKind.MIXED -> c.caffeine.tint to c.caffeine.ink
        HabitsKind.BETTER -> c.okTint to c.okInk
        HabitsKind.UNCLEAR, HabitsKind.EARLY, HabitsKind.EMPTY -> c.card2 to c.text2Strong
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(tint).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(state.title, style = EbType.heroHeadline.copy(lineBreak = LineBreak.Heading), color = c.text1, modifier = Modifier.semantics { heading() })
        Text(state.line, style = EbType.bodyLarge.copy(lineBreak = LineBreak.Paragraph), color = c.text2Strong)
        state.next?.let { Text(it, style = EbType.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = ink, modifier = Modifier.padding(top = 4.dp)) }
    }
}

/** Opens on yesterday, or on today once yesterday is answered. */
@Composable
private fun LogDays(state: HabitsUi, onAnswer: (LocalDate, Set<Habit>?) -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    // by date, so the choice stays on its day when the day turns
    var picked by rememberSaveable { mutableLongStateOf((if (state.yesterday.habits == null) state.yesterday else state.days.last()).date.toEpochDay()) }
    val day = state.days.firstOrNull { it.date.toEpochDay() == picked } ?: state.yesterday
    Column(
        Modifier.fillMaxWidth().testTag("habit_log").clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(day.name, style = EbType.cardTitle, color = c.text1, modifier = Modifier.semantics { heading() })
        Row(Modifier.fillMaxWidth()) {
            state.days.forEach { d -> DayCell(d, d == day, Modifier.weight(1f)) { picked = d.date.toEpochDay() } }
        }
        HabitChips(day) { onAnswer(day.date, it) }
        Text(stringResource(R.string.filled_is_a_day_with_a_habit), style = EbType.headerDetail, color = c.text2)
    }
}

@Composable
private fun DayCell(d: HabitAnswerUi, on: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.testTag("habit_day_${d.label}").pressClickable(scale = 1f, onClick = onPick).clip(shape)
            .then(if (on) Modifier.border(1.5.dp, c.text1, shape) else Modifier).heightIn(min = 56.dp).padding(vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = d.line; role = Role.Tab; selected = on; onClick("Show this day") { onPick(); true } },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Text(d.label, style = EbType.axis, color = if (on) c.text1 else c.text2, maxLines = 1, softWrap = false)
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            when {
                d.habits == null -> Box(Modifier.size(4.dp).clip(CircleShape).background(c.outlineStrong))
                d.habits.isEmpty() -> Box(Modifier.size(16.dp).border(2.dp, c.outlineStrong, CircleShape))
                else -> Box(Modifier.size(16.dp).clip(CircleShape).background(c.text1))
            }
        }
    }
}

@Composable
private fun ReadCard(r: HabitReadUi) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().testTag("habit_read_${r.habit.name}").clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(r.name, style = EbType.cardTitle, color = c.text1, modifier = Modifier.semantics { heading() })
            // under five a side the verdict is the count
            if (r.rows.isNotEmpty()) Text(r.count, style = EbType.headerDetail, color = c.text2)
        }
        Text(r.verdict, style = EbType.body, color = c.text1)
        if (r.rows.isNotEmpty()) Table(r.rows)
        r.aside?.let { Text(it, style = EbType.headerDetail, color = c.text2) }
    }
}

@Composable
private fun Table(rows: List<HabitRowUi>) {
    val c = ElioTheme.colors
    Column {
        Cells("", "With it", "Others", c.text2, c.text2, Modifier.clearAndSetSemantics {})
        rows.forEach { r ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            val ink = when (r.change) { HabitChange.BETTER -> c.okInk; HabitChange.WORSE -> c.caffeine.ink; HabitChange.UNCLEAR -> c.text1 }
            val word = when (r.change) { HabitChange.BETTER -> "better"; HabitChange.WORSE -> "worse"; HabitChange.UNCLEAR -> "no clear difference" }
            Cells(r.label, r.with, r.without, ink, c.text1,
                Modifier.heightIn(min = 40.dp).clearAndSetSemantics { contentDescription = "${r.label}: ${r.with} with it, ${r.without} on other nights, $word" }, r.change != HabitChange.UNCLEAR)
        }
    }
}

@Composable
private fun Cells(label: String, with: String, without: String, withInk: Color, withoutInk: Color, modifier: Modifier, bold: Boolean = false) {
    val c = ElioTheme.colors
    val style = EbType.caption
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = style, color = c.text2, modifier = Modifier.weight(1.3f))
        Text(with, style = if (bold) style.copy(fontWeight = FontWeight.Bold) else style, color = withInk, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(without, style = style, color = withoutInk, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}
