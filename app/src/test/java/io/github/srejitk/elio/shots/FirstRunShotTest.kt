package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.data.HcAvailability
import io.github.srejitk.elio.ui.screens.firstrun.FirstRunSamples
import io.github.srejitk.elio.ui.screens.firstrun.FirstRunScreen
import io.github.srejitk.elio.ui.state.FirstRunExtras
import io.github.srejitk.elio.ui.state.FirstRunState
import io.github.srejitk.elio.ui.state.FirstRunStep
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FirstRunShotTest {
    private val none: (Int, Boolean, Double) -> Unit = { _, _, _ -> }
    private val aboutYou = FirstRunState(FirstRunStep.PROFILE, true, 34, true, 90.5)

    @Test fun welcome() = shoot("firstrun", "welcome") { FirstRunScreen(FirstRunSamples.welcome, {}, {}, none) }

    @Test fun hcAllow() = shoot("firstrun", "hc-allow") { FirstRunScreen(FirstRunSamples.hc, {}, {}, none) }

    @Test fun hcFound() = shoot("firstrun", "hc-found") { FirstRunScreen(FirstRunSamples.hcDone, {}, {}, none, extras = FirstRunSamples.found) }

    @Test fun hcRefused() = shoot("firstrun", "hc-refused") { FirstRunScreen(FirstRunSamples.hc.copy(hcDenied = true), {}, {}, none) }

    @Test fun hcMissing() = shoot("firstrun", "hc-missing") { FirstRunScreen(FirstRunSamples.hc.copy(hc = HcAvailability.NOT_INSTALLED), {}, {}, none) }

    @Test fun hcUnsupported() = shoot("firstrun", "hc-unsupported") { FirstRunScreen(FirstRunSamples.hc.copy(hc = HcAvailability.UNSUPPORTED), {}, {}, none) }

    @Test fun aboutYou() = shoot("firstrun", "about-you") { FirstRunScreen(aboutYou, {}, {}, none, extras = FirstRunSamples.found) }

    @Test fun sleep() = shootAfter("firstrun", "sleep", 1f, 844, { onNode(hasText("Continue") and hasClickAction()).performClick(); waitForIdle() }) {
        FirstRunScreen(aboutYou, {}, {}, none, extras = FirstRunSamples.found)
    }

    @Test fun ready() = shootAfter("firstrun", "ready", 1f, 844, {
        onNode(hasText("Continue") and hasClickAction()).performClick(); waitForIdle()
        onNode(hasText("Looks right") and hasClickAction()).performClick(); waitForIdle()
    }) { FirstRunScreen(aboutYou, {}, {}, none, extras = FirstRunSamples.found) }

    /** What a new user sees: Health Connect allowed, nothing read yet, so every number is a starting one. */
    @Test fun aboutYouNew() = shoot("firstrun", "about-you-new") { FirstRunScreen(aboutYou, {}, {}, none) }

    @Test fun sleepNew() = shootAfter("firstrun", "sleep-new", 1f, 844, { onNode(hasText("Continue") and hasClickAction()).performClick(); waitForIdle() }) {
        FirstRunScreen(aboutYou, {}, {}, none)
    }

    @Test fun readyNew() = shootAfter("firstrun", "ready-new", 1f, 844, {
        onNode(hasText("Continue") and hasClickAction()).performClick(); waitForIdle()
        onNode(hasText("Looks right") and hasClickAction()).performClick(); waitForIdle()
    }) { FirstRunScreen(aboutYou, {}, {}, none) }

    @Test fun font130() = shoot("firstrun", "font130", fontScale = 1.3f) { FirstRunScreen(aboutYou, {}, {}, none, extras = FirstRunSamples.found) }
}
