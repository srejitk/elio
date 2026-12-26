package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.srejitk.elio.ui.components.ElioNavBar
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NavBarShotTest {
    private fun bar(i: Int) = @androidx.compose.runtime.Composable {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { ElioNavBar(i, {}) }
    }

    @Test fun now() = shoot("navbar", "now", height = 200, content = bar(0))

    @Test fun trends() = shoot("navbar", "trends", height = 200, content = bar(1))

    @Test fun you() = shoot("navbar", "you", height = 200, content = bar(2))

    @Test fun font130() = shoot("navbar", "font130", fontScale = 1.3f, height = 200, content = bar(1))

    @Test fun labelsAndSelectedState() = runComposeUiTest {
        var picked = -1
        setContent { ElioTheme(false) { ElioNavBar(1, { picked = it }) } }
        onNodeWithTag("navTab_Now").assertIsNotSelected()
        onNodeWithTag("navTab_Trends").assertIsSelected()
        onNodeWithTag("navTab_You").assertIsNotSelected()
        for (l in listOf("Now", "Trends", "You")) onAllNodesWithText(l).assertCountEquals1()
        onNodeWithTag("navTab_You").performClick()
        assertEquals(2, picked)
    }

    @Test fun tabRole() = runComposeUiTest {
        setContent { ElioTheme(false) { ElioNavBar(0, {}) } }
        val role = onNodeWithTag("navTab_Now").fetchSemanticsNode().config[SemanticsProperties.Role]
        assertEquals(androidx.compose.ui.semantics.Role.Tab, role)
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals1() = assertCountEquals(1)
