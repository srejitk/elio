package io.github.srejitk.elio.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * Records design/compose-shots/<page>-light-<state>.png and <page>-dark-<state>.png, 390dp wide at 2x (780 px).
 * The calling test class must carry
 *   @RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34])
 * File names are page + theme + state only, so each screen task owns a unique `page`.
 */
@OptIn(ExperimentalTestApi::class)
fun shoot(page: String, state: String, fontScale: Float = 1f, height: Int = 844, content: @Composable () -> Unit) =
    shootAfter(page, state, fontScale, height, {}, content)

/** [shoot] with [after] run on the composed UI before the capture (a click that opens a state). */
@ExperimentalTestApi
fun shootAfter(page: String, state: String, fontScale: Float, height: Int, after: ComposeUiTest.() -> Unit, content: @Composable () -> Unit) {
    RuntimeEnvironment.setQualifiers("w390dp-h${height}dp-xhdpi")
    val dir = File(System.getProperty("elio.shotsDir") ?: "design/compose-shots").apply { mkdirs() }
    for (dark in listOf(false, true)) {
        val file = File(dir, "$page-${if (dark) "dark" else "light"}-$state.png")
        runComposeUiTest {
            setContent {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                    ElioTheme(dark = dark) {
                        Box(Modifier.fillMaxWidth().height(height.dp).background(MaterialTheme.colorScheme.background)) {
                            content()
                        }
                    }
                }
            }
            after()
            assertControlsNamed()
            onRoot().captureRoboImage(file.path)
        }
    }
}

/** Everything that can be tapped says what it is, so TalkBack never reads a bare "button". Checked on every scene that is shot. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertControlsNamed() {
    fun name(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.isNotBlank() } ||
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.isNotBlank() } ||
        n.config.getOrNull(SemanticsProperties.EditableText) != null ||
        n.config.getOrNull(SemanticsActions.OnClick)?.label?.isNotBlank() == true ||
        n.children.any(::name)
    val unnamed = onAllNodes(hasClickAction()).fetchSemanticsNodes().filterNot(::name)
    assertTrue("Controls with no name: ${unnamed.map { "${it.boundsInRoot} ${it.config}" }}", unnamed.isEmpty())
}
