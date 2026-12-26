package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.srejitk.elio.ui.screens.winddown.WindDownSamples
import io.github.srejitk.elio.ui.screens.winddown.WindDownScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
@OptIn(ExperimentalTestApi::class)
class WindDownShotTest {
    @Test fun before2245() = shoot("winddown", "before-2245", height = 851) {
        WindDownScreen(WindDownSamples.state, onStart = {}, onBack = {})
    }

    @Test fun bedIn40() = shoot("winddown", "bed-in-40", height = 851) {
        WindDownScreen(WindDownSamples.bedIn40, onStart = {}, onBack = {})
    }

    @Test fun pastBed() = shoot("winddown", "past-bed", height = 851) {
        WindDownScreen(WindDownSamples.pastBed, onStart = {}, onBack = {})
    }

    @Test fun highCaffeine() = shoot("winddown", "checks-high-caffeine", height = 851) {
        WindDownScreen(WindDownSamples.highCaffeine, onStart = {}, onBack = {})
    }

    @Test fun goodnight() = shootAfter("winddown", "goodnight", 1f, 851, { onNodeWithTag("inBed").performClick() }) {
        WindDownScreen(WindDownSamples.bedIn40, onStart = {}, onBack = {})
    }

    @Test fun font130() = shoot("winddown", "font130", fontScale = 1.3f, height = 851) {
        WindDownScreen(WindDownSamples.highCaffeine, onStart = {}, onBack = {})
    }

    @Test fun goalBeforeWindDown() = shoot("winddown", "goal", height = 851) {
        WindDownScreen(WindDownSamples.state, onStart = {}, onBack = {})
    }

    @Test fun goalActive() = shoot("winddown", "goal-active", height = 851) {
        WindDownScreen(WindDownSamples.active, onStart = {}, onBack = {})
    }

    @Test fun noGoalCard() = shoot("winddown", "no-goal", height = 851) {
        WindDownScreen(WindDownSamples.noGoal, onStart = {}, onBack = {})
    }

    @Test fun needLine() = shoot("winddown", "need-line", height = 851) {
        WindDownScreen(WindDownSamples.short, onStart = {}, onBack = {})
    }

    @Test fun noGoalCardLargestFont() = shoot("winddown", "no-goal-2x", fontScale = 2f, height = 851) {
        WindDownScreen(WindDownSamples.noGoal.copy(needLine = WindDownSamples.short.needLine), onStart = {}, onBack = {})
    }

    @Test fun goalLargestFont() = shoot("winddown", "goal-2x", fontScale = 2f, height = 851) {
        WindDownScreen(WindDownSamples.short, onStart = {}, onBack = {})
    }

    @Test fun deviceCase() = shoot("winddown", "device", height = 851) {
        WindDownScreen(WindDownSamples.device, onStart = {}, onBack = {})
    }

    @Test fun deviceCaseLargestFont() = shoot("winddown", "device-2x", fontScale = 2f, height = 851) {
        WindDownScreen(WindDownSamples.device, onStart = {}, onBack = {})
    }
}
