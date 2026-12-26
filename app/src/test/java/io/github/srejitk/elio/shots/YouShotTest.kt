package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.ui.screens.body.BodySamples
import io.github.srejitk.elio.ui.screens.you.YouScreen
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
class YouShotTest {
    private val settings = SettingsState(
        profile = Profile(34, true, 90.5, heightCm = 190.0, goalBed = LocalTime.of(23, 30), targetWake = LocalTime.of(6, 50)),
        sleepNeedLine = "7h 22 · learned from 60 nights", caffeineLine = "Usual · 40 mg", reminderLine = "45 min before bed",
        appearance = ThemePref.SYSTEM, hcLine = "Synced 16:12", version = "0.4.0",
        wakeLine = "06:50", learnedWake = LocalTime.of(6, 50), waterLine = "2,900 ml", nudgesLine = "5 of 7 on",
    )

    @Test fun youStory() = shoot("you", "story", height = 1500) { YouScreen(settings, BodySamples.state, {}, {}, {}) }

    @Test fun youFont130() = shoot("you", "font130", fontScale = 1.3f, height = 1900) { YouScreen(settings, BodySamples.state, {}, {}, {}) }
}
