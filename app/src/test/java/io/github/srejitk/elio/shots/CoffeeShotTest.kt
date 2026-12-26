package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.ui.components.SheetBody
import io.github.srejitk.elio.ui.screens.energy.CoffeeForecast
import io.github.srejitk.elio.ui.screens.energy.LogCoffeeContent
import io.github.srejitk.elio.ui.screens.settings.SleepGoalDialog
import io.github.srejitk.elio.ui.state.CoffeePreset
import io.github.srejitk.elio.ui.state.LogCoffeeState
import io.github.srejitk.elio.ui.state.LoggedDoseUi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CoffeeShotTest {
    private val presets = listOf(
        CoffeePreset("Espresso", 65), CoffeePreset("Coffee", 95),
        CoffeePreset("Filter", 110), CoffeePreset("Energy drink", 80),
    )
    private val dayStartMs = Instant.parse("2026-12-14T00:00:00Z").toEpochMilli()
    private val at1410 = Instant.parse("2026-12-14T14:10:00Z")
    private val at1730 = Instant.parse("2026-12-14T17:30:00Z")
    private val dose0830 = LoggedDoseUi(Instant.parse("2026-12-14T08:30:00Z").toEpochMilli(), 95, "08:30", "Coffee")

    private fun state(min: Int = 14 * 60 + 10) = LogCoffeeState(presets, "", "", min, dayStartMs, ZoneOffset.UTC)
    private val emptyForecast = CoffeeForecast(
        emptyList(), safeMg = 40f, startHour = 14f + 10f / 60f, bedHour = 23.5f, bedLabel = "23:30",
    )
    private val morningForecast = emptyForecast.copy(doses = listOf(8.5f to 95))

    @Composable
    private fun Sheet(s: LogCoffeeState, f: CoffeeForecast?, doses: List<LoggedDoseUi> = emptyList(), nowAt: Instant = at1410) {
        Box(Modifier.fillMaxSize()) {
            SheetBody({}) {
                LogCoffeeContent(s, { _, _ -> }, { nowAt }, f, {}, doses = doses)
            }
        }
    }

    @Test fun defaultState() = shoot("coffee", "default") { Sheet(state(), emptyForecast) }

    @Test fun lateState() = shoot("coffee", "late") {
        Sheet(state(17 * 60 + 30), morningForecast.copy(startHour = 17.5f), listOf(dose0830), at1730)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun editingState() = shootAfter("coffee", "editing", 1f, 844, {
        onNodeWithText("08:30 \u00b7 Coffee 95").performClick()
    }) { Sheet(state(), morningForecast, listOf(dose0830)) }

    @Test fun defaultLarge() = shoot("coffee", "default-large", fontScale = 1.3f) { Sheet(state(), emptyForecast) }

    @Test fun lateLarge() = shoot("coffee", "late-large", fontScale = 1.3f) {
        Sheet(state(17 * 60 + 30), morningForecast.copy(startHour = 17.5f), listOf(dose0830), at1730)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun editingLarge() = shootAfter("coffee", "editing-large", 1.3f, 844, {
        onNodeWithText("08:30 \u00b7 Coffee 95").performClick()
    }) { Sheet(state(), morningForecast, listOf(dose0830)) }

    @Test fun goalDialogSet() = shoot("goal-dialog", "set") {
        SleepGoalDialog(LocalTime.of(23, 30), LocalTime.of(7, 30), { _, _ -> }, {}, {})
    }

    @Test fun goalDialogEmpty() = shoot("goal-dialog", "empty") { SleepGoalDialog(null, null, { _, _ -> }, {}, {}) }
}
