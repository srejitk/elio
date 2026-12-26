package io.github.srejitk.elio.shots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.screens.after.HeartTraceCard
import io.github.srejitk.elio.ui.screens.after.MeaningCard
import io.github.srejitk.elio.ui.screens.after.ResultHero
import io.github.srejitk.elio.ui.screens.after.TodayWithSessionCard
import io.github.srejitk.elio.ui.state.AfterOutcome
import io.github.srejitk.elio.ui.state.AfterState
import io.github.srejitk.elio.ui.state.MeaningIcon
import io.github.srejitk.elio.ui.state.MeaningRowUi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.exp
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AfterCardsShotTest {
    /** 45 min every 20 s: warm-up, rallies, a 40 s strap gap at 14:20, an easy finish (the board's trace). */
    private val samples: List<Int?> = (0 until 135).map { i ->
        val tmin = i / 3.0
        val warm = minOf(1.0, tmin / 4)
        val rally = sin(i / 3.1) * 9 + sin(i / 1.3) * 4
        val cool = if (tmin > 42) (tmin - 42) * 7 else 0.0
        if (i in 42..43) null else (102 + warm * 44 + rally * warm - cool).toInt()
    }
    private val zones = listOf(0 until 125, 125 until 137, 137 until 150, 150 until 162, 162..230)
    private val zoneSecs: List<Int> = IntArray(5).also { a -> samples.forEach { b -> if (b != null) a[zones.indexOfFirst { b in it }.let { z -> if (z < 0) (if (b < 125) 0 else 4) else z }] += 20 } }.toList()

    private val meaning = listOf(
        MeaningRowUi("Tonight", "A hard effort this close to bed can keep your heart rate up. Cool down, and skip caffeine now.", MeaningIcon.HEART),
        MeaningRowUi("Tonight", "Wind-down at 22:45. Lights out at 23:30 gives you 7h 20 before your 06:50 alarm.", MeaningIcon.MOON),
        MeaningRowUi("Tomorrow", "You did a lot today, so keep tomorrow easy.", MeaningIcon.SUN),
    )

    private val onPlan = AfterState(
        Activity.TABLE_TENNIS, "On plan. Easy tomorrow.", 264, "of 280 pts, 36 left today", zoneSecs.map { it / 60 }, 158,
        "45 min", emptyList(), durationMin = 45, avgBpm = 141, zoneSecs = zoneSecs, durationSec = 45 * 60, startLabel = "20:00", endLabel = "20:45",
        zoneBpm = zones, traceBpm = samples, gapLabel = "Strap gap · 40 s", earlierPts = 313, budgetPts = 900, meaning = meaning,
        zoneRanges = listOf("under 125", "125–136", "137–149", "150–161", "162 and up"),
        outcome = AfterOutcome.ON_PLAN,
        cost = io.github.srejitk.elio.ui.state.SessionCost(900, 313, emptyList(), "${zoneSecs.drop(2).sum() / 60} min in zones 3–5 counts as a real effort. 323 pts left today."),
    )
    private val over = onPlan.copy(title = "46 past the plan. Easy evening.", spentPts = 326, outcome = AfterOutcome.OVER_PLAN, planLine = "of 280 pts",
        cost = onPlan.cost!!.copy(line = "That went 125 pts past today’s budget. Keep the evening easy and sleep on time."))
    private val noHr = onPlan.copy(title = "Table tennis done", spentPts = 338, outcome = AfterOutcome.NO_HR, traceBpm = emptyList(), gapLabel = null,
        zoneSecs = List(5) { 0 }, zoneMinutes = List(5) { 0 }, avgBpm = null, peakBpm = null,
        cost = onPlan.cost!!.copy(line = "Heart rate missed most of it, so these points are estimated from time. 249 pts left today."))

    @androidx.compose.runtime.Composable
    private fun Pad(content: @androidx.compose.runtime.Composable () -> Unit) =
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }

    @Test fun heroOnPlan() = shoot("aftercards", "hero-on-plan", height = 360) { Pad { ResultHero(onPlan, removed = false, planPts = 280) } }

    @Test fun heroOver() = shoot("aftercards", "hero-over", height = 360) { Pad { ResultHero(over, removed = false, planPts = 280) } }

    @Test fun heroNoHr() = shoot("aftercards", "hero-no-hr", height = 360) { Pad { ResultHero(noHr, removed = false, planPts = 280) } }

    @Test fun trace() = shoot("aftercards", "trace", height = 520) { Pad { HeartTraceCard(onPlan) } }

    @Test fun traceNoHr() = shoot("aftercards", "trace-no-hr", height = 460) { Pad { HeartTraceCard(noHr) } }

    @Test fun todayBar() = shoot("aftercards", "today-bar", height = 200) { Pad { TodayWithSessionCard(onPlan) } }

    @Test fun todayOverBudget() = shoot("aftercards", "today-over-budget", height = 200) { Pad { TodayWithSessionCard(onPlan.copy(earlierPts = 700)) } }

    @Test fun meaningCard() = shoot("aftercards", "meaning", height = 380) { Pad { MeaningCard(meaning) } }

    @Test fun font130() = shoot("aftercards", "font130", fontScale = 1.3f, height = 1500) {
        Pad { ResultHero(onPlan, removed = false, planPts = 280); HeartTraceCard(onPlan); TodayWithSessionCard(onPlan); MeaningCard(meaning) }
    }
}
