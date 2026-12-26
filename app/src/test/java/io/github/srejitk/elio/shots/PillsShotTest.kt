package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.ChipRow
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PillsShotTest {
    private val sleepChips = listOf("Sleep", "HRV", "Resting HR", "Steps", "Caffeine", "Mood")

    @Composable private fun Board(
        label: String = "Start run", tall: Boolean = false, enabled: Boolean = true,
        selected: Int = 0, accent: androidx.compose.ui.graphics.Color? = null, chips: List<String> = sleepChips,
    ) {
        Column(Modifier.padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) { ActionPill(label, null, {}, tall = tall, enabled = enabled, activity = Activity.RUN) }
            ChipRow(chips, selected, {}, accent = accent)
        }
    }

    @Test fun action() = shoot("pills", "action") { Board() }

    @Test fun actionTall() = shoot("pills", "action-tall") { Board(tall = true) }

    @Test fun actionDisabled() = shoot("pills", "action-disabled") { Board(enabled = false) }

    @Test fun chipsSleepSelected() = shoot("pills", "chips-sleep-selected") { Board(selected = 0) }

    @Test fun chipsHrvAccent() = shoot("pills", "chips-hrv-accent") {
        Board(selected = 1, accent = ElioTheme.colors.sleep.fill)
    }

    @Test fun longLabel() = shoot("pills", "long-label") {
        Board(label = "Start a long evening run with the club", selected = 2, chips = listOf("A very long chip label", "Another quite long one", "Third"))
    }

    @Test fun font130() = shoot("pills", "font130", fontScale = 1.3f) { Board(label = "Start run", selected = 4, tall = true) }

    @OptIn(ExperimentalTestApi::class)
    @Test fun pillHeights() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                ElioTheme(false) {
                    Column(Modifier.width(300.dp)) {
                        ActionPill("Normal", null, {})
                        ActionPill("Tall", null, {}, tall = true)
                    }
                }
            }
        }
        assertEquals(56f, onNodeWithText("Normal").fetchSemanticsNode().boundsInRoot.height, 1f)
        assertEquals(60f, onNodeWithText("Tall").fetchSemanticsNode().boundsInRoot.height, 1f)
    }
}
