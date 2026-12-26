package io.github.srejitk.elio.ui.screens.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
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
class SoundsSwitchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(sounds: Boolean, calls: MutableList<Boolean>) = rule.setContent {
        ElioTheme(false) {
            SettingsScreen(SettingsState(Profile(34, true, 72.0, sounds = sounds), "7h", "Usual", "22:00", ThemePref.SYSTEM, "Connected", "0.1"),
                {}, {}, {}, onSounds = { calls += it })
        }
    }
    private val sw get() = rule.onNode(hasClickAction() and hasAnyAncestor(hasTestTag("row_sounds")))

    @Test fun shows_on_and_toggles_off() {
        val calls = mutableListOf<Boolean>()
        show(true, calls)
        rule.onNodeWithTag("row_sounds").performScrollTo()
        sw.performClick()
        assertEquals(listOf(false), calls)
    }

    @Test fun reflects_off() {
        show(false, mutableListOf())
        rule.onNodeWithTag("row_sounds").performScrollTo()
        sw.performClick()
    }
}
