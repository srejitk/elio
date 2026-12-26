package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.*
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ControlsShotTest {
    // Native graphics gives real glyph widths (the legacy mode measures 1px per char, so nothing would ever wrap).
    @OptIn(ExperimentalTestApi::class)
    @Test fun listrow_wraps_at_130() = runComposeUiTest {
        val long = "Every night at 22:45 with a very long value"
        setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 1.3f)) {
                ElioTheme(false) { Column(Modifier.width(350.dp)) { ListRow("Bedtime", value = long, chevron = true) } }
            }
        }
        val l = onNodeWithText("Bedtime").fetchSemanticsNode().boundsInRoot
        val v = onNodeWithText(long).fetchSemanticsNode().boundsInRoot
        assertTrue("value under label", v.top >= l.bottom - 1f)
        assertEquals(l.left, v.left, 1f)
        assertTrue("not ellipsised", v.height > 0)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun listrow_inline_when_fits() = runComposeUiTest {
        setContent { ElioTheme(false) { Column(Modifier.width(350.dp)) { ListRow("Bedtime", value = "22:45") } } }
        val l = onNodeWithText("Bedtime").fetchSemanticsNode().boundsInRoot
        val v = onNodeWithText("22:45").fetchSemanticsNode().boundsInRoot
        assertTrue(v.left > l.right)
    }

    @Test fun controlsDefault() = shoot("controls", "default", height = 1900) { Sheet() }

    @Test fun controlsLarge() = shoot("controls", "large", fontScale = 1.3f, height = 2300) { Sheet() }
}

@Composable
private fun Sheet() {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SubHeader("Bedtime window", {}, trailing = { TextLink("Reset", {}) })
        ActionPill("Start run", null, {})
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SecondaryPill("End", null, {}); SmallPill("Open Zepp", {}); OutlinePillSmall("Skip", {}) }
        TextLink("Not now", {})
        ListCard("Sleep") {
            ListRow("Bedtime", sub = "Target", value = "22:45", chevron = true, onClick = {})
            ListRow("Wake alarm", value = "Weekdays at 06:30, weekends flexible", chevron = true, onClick = {})
            SwitchRow("Wind-down reminder", true, {})
            SwitchRow("Quiet hours", false, {})
            StepperRow("Caffeine cutoff", "8 h", {}, {})
        }
        SegChoice(listOf("Week", "Month", "Year"), 0, {})
        ListCard {
            RadioRow("Zepp", "Reads from Health Connect", true, {})
            RadioRow("Manual", null, false, {})
        }
        Field("Resting HR", "52", "bpm", null, {})
        Field("Weight", "abc", "kg", "Enter a number", {})
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Tag("Linked", TagKind.Default); Tag("Needed", TagKind.Needed); Tag("Optional", TagKind.Optional) }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Swatch("Light", c.stages.light); Swatch("Deep", c.stages.deep); Swatch("REM", c.stages.rem) }
    }
}
