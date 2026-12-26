package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeaderTest {
    @Test fun leadDescriptions() = runComposeUiTest {
        val lead = androidx.compose.runtime.mutableStateOf(HeaderLead.BACK)
        var clicks = 0
        setContent { ElioTheme(false) { ElioHeader("T", lead.value, { clicks++ }) } }
        for ((l, d) in listOf(HeaderLead.BACK to "Back", HeaderLead.CLOSE to "Close", HeaderLead.DOWN to "Minimise")) {
            lead.value = l; waitForIdle()
            onNodeWithContentDescription(d).assertIsDisplayed().performClick()
        }
        assertEquals(3, clicks)
    }

    @Test fun longTitleEllipsis() = runComposeUiTest {
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi")
        val trailing: @androidx.compose.runtime.Composable RowScope.() -> Unit = { Box(Modifier.size(48.dp).testTag("trail")) }
        setContent { ElioTheme(false) { Box(Modifier.width(390.dp)) { ElioHeader("W".repeat(60), HeaderLead.BACK, {}, detail = "d".repeat(60), trailing = trailing) } } }
        onNodeWithTag("trail").assertIsDisplayed()
        val b = onNodeWithTag("trail").getUnclippedBoundsInRoot()
        assertTrue(b.right <= 390.dp)
        val t = onNodeWithText("W".repeat(60)).getUnclippedBoundsInRoot()
        assertTrue("one line $t", t.bottom - t.top <= 24.dp)
    }
}
