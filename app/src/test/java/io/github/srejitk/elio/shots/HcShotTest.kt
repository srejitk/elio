package io.github.srejitk.elio.shots

import io.github.srejitk.elio.RationaleScreen
import io.github.srejitk.elio.ui.screens.firstrun.FirstRunSamples
import io.github.srejitk.elio.ui.screens.firstrun.FirstRunScreen
import io.github.srejitk.elio.ui.screens.settings.HcSamples
import io.github.srejitk.elio.ui.screens.settings.HealthConnectScreen
import io.github.srejitk.elio.ui.state.FirstRunState
import io.github.srejitk.elio.ui.state.FirstRunStep
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HcShotTest {
    @Test fun hcAllowed() = shoot("hc", "allowed") {
        HealthConnectScreen(HcSamples.allowed, {}, {}, {}, onSync = {})
    }

    @Test fun hcAllowedFont130() = shoot("hc", "allowed-font130", fontScale = 1.3f) {
        HealthConnectScreen(HcSamples.allowed, {}, {}, {}, onSync = {})
    }

    @Test fun hcMissingFont130() = shoot("hc", "missing-font130", fontScale = 1.3f) { HealthConnectScreen(HcSamples.missing, {}, {}, {}) }

    @Test fun hcSomeOff() = shoot("hc", "someoff", height = 1240) { HealthConnectScreen(HcSamples.someOff, {}, {}, {}, onSync = {}) }

    @Test fun hcMissing() = shoot("hc", "missing") { HealthConnectScreen(HcSamples.missing, {}, {}, {}) }

    @Test fun frWelcome() = shoot("firstrun", "welcome") { FirstRunScreen(FirstRunSamples.welcome, {}, {}, { _, _, _ -> }) }

    @Test fun rationale() = shoot("hc", "rationale", height = 1240) { RationaleScreen() }

    @Test fun frHc() = shoot("firstrun", "hc") { FirstRunScreen(FirstRunSamples.hc, {}, {}, { _, _, _ -> }) }

    @Test fun frProfile() = shoot("firstrun", "profile") {
        FirstRunScreen(FirstRunState(FirstRunStep.PROFILE, true, 34, true, 90.5), {}, {}, { _, _, _ -> })
    }

    @Test fun frProfileInvalid() = shoot("firstrun", "profileinvalid") {
        FirstRunScreen(FirstRunState(FirstRunStep.PROFILE, true, 8, true, 90.5), {}, {}, { _, _, _ -> })
    }
}
