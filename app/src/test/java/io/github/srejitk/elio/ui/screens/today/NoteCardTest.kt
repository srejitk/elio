package io.github.srejitk.elio.ui.screens.today

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.ui.state.NowAction
import io.github.srejitk.elio.ui.state.NowNoteUi
import io.github.srejitk.elio.ui.state.SleepCheckUi
import io.github.srejitk.elio.ui.state.SyncNoteUi
import io.github.srejitk.elio.ui.state.TodayBuilder
import io.github.srejitk.elio.ui.state.TodayMode
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Each note as the builder words it, tapped: the label and what it does come from two files. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteCardTest {
    @get:Rule val rule = createComposeRule()
    private val actions = mutableListOf<NowAction>()
    private val slept = mutableListOf<Int>()

    private fun show(note: NowNoteUi?) = rule.setContent { ElioTheme(false) { NoteCard(note!!, { actions += it }, { slept += it }) } }
    private fun noSleep() = TodayBuilder.nowNote(TodayMode.NORMAL, null, null, SleepCheckUi("No sleep recorded last night", "b"))
    private fun sync(failed: Boolean) = TodayBuilder.nowNote(TodayMode.NORMAL, null, SyncNoteUi("t", "b", failed), null)

    @Test fun stayedUpSavesANightAwake() {
        show(noSleep())
        rule.onNodeWithText("Stayed up").performClick()
        assertEquals(listOf(NowAction.STAYED_UP), actions)
    }

    @Test fun iSleptAsksForTheHoursAndSavesThem() {
        show(noSleep())
        rule.onNodeWithText("I slept…").performClick()
        rule.onNodeWithText("How long did you sleep?").assertIsDisplayed()
        assertEquals(emptyList<NowAction>(), actions)
        rule.onNodeWithText("6.5 h").performClick()
        rule.onNodeWithText("Save, 6.5 h").performClick()
        assertEquals(listOf(390), slept)
        assertEquals(listOf(NowAction.SLEPT), actions)
    }

    @Test fun syncNotesActAndCanBePutAway() {
        show(sync(failed = false))
        rule.onNodeWithText("Allow again").performClick()
        rule.onNodeWithText("Not now").performClick()
        assertEquals(listOf(NowAction.ALLOW_SYNC, NowAction.HIDE_SYNC_NOTE), actions)
    }

    @Test fun aFailedSyncRefreshes() {
        show(sync(failed = true))
        rule.onNodeWithText("Refresh now").performClick()
        assertEquals(listOf(NowAction.REFRESH), actions)
    }
}
