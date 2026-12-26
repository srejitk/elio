package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.session.LiveDesign
import io.github.srejitk.elio.ui.screens.session.LiveSessionScreen
import io.github.srejitk.elio.ui.state.LiveSessionState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionShotTest {
    private fun s(state: String, st: LiveSessionState, fontScale: Float = 1f) =
        shoot("session", state, fontScale) { LiveSessionScreen(st, {}, {}, {}, {}, {}, startedLabel = "Started 20:00") }

    @Test fun sessionStory() = s("story", LiveDesign.story)

    @Test fun sessionPaused() = s("paused", LiveDesign.paused)

    @Test fun sessionPausedFont130() = s("pausedfont130", LiveDesign.paused, 1.3f)

    @Test fun sessionStrapLost() = s("straplost", LiveDesign.strapLost)

    @Test fun sessionStrapLostFont130() = s("straplostfont130", LiveDesign.strapLost, 1.3f)

    @Test fun sessionEaseOffSoon() = s("easeoffsoon", LiveDesign.easeOffSoon)

    @Test fun sessionPastLine() = s("pastline", LiveDesign.pastLine)

    @Test fun sessionEasyRun() = s("easyrun", LiveDesign.easyRun)

    @Test fun sessionWalk() = s("walk", LiveDesign.walk)

    @Test fun sessionEmptyHr() = s("emptyhr", LiveDesign.emptyHr)

    @Test fun sessionFont130() = s("font130", LiveDesign.story, 1.3f)
}
