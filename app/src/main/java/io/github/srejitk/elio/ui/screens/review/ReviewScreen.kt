package io.github.srejitk.elio.ui.screens.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.MomentKind
import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.BottomBar
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.state.MomentUi
import io.github.srejitk.elio.ui.state.ReviewState
import io.github.srejitk.elio.ui.state.toLabel
import io.github.srejitk.elio.ui.theme.ElioTheme

internal fun labelText(l: MomentLabel): String = when (l) {
    MomentLabel.WALK -> "Walk"
    MomentLabel.WORKOUT -> "Workout"
    MomentLabel.STRESSED -> "Stressed"
    MomentLabel.PRIVATE -> "Private"
    MomentLabel.IGNORE -> "Ignore"
}

/** Tapping the chosen label again clears it. */
internal fun toggled(current: MomentLabel?, tapped: MomentLabel): MomentLabel? = if (current == tapped) null else tapped

@Composable
fun ReviewScreen(state: ReviewState, onLabel: (String, MomentLabel?) -> Unit, onOpenZepp: () -> Unit, onWindDown: () -> Unit, onBack: () -> Unit) {
    val c = ElioTheme.colors
    var expandedKey by remember { mutableStateOf<String?>(null) }
    val count = state.rows.size
    val detail = listOfNotNull(state.dateLine.ifEmpty { null }, "$count ${if (count == 1) "moment" else "moments"}").joinToString(" \u00B7 ")
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.review_today), HeaderLead.BACK, onBack, detail = detail)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.syncLine != null) SyncCard(state.syncLine, onOpenZepp)
            ReviewHero(empty = state.rows.isEmpty(), toLabel = state.toLabel())
            state.rows.forEach { m ->
                val label = m.label
                if (label != null && expandedKey != m.key) {
                    FoldedMoment(m) { expandedKey = m.key }
                } else {
                    MomentCard(m) { key, picked -> expandedKey = null; onLabel(key, picked) }
                }
            }
            if (state.privateCount > 0) PrivateFooter(state.privateCount)
        }
        BottomBar { ActionPill(stringResource(R.string.wind_down), null, onWindDown) }
    }
}

private fun row(t: String, k: MomentKind, title: String, d: String, l: MomentLabel? = null) =
    MomentUi("k$t", t, k, title, d, l)

internal val reviewDefault = ReviewState(
    null,
    listOf(
        row("08:10–08:35", MomentKind.MOVING, "On the move", "2,310 steps · avg 98 bpm", MomentLabel.WALK),
        row("15:00–15:20", MomentKind.STILL, "Still, heart up", "0 steps · avg 110 bpm"),
        row("18:05–18:50", MomentKind.ACTIVE, "Active", "4,980 steps · avg 132 bpm"),
    ),
    1, null, "Mon 14 Dec",
)
internal val reviewNeedsSync = ReviewState(
    "Newest reading 13:38. Open Zepp so today's moments are complete.",
    listOf(
        row("08:10–08:35", MomentKind.MOVING, "On the move", "2,310 steps · avg 98 bpm", MomentLabel.WALK),
        row("15:00–15:20", MomentKind.STILL, "Still, heart up", "0 steps · avg 110 bpm"),
    ),
    1, null, "Mon 14 Dec",
)
internal val reviewEmpty = ReviewState(null, emptyList(), 0, "No moments yet today.", "Mon 14 Dec")
internal val reviewLongDetail = ReviewState(
    null,
    listOf(
        row("15:00–15:20", MomentKind.STILL, "Still, heart up for a long stretch of the afternoon", "0 steps · avg 110 bpm · well above your usual resting level for this hour", MomentLabel.STRESSED),
        row("18:05–18:50", MomentKind.ACTIVE, "Active", "4,980 steps · avg 132 bpm"),
    ),
    12, null, "Mon 14 Dec",
)

@Preview @Composable private fun ReviewLight() = ElioTheme(false) { ReviewScreen(reviewDefault, { _, _ -> }, {}, {}, {}) }

@Preview @Composable private fun ReviewDark() = ElioTheme(true) { ReviewScreen(reviewNeedsSync, { _, _ -> }, {}, {}, {}) }
