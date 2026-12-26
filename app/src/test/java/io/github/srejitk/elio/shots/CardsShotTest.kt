package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.components.Eyebrow
import io.github.srejitk.elio.ui.components.HeroCard
import io.github.srejitk.elio.ui.components.StatTile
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
class CardsShotTest {
    @androidx.compose.runtime.Composable
    private fun hero(tint: androidx.compose.ui.graphics.Color?, title: String) = Column(Modifier.padding(20.dp)) {
        HeroCard(tint = tint) { Text(title, style = EbType.heroHeadline, color = ElioTheme.colors.text1) }
    }

    @Test fun heroSleep() = shoot("cards", "hero-sleep", height = 200) { hero(ElioTheme.colors.sleep.tint, "7h 12") }

    @Test fun heroRecovery() = shoot("cards", "hero-recovery", height = 200) { hero(null, "Recovered") }

    @Test fun heroEnergy() = shoot("cards", "hero-energy", height = 200) { hero(ElioTheme.colors.run.tint, "840 pts left") }

    @androidx.compose.runtime.Composable
    private fun stats() = Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile("Duration", "45:00", null)
        Tile("Average", "143", "bpm")
        Tile("Peak", "158", "bpm")
    }

    @androidx.compose.runtime.Composable
    private fun RowScope.Tile(l: String, v: String, u: String?) = StatTile(l, v, Modifier.weight(1f), u)

    @Test fun statRow() = shoot("cards", "stat-row", height = 160) { stats() }

    // statTileLong: value and unit fit at 1.3x
    @Test fun font130() = shoot("cards", "font130", fontScale = 1.3f, height = 200) { stats() }

    @Test fun eyebrowDot() = shoot("cards", "eyebrow-dot", height = 120) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Eyebrow("Sleep", ElioTheme.colors.sleep.ink, dot = true)
            Eyebrow("Recovery", ElioTheme.colors.text2)
        }
    }
}
