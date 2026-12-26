package io.github.srejitk.elio.ui.screens.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StrapLiveSwitchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(live: Boolean?, calls: MutableList<Boolean>) = rule.setContent {
        ElioTheme(false) {
            SettingsScreen(SettingsState(Profile(34, true, 72.0), "7h", "Usual", "22:00", ThemePref.SYSTEM, "Connected", "0.1"),
                {}, {}, {}, strapLive = live, onStrapLive = { calls += it })
        }
    }

    @Test fun off_by_default_and_asks_to_turn_on() {
        val calls = mutableListOf<Boolean>()
        show(false, calls)
        rule.onNodeWithTag("row_strapLive").performScrollTo()
        rule.onNode(hasClickAction() and hasAnyAncestor(hasTestTag("row_strapLive"))).performClick()
        assertEquals(listOf(true), calls)
    }

    @Test fun hidden_when_not_offered() {
        show(null, mutableListOf())
        rule.onNodeWithTag("row_strapLive").assertDoesNotExist()
    }
}
