package io.github.srejitk.elio.ui.screens.session

import io.github.srejitk.elio.ui.state.LiveMode
import org.junit.Assert.assertEquals
import org.junit.Test

class HeroTextTest {
    @Test fun pausedShowsActiveUnit() {
        val s = LiveDesign.story.copy(mode = LiveMode.PAUSED, elapsedSec = 167)
        assertEquals(HeroText("Paused", "2:47", "active", false, true), heroText(s))
    }

    @Test fun liveShowsMinutes() {
        val s = LiveDesign.story.copy(mode = LiveMode.LIVE, elapsedSec = 28 * 60L, easeOffMin = 28)
        assertEquals(HeroText("Until you should ease off", "28", "min", false, false), heroText(s))
    }

    @Test fun ninetyPlusCap() {
        val s = LiveDesign.story.copy(mode = LiveMode.LIVE, easeOffMin = 95)
        assertEquals(HeroText("Until you should ease off", "90+", "min", false, false), heroText(s))
    }

    @Test fun pastEaseOffSaysNow() {
        val s = LiveDesign.pastLine
        assertEquals(HeroText("Ease off", "Now", "", true, false), heroText(s))
    }
}
