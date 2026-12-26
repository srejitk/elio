package io.github.srejitk.elio.shots

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.LocalSceneFrame
import io.github.srejitk.elio.ui.components.Scene
import io.github.srejitk.elio.ui.components.SceneCallout
import io.github.srejitk.elio.ui.components.SceneFrame
import io.github.srejitk.elio.ui.components.SceneSkeleton
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SceneShotTest {
    @Test
    fun sceneDefault() = shoot("scene", "default", height = 300) {
        val c = ElioTheme.colors
        Scene(height = 240.dp) {
            SceneCallout("Bed by 02:25", "tonight", c.sleep, Modifier.align(Alignment.TopStart).padding(16.dp))
            Image(
                Glyphs.moon, null, Modifier.align(Alignment.Center).size(24.dp),
                colorFilter = ColorFilter.tint(c.sleep.ink),
            )
        }
    }

    @Test
    fun sceneSkeleton() = shoot("scene", "skeleton", height = 300) {
        Box { SceneSkeleton(240.dp) }
    }

    @Test
    fun sceneFaded() = shoot("scene", "faded", height = 300) {
        CompositionLocalProvider(LocalSceneFrame provides SceneFrame(fadeBottom = true)) {
            Scene(height = 240.dp) {
                Image(
                    Glyphs.moon, null, Modifier.align(Alignment.Center).size(24.dp),
                    colorFilter = ColorFilter.tint(ElioTheme.colors.sleep.ink),
                )
            }
        }
    }

    @Test
    fun sceneTabTop() = shoot("scene", "tabtop", height = 300) {
        androidx.compose.foundation.layout.Column {
            Box(
                Modifier.fillMaxWidth().height(60.dp)
                    .background(ElioTheme.colors.scene.top),
            )
            CompositionLocalProvider(LocalSceneFrame provides SceneFrame(fadeBottom = true)) {
                Scene(height = 200.dp) {}
            }
        }
    }

    @Test
    fun sceneHalfRevealed() = shoot("scene", "half-revealed", height = 300) {
        CompositionLocalProvider(LocalSceneFrame provides SceneFrame(reveal = { 0.5f })) {
            Scene(height = 240.dp) {
                SceneCallout("Bed by 02:25", "tonight", ElioTheme.colors.sleep, Modifier.align(Alignment.Center))
            }
        }
    }
}
