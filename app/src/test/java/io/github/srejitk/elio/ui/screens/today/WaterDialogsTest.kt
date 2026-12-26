package io.github.srejitk.elio.ui.screens.today

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.ui.state.WaterEntryUi
import io.github.srejitk.elio.ui.state.WaterUi
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WaterDialogsTest {
    @get:Rule val rule = createComposeRule()

    private val now = Instant.parse("2026-12-14T14:10:00Z").toEpochMilli()
    private val entry = WaterEntryUi(1_000L, 250, "08:15")
    private val water = WaterUi(250, 2400, "250 of 2,400 ml", "A glass now gets you back on pace.", 0.1f, listOf(entry))

    private fun sheet(
        onAdd: (Int, Long) -> Unit = { _, _ -> },
        onEdit: (Long, Int, Long) -> Unit = { _, _, _ -> },
        onRemove: (Long) -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        rule.setContent {
            ElioTheme(false) {
                WaterSheetContent(water, onAdd, onEdit, onRemove, onDismiss, emptySet(), { now }, ZoneOffset.UTC)
            }
        }
    }

    @Test fun addingTwiceAddsOnce() {
        val added = mutableListOf<Pair<Int, Long>>()
        sheet(onAdd = { ml, at -> added += ml to at })
        // the same click handler twice, before the sheet closes
        val click = rule.onNodeWithText("Add 250 ml").fetchSemanticsNode().config[SemanticsActions.OnClick].action
        rule.runOnUiThread { click?.invoke(); click?.invoke() }
        assertEquals(listOf(250 to now), added)
    }

    @Test fun chipSetsTheAmountThatIsAdded() {
        val added = mutableListOf<Pair<Int, Long>>()
        sheet(onAdd = { ml, at -> added += ml to at })
        rule.onNodeWithText("500").performClick()
        rule.onNodeWithText("Add 500 ml").performClick()
        assertEquals(listOf(500 to now), added)
    }

    @Test fun sheetAmountSurvivesARestore() {
        val tester = StateRestorationTester(rule)
        tester.setContent {
            ElioTheme(false) {
                WaterSheetContent(water, { _, _ -> }, { _, _, _ -> }, {}, {}, emptySet(), { now }, ZoneOffset.UTC)
            }
        }
        rule.onNodeWithText("500").performClick()
        tester.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Add 500 ml").assertExists()
    }

    @Test fun editSheetSurvivesARestore() {
        val tester = StateRestorationTester(rule)
        tester.setContent {
            ElioTheme(false) {
                WaterSheetContent(water, { _, _ -> }, { _, _, _ -> }, {}, {}, emptySet(), { now }, ZoneOffset.UTC)
            }
        }
        rule.onNodeWithText("08:15 \u00b7 250").performClick()
        tester.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Editing 08:15 drink").assertExists()
        rule.onNodeWithText("Save").assertExists()
    }

    @Test fun savingAnEditTwiceSavesOnce() {
        val saved = mutableListOf<Triple<Long, Int, Long>>()
        sheet(onEdit = { old, ml, at -> saved += Triple(old, ml, at) })
        rule.onNodeWithText("08:15 \u00b7 250").performClick()
        rule.onNodeWithContentDescription("Increase").performClick()
        // the same click handler twice, before the sheet closes
        val click = rule.onNodeWithText("Save").fetchSemanticsNode().config[SemanticsActions.OnClick].action
        rule.runOnUiThread { click?.invoke(); click?.invoke() }
        assertEquals(listOf(Triple(1_000L, 300, 1_000L)), saved)
    }

    @Test fun removingAnEntryCallsRemoveAndCloses() {
        val removed = mutableListOf<Long>()
        var dismissed = 0
        sheet(onRemove = { removed += it }, onDismiss = { dismissed++ })
        rule.onNodeWithText("08:15 \u00b7 250").performClick()
        rule.onNodeWithText("Delete").performClick()
        assertEquals(listOf(1_000L), removed)
        assertEquals(1, dismissed)
    }
}
