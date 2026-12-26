package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.sleep.SleepScreen
import io.github.srejitk.elio.ui.screens.sleep.SleepStates
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SleepShotTest {
    private val s = SleepStates.state
    private val d = SleepStates.scene

    @Test fun sleepDefault() = shoot("sleep", "default", height = 934) { SleepScreen(s, {}, {}, {}, {}, scene = d) }

    @Test fun sleepReminderOn() = shoot("sleep", "reminderon", height = 934) { SleepScreen(s, {}, {}, {}, {}, reminderOn = true, scene = d) }

    @Test fun sleepLoading() = shoot("sleep", "loading") { SleepScreen(s, {}, {}, {}, {}, loading = true) }

    @Test fun sleepError() = shoot("sleep", "error") { SleepScreen(s, {}, {}, {}, {}, error = true) }

    @Test fun sleepLarge() = shoot("sleep", "large", fontScale = 1.3f, height = 1000) { SleepScreen(s, {}, {}, {}, {}, scene = d) }
}
