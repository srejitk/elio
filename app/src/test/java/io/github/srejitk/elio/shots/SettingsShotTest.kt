package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.ui.screens.settings.SettingsScreen
import io.github.srejitk.elio.ui.state.SettingsState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SettingsShotTest {
    private val state = SettingsState(
        profile = Profile(34, true, 90.5, heightCm = 190.0),
        sleepNeedLine = "7h 22 · learned", caffeineLine = "Usual · last call 19:55", reminderLine = "45 min before bed",
        appearance = ThemePref.SYSTEM, hcLine = "Synced 16:12", version = "0.4.0",
        wakeLine = "07:03", learnedWake = LocalTime.of(7, 3), waterLine = "2,900 ml",
    )

    @Test fun settingsDefault() = shoot("settings", "default", height = 1500) { SettingsScreen(state, {}, {}, {}) }

    @Test fun settingsFont130() = shoot("settings", "font130", fontScale = 1.3f, height = 2100) { SettingsScreen(state, {}, {}, {}) }
}
