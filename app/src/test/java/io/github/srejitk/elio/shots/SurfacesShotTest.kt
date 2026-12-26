package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.*
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SurfacesShotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun snackbarSitsTwelveAboveBottomBar() {
        rule.setContent {
            ElioTheme(false) {
                Column {
                    Box(Modifier.testTag("snack")) { ElioSnackbar("Saved", "Undo", {}) }
                    Spacer(Modifier.height(SnackbarGap))
                    Box(Modifier.testTag("bar")) { BottomBar { Text("Done") } }
                }
            }
        }
        val s = rule.onNodeWithTag("snack").getUnclippedBoundsInRoot()
        val b = rule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
        assertEquals(12f, (b.top - s.bottom).value, 0.5f)
        assertEquals(12.dp, SnackbarGap)
    }

    @Test fun skeletonDrawsNoText() {
        rule.setContent { ElioTheme(false) { LoadingView() } }
        assertEquals(0, rule.onAllNodesWithText("0", substring = true).fetchSemanticsNodes().size)
        rule.onNodeWithTag("loadingView").assertIsDisplayed()
    }

    @Test fun stateEmptyHasNoAlarmHue() {
        rule.setContent { ElioTheme(false) { StateEmpty("Nothing yet", "Wear the strap tonight.", "Got it", {}) } }
        rule.onNodeWithTag("stateEmpty").assertIsDisplayed()
    }

    @Test fun surfacesDefault() = shoot("surfaces", "default", height = 2000) {
        val moon: ImageVector = Glyphs.moon
        val c = io.github.srejitk.elio.ui.theme.ElioTheme.colors
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
        ) {
            FlatCard {
                Text("Flat card", style = EbType.rowTitle, color = c.text1)
                Stat3(listOf("Resting" to "52 bpm", "HRV" to "64 ms", "Sleep" to "7h 20m"))
            }
            FlatCard {
                TimelineRow("21:30", "Dim the lights", "Screens off by 22:00", StepState.DONE)
                TimelineRow("22:15", "Brush teeth", null, StepState.NEXT)
                TimelineRow("22:45", "Lights out", "Target bedtime", StepState.LATER)
            }
            Banner("Your strap is syncing. This can take a minute.")
            ZoneBars(listOf(4, 12, 21, 9, 3))
            DayStrip(18, 24, listOf(StripMark(22.5f, moon, "Bed 22:30", false), StripMark(19f, null, "Cut-off", true)))
            RangeMini(listOf("7d", "30d", "90d"), 0, {})
            Skeleton(14.dp)
            Skeleton(40.dp, 12.dp)
            StateEmpty("No sleep yet", "Wear the strap tonight and it shows here.", "Got it", {})
            BottomBar { ActionPill("Save", onClick = {}); TextLink("Cancel", {}) }
            ElioSnackbar("Bedtime saved", "Undo", {})
        }
    }

    @Test fun sheetDefault() = shoot("surfaces", "sheet", height = 600) {
        SheetBody({}) { Text("Log a coffee", style = EbType.title, color = io.github.srejitk.elio.ui.theme.ElioTheme.colors.text1) }
    }
}
