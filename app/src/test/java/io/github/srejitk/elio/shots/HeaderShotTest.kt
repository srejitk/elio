package io.github.srejitk.elio.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HeaderShotTest {
    @Test fun backDetail() = shoot("header", "back-detail", height = 120) { ElioHeader("Your week", HeaderLead.BACK, {}, detail = "Mon 8 to Sun 14 Dec") }

    @Test fun close() = shoot("header", "close", height = 120) { ElioHeader("Details", HeaderLead.CLOSE, {}) }

    @Test fun downTrailing() = shoot("header", "down-trailing", height = 120) {
        ElioHeader("Session", HeaderLead.DOWN, {}, detail = "Focus") { StrapOn() }
    }

    @Test fun longTitle() = shoot("header", "long-title", height = 120) {
        ElioHeader("A very long title that must stay on one line and truncate with an ellipsis", HeaderLead.BACK, {}, detail = "And a very long detail line that also truncates") { IconButton({}, Modifier.size(48.dp)) { Icon(Icons.Filled.Share, "Share", Modifier.size(24.dp)) } }
    }

    @Test fun font130() = shoot("header", "font130", fontScale = 1.3f, height = 120) { ElioHeader("Your week", HeaderLead.BACK, {}, detail = "Mon 8 to Sun 14 Dec") }
}

@androidx.compose.runtime.Composable
private fun StrapOn() {
    val c = ElioTheme.colors
    Row(Modifier.background(c.okTint, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(c.okInk, CircleShape))
        Text("Strap on", style = EbType.chip, color = c.okInk, modifier = Modifier.padding(start = 6.dp))
    }
}
