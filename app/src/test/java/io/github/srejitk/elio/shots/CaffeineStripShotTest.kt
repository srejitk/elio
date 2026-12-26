package io.github.srejitk.elio.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.screens.energy.CaffeineStrip
import io.github.srejitk.elio.ui.screens.energy.CoffeeForecast
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CaffeineStripShotTest {
    private val empty = CoffeeForecast(
        emptyList(), safeMg = 40f, startHour = 14f + 10f / 60f, bedHour = 23.5f, bedLabel = "23:30",
    )
    private val oneDose = empty.copy(doses = listOf(8.5f to 95))

    @Composable
    private fun Board(forecast: CoffeeForecast, nowHour: Float, pending: Pair<Float, Int>?) {
        Box(
            Modifier.fillMaxWidth().background(ElioTheme.colors.card)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            CaffeineStrip(forecast, nowHour, pending)
        }
    }

    @Test fun emptyDay() = shoot("caffeine-strip", "empty-day") {
        Board(empty, 14f + 10f / 60f, null)
    }

    @Test fun oneDose() = shoot("caffeine-strip", "one-dose") {
        Board(oneDose, 14f + 10f / 60f, null)
    }

    @Test fun lateDoseOverLine() = shoot("caffeine-strip", "late-dose") {
        Board(oneDose, 17.5f, 17.5f to 95)
    }

    @Test fun large() = shoot("caffeine-strip", "large", fontScale = 1.3f) {
        Board(oneDose, 14f + 10f / 60f, null)
    }
}
