package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.screens.session.HeartRateCard
import io.github.srejitk.elio.ui.screens.session.HoldToEndStatic
import io.github.srejitk.elio.ui.screens.session.LiveSessionSamples
import io.github.srejitk.elio.ui.screens.session.PointsRibbonCard
import io.github.srejitk.elio.ui.screens.session.SessionHero
import io.github.srejitk.elio.ui.state.LiveMode
import io.github.srejitk.elio.ui.state.LiveSessionState
import io.github.srejitk.elio.ui.state.RibbonSlice
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SessionCardsShotTest {
    private val bars = listOf(118, 121, 126, 131, 135, 139, 142, 145, 148, 152, 147, 143, 140, 138, 141, 144, 149, 155, 158, 151)
        .let { base -> List(60) { i -> base[i % base.size] + (i * 7 % 5) - 2 } }
    private val live: LiveSessionState = LiveSessionSamples.live.copy(
        bpm = 142, zone = 3, hrBars = bars, zoneBounds = listOf(125, 137, 150, 162), targetZones = 2..3,
        planPts = 280, spentPts = 82, easeOffPts = 238, leftPts = 198, guidance = "Right where you want to be.",
        ribbon = listOf(RibbonSlice(2, 14f), RibbonSlice(3, 40f), RibbonSlice(4, 12f), RibbonSlice(3, 16f)))
    private val lost = live.copy(mode = LiveMode.STRAP_LOST, bpm = null, zone = null, hrBars = bars.take(40))

    @Composable private fun Pad(content: @Composable () -> Unit) =
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }

    @Test fun hrZone3() = shoot("sessioncards", "hr-zone3", height = 360) { Pad { HeartRateCard(live, Activity.TABLE_TENNIS) } }

    @Test fun hrStrapLost() = shoot("sessioncards", "hr-strap-lost", height = 360) { Pad { HeartRateCard(lost, Activity.TABLE_TENNIS) } }

    @Test fun ribbonOnPlan() = shoot("sessioncards", "ribbon-on-plan", height = 240) { Pad { PointsRibbonCard(live, Activity.TABLE_TENNIS) } }

    @Test fun ribbonPastLine() = shoot("sessioncards", "ribbon-past-line", height = 240) {
        Pad { PointsRibbonCard(live.copy(spentPts = 252, leftPts = 28, ribbon = listOf(RibbonSlice(3, 120f), RibbonSlice(4, 100f), RibbonSlice(2, 32f))), Activity.TABLE_TENNIS) }
    }

    @Test fun heroCaution() = shoot("sessioncards", "hero-caution", height = 240) {
        SessionHero("Ease off", "Now", "", "Ease off now. You've reached today's line.", caution = true)
    }

    @Test fun heroNormal() = shoot("sessioncards", "hero-normal", height = 240) {
        SessionHero("Until you should ease off", "14", "min", "Right where you want to be.", caution = false)
    }

    @Test fun holdMid() = shoot("sessioncards", "hold-mid", height = 120) { Pad { HoldToEndStatic(0.5f, Modifier.fillMaxWidth()) } }

    @Test fun font130() = shoot("sessioncards", "font130", fontScale = 1.3f, height = 760) {
        Pad { SessionHero("Until you should ease off", "14", "min", "Right where you want to be.", false); HeartRateCard(live, Activity.TABLE_TENNIS); PointsRibbonCard(live, Activity.TABLE_TENNIS) }
    }
}
