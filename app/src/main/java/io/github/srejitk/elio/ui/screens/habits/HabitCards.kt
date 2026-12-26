package io.github.srejitk.elio.ui.screens.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.ui.components.ListCard
import io.github.srejitk.elio.ui.components.ListRow
import io.github.srejitk.elio.ui.components.pressClickable
import io.github.srejitk.elio.ui.state.HabitAnswerUi
import io.github.srejitk.elio.ui.state.HabitsUi
import io.github.srejitk.elio.ui.state.label
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.MotionTokens

/**
 * Yesterday's question on Now. It stays open while the user is on the page, so a second habit can be added after the first,
 * and is one quiet row once they come back to it answered.
 */
@Composable
fun HabitAskCard(yesterday: HabitAnswerUi, onAnswer: (Set<Habit>?) -> Unit, onOpen: () -> Unit) {
    val asking = remember(yesterday.date) { yesterday.habits == null }
    if (!asking) {
        ListCard(modifier = Modifier.testTag("habitRow")) { ListRow(stringResource(R.string.habits), yesterday.line, chevron = true, onClick = onOpen) }
        return
    }
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().testTag("habitAsk").clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.any_of_these_yesterday), style = EbType.cardTitle, color = c.text1)
        HabitChips(yesterday, onAnswer)
        Text(
            if (yesterday.habits == null) "Elio compares the nights that follow." else "Saved. See what your habits do ›",
            style = EbType.headerDetail, color = c.text2,
            modifier = if (yesterday.habits == null) Modifier else Modifier.heightIn(min = 48.dp).testTag("habitAskOpen").pressClickable(role = Role.Button, onClick = onOpen).padding(vertical = 15.dp),
        )
    }
}

/** The habits of one day as chips that save at once. Taking the last one off leaves the day unanswered, not "none". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitChips(day: HabitAnswerUi, onAnswer: (Set<Habit>?) -> Unit) {
    val had = day.habits.orEmpty()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Habit.entries.forEach { h ->
            HabitChip(h.label, h in had, Modifier.testTag("habit_${h.name}")) { onAnswer((if (h in had) had - h else had + h).ifEmpty { null }) }
        }
        if (day.canBeNone) {
            val none = day.habits?.isEmpty() == true
            HabitChip("None of these", none, Modifier.testTag("habit_NONE")) { onAnswer(if (none) null else emptySet()) }
        }
    }
}

/** The select chip's look, as a checkbox: any number can be on. */
@Composable
private fun HabitChip(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.heightIn(min = 48.dp).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Checkbox, onClick = onClick)
            .semantics { toggleableState = if (on) ToggleableState.On else ToggleableState.Off },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.heightIn(min = 36.dp).clip(shape).background(if (on) c.pill else c.card)
                .then(if (on) Modifier else Modifier.border(1.dp, c.chipRing, shape)).padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, style = EbType.chip, color = if (on) c.pillInk else c.text1) }
    }
}

/** The way in, on Trends under the overview: the answer in two lines. */
@Composable
fun HabitsCard(state: HabitsUi, onOpen: () -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().testTag("habits_card").pressClickable(onClickLabel = "Open details", role = Role.Button, onClick = onOpen)
            .clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.your_habits), style = EbType.eyebrow, color = c.text2)
            Text(state.title, style = EbType.cardTitle, color = c.text1)
            Text(state.line, style = EbType.headerDetail, color = c.text2)
        }
        Text("›", style = EbType.stepTitle, color = c.text1, modifier = Modifier.clearAndSetSemantics {})
    }
}
