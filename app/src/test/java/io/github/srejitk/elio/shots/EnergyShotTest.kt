package io.github.srejitk.elio.shots

import androidx.compose.runtime.Composable
import io.github.srejitk.elio.engine.WindowKind
import io.github.srejitk.elio.ui.screens.energy.EnergyDesign
import io.github.srejitk.elio.ui.screens.energy.EnergyScreen
import io.github.srejitk.elio.ui.state.EnergyState
import io.github.srejitk.elio.ui.state.WindowUi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class EnergyShotTest {
    @Composable private fun screen(key: String, s: EnergyState, ghost: Boolean = false, snack: String? = null) {
        val (h, sub) = EnergyDesign.headlines.getValue(key)
        EnergyScreen(s, {}, {}, {}, {}, {}, headline = h, headSub = sub, ghost = if (ghost) EnergyDesign.ghost else emptyList(), safeMg = EnergyDesign.safe, snackbar = snack)
    }

    @Test fun energyDefault() = shoot("energy", "default", height = 1083) { screen("default", EnergyDesign.default, ghost = true) }

    @Test fun energyLastcallpassed() = shoot("energy", "lastcallpassed", height = 1083) { screen("lastcallpassed", EnergyDesign.lastCallPassed) }

    @Test fun energyLogged() = shoot("energy", "logged", height = 1083) { screen("logged", EnergyDesign.logged, snack = "Flat white logged · 16:25") }

    @Test fun energyLabelsCrowded() = shoot("energy", "labels-crowded", height = 1083) {
        val wins = listOf(
            WindowUi(WindowKind.DIP, "Dip", .44f, .50f),
            WindowUi(WindowKind.SHARP, "Sharp", .48f, .54f),
            WindowUi(WindowKind.SECOND_WIND, "Second wind", .53f, .62f),
            WindowUi(WindowKind.WIND_DOWN, "Wind-down", .60f, .68f),
        )
        val crowded = EnergyDesign.default.copy(strip = EnergyDesign.default.strip.copy(windows = wins))
        screen("default", crowded)
    }
}
