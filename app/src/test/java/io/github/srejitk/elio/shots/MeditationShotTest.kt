package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.meditation.MeditationSamples
import io.github.srejitk.elio.ui.screens.meditation.MeditationScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MeditationShotTest {
    @Test fun ready() = shoot("meditation", "ready") { MeditationScreen(MeditationSamples.ready, {}, {}, {}) }

    @Test fun running() = shoot("meditation", "running") { MeditationScreen(MeditationSamples.running, {}, {}, {}) }

    @Test fun settled() = shoot("meditation", "settled") { MeditationScreen(MeditationSamples.settled, {}, {}, {}) }

    @Test fun finished() = shoot("meditation", "finished") { MeditationScreen(MeditationSamples.finished, {}, {}, {}) }

    @Test fun endedEarly() = shoot("meditation", "ended-early") { MeditationScreen(MeditationSamples.endedEarly, {}, {}, {}) }

    @Test fun font130() = shoot("meditation", "font130", fontScale = 1.3f) { MeditationScreen(MeditationSamples.running, {}, {}, {}) }

    @Test fun finishedFromWinddown() = shoot("meditation", "finished-from-winddown") { MeditationScreen(MeditationSamples.finished, {}, {}, {}, doneLabel = "Back to wind-down") }
}
