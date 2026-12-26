package io.github.srejitk.elio.shots

import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.WindowKind
import io.github.srejitk.elio.ui.screens.today.SceneAsk
import io.github.srejitk.elio.ui.screens.today.SceneDone
import io.github.srejitk.elio.ui.screens.today.TodayScene
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.state.WindowUi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TodaySceneShotTest {
    // x = (hour - 6) / 18 over the 06..24 waking span the strip declares; the design curve (hour, 0..1):
    private val pts = listOf(6f to .16f, 7.5f to .36f, 9f to .78f, 10.3f to .95f, 11.5f to .86f, 13f to .68f, 14.5f to .6f,
        16.25f to .44f, 17.6f to .36f, 19f to .46f, 20.5f to .72f, 21.7f to .74f, 23f to .52f, 25f to .22f, 26.4f to .1f, 27f to .05f)

    private fun curve() = (0..126).map { i ->
        val h = 6f + i * 0.1667f
        val k = pts.indexOfLast { it.first <= h }.coerceAtMost(pts.size - 2)
        val (h0, v0) = pts[k]; val (h1, v1) = pts[k + 1]
        (h - 6f) / 18f to v0 + (v1 - v0) * ((h - h0) / (h1 - h0)).coerceIn(0f, 1f)
    }

    private fun wins() = listOf(
        Triple("Warm-up", 6f, 9f), Triple("Sharp", 9f, 11.5f), Triple("Steady", 11.5f, 16.25f),
        Triple("Dip", 16.25f, 20f), Triple("Second wind", 20f, 25f),
    ).map { (n, a, b) -> WindowUi(WindowKind.SHARP, n, (a - 6f) / 18f, (b - 6f) / 18f) }

    private fun strip(nowH: Float) = EnergyStripUi(
        title = "Energy", curve = curve(), nowX = (nowH - 6f) / 18f, windows = wins(), coffeeXs = emptyList(),
        lastCallX = (19.92f - 6f) / 18f, bedX = (26.42f - 6f) / 18f, footer = "",
    )

    private val walk = SceneAsk(Activity.WALK, 8.667f, "Walk", "08:40 · 20 min")
    private val tt = SceneAsk(Activity.TABLE_TENNIS, 20f, "Table tennis", "20:00 · 25 min")
    private val wind = SceneAsk(null, 25f, "Wind down", "from 01:00")

    @Test fun s0750() = shoot("todayscene", "0750", height = 310) { TodayScene(strip(7.833f), {}, walk) }

    @Test fun s1625() = shoot("todayscene", "1625", height = 310) { TodayScene(strip(16.417f), {}, tt) }

    @Test fun s1830() = shoot("todayscene", "1830", height = 310) {
        TodayScene(strip(18.5f), {}, tt.copy(line2 = "20:00 · 13 min"), SceneDone(16.8f, "12 min done"))
    }

    @Test fun s2140() = shoot("todayscene", "2140", height = 310) {
        TodayScene(strip(21.667f), {}, wind, SceneDone(20.2f, "Table tennis · done"))
    }

    @Test fun s2210() = shoot("todayscene", "2210", height = 310) {
        TodayScene(strip(22.167f), {}, wind, SceneDone(20.2f, "Table tennis · done"))
    }
}
