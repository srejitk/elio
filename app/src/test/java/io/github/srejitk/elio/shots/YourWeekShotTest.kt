package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.ui.screens.yourweek.YourWeekSamples
import io.github.srejitk.elio.ui.screens.yourweek.YourWeekScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class YourWeekShotTest {
    @Test fun short() = shoot("yourweek", "short", height = 1500) { YourWeekScreen(YourWeekSamples.short, {}, {}, {}, {}) }

    @Test fun good() = shoot("yourweek", "good", height = 1500) { YourWeekScreen(YourWeekSamples.good, {}, {}, {}, {}) }

    @Test fun twoNights() = shoot("yourweek", "two-nights", height = 1500) { YourWeekScreen(YourWeekSamples.twoNights, {}, {}, {}, {}) }

    @Test fun focusSet() = shoot("yourweek", "focus-set", height = 1500) { YourWeekScreen(YourWeekSamples.short, {}, {}, {}, {}, focusSet = true) }

    @Test fun numbersOpen() = shootAfter("yourweek", "numbers-open", 1f, 1750, { onNodeWithText("The numbers behind it").performClick() }) {
        YourWeekScreen(YourWeekSamples.short, {}, {}, {}, {})
    }

    @Test fun font130() = shoot("yourweek", "font130", fontScale = 1.3f, height = 1900) { YourWeekScreen(YourWeekSamples.short, {}, {}, {}, {}) }
}
