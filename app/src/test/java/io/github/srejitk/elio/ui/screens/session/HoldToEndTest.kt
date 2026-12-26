package io.github.srejitk.elio.ui.screens.session

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.down
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.up
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HoldToEndTest {
    @Test fun accessibilityClickEnds() = runComposeUiTest {
        var ended = 0
        setContent { ElioTheme(dark = false) { HoldToEndButton(onEnd = { ended++ }) } }
        onNodeWithContentDescription("Hold to end session").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, ended)
    }

    @Test fun earlyReleaseDoesNotEnd() = runComposeUiTest {
        var ended = 0
        setContent { ElioTheme(dark = false) { HoldToEndButton(onEnd = { ended++ }) } }
        mainClock.autoAdvance = false
        val n = onNodeWithContentDescription("Hold to end session")
        n.performTouchInput { down(center) }
        mainClock.advanceTimeBy(400)
        n.performTouchInput { up() }
        mainClock.advanceTimeBy(2000)
        assertEquals(0, ended)
    }

    @Test fun fullHoldEnds() = runComposeUiTest {
        var ended = 0
        setContent { ElioTheme(dark = false) { HoldToEndButton(onEnd = { ended++ }) } }
        mainClock.autoAdvance = false
        val n = onNodeWithContentDescription("Hold to end session")
        n.performTouchInput { down(center) }
        mainClock.advanceTimeBy(1000)
        n.performTouchInput { up() }
        assertEquals(1, ended)
    }
}
