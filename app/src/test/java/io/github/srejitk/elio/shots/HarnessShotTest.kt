package io.github.srejitk.elio.shots

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HarnessShotTest {
    @Test
    fun harnessDefault() = shoot("harness", "default") {
        Text("Elio harness", color = MaterialTheme.colorScheme.onSurface)
    }
}
