package io.github.srejitk.elio.shots

import androidx.compose.material3.Text
import io.github.srejitk.elio.ui.components.TabHeader
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TabHeaderShotTest {
    private val titles = listOf("Today", "Week", "Body")

    @Test fun today() = shoot("tabheader", "today", height = 200) {
        TabHeader(titles, { 0f }, {}) { Text("Thursday, 7 November") }
    }

    @Test fun mid() = shoot("tabheader", "mid", height = 200) {
        TabHeader(titles, { 0.5f }, {}) { Text("Thursday, 7 November") }
    }
}
