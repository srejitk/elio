package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.ElioSnackbar
import io.github.srejitk.elio.ui.components.UndoSnackbar
import io.github.srejitk.elio.ui.components.undoLabel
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
class SnackbarShotTest {
    @Test fun undoLabelUsesMiddleDot() {
        assertEquals("Undo · 5", undoLabel(5))
        assertEquals("Undo · 0", undoLabel(-2))
    }

    @Test fun undoShowsLabelAndFires() = runComposeUiTest {
        var hit = 0
        setContent { ElioTheme(dark = false) { UndoSnackbar("Saved to Health Connect.", 5, { hit++ }) } }
        onNodeWithText("Undo · 5").performClick()
        assertEquals(1, hit)
    }

    @Test fun undo5() = shoot("snackbar", "undo-5") { Bottom { UndoSnackbar("Saved to Health Connect.", 5, {}) } }

    @Test fun plain() = shoot("snackbar", "plain") { Bottom { ElioSnackbar("Saved on this phone.", null, {}) } }

    @Test fun longText() = shoot("snackbar", "long-text") {
        Bottom { UndoSnackbar("Saved to Health Connect, and your table tennis session counts toward tonight's points.", 3, {}) }
    }

    @Test fun font130() = shoot("snackbar", "font130", fontScale = 1.3f) { Bottom { UndoSnackbar("Saved to Health Connect.", 5, {}) } }
}

@androidx.compose.runtime.Composable
private fun Bottom(content: @androidx.compose.runtime.Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(bottom = 92.dp), contentAlignment = Alignment.BottomCenter) { content() }
}
