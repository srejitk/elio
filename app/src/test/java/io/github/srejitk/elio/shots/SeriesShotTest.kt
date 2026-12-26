package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import io.github.srejitk.elio.ui.screens.detail.SeriesDetailScreen
import io.github.srejitk.elio.ui.state.MetricUi
import io.github.srejitk.elio.ui.state.MoverUi
import io.github.srejitk.elio.ui.state.SeriesDetailState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SeriesShotTest {
    private val last30 = listOf(58, 60, 57, null, 55, 59, 62, 61, 58, 56, 54, 57, 60, 63, 66, 62, null, 58, 55, 52, 56, 59, 52, 49, null, 48, 52, 64, null, null)
    private val early = List(60) { i -> if (i % 9 == 4 || i % 13 == 7) null else Math.round(61 + 3.5 * Math.sin(i * .55) + 2 * Math.cos(i * 1.7) - maxOf(0, i - 52) * .35).toInt() }
    private val today = LocalDate.of(2026, 11, 7)

    private fun hrv(vals: List<Int?>, headline: String, sub: String, stats: List<Pair<String, String>>, band: Boolean = true): SeriesDetailState {
        val n = vals.size
        val idx = vals.indices.filter { vals[it] != null }
        val s = idx.map { vals[it]!!.toFloat() }
        val d = idx.map { today.minusDays((n - 1 - it - 2).toLong()) }
        val trend = s.indices.map { i -> s.subList(maxOf(0, i - 6), i + 1).average().toFloat() }
        return SeriesDetailState("Overnight HRV", headline, MetricUi("HRV", "64", "ms", ""), s, if (band) 55f else null, if (band) 64f else null, explainer = "HRV is the small variation between heartbeats while you sleep. Higher than your own usual means recovered. Compare it only with yourself.",
            dates = d, trend = if (band) trend else emptyList(), rangeLine = sub, stats = stats,
            movers = if (band) listOf(MoverUi("Short nights", "Tue and Wed under 4 h pulled it down"), MoverUi("Late caffeine", "None after 19:55 this week"), MoverUi("Hard days back to back", "Tue 427 pts")) else emptyList(),
            today = today)
    }

    private val def = hrv(last30, "Back in range, but the week is still low.", "One good night isn’t a trend yet. The 7-night line sets today’s budget.",
        listOf("7-night avg" to "53 ms", "Your range" to "55–64 ms", "Nights" to "27 of 30"))
    private val few = hrv(List(30) { if (it in 25..27) listOf(53, 58, 64)[it - 25] else null }, "A few more nights and this fills in.",
        "Wear your strap to bed. HRV needs about a week of nights before it can tell what is usual for you.", listOf("Nights" to "3 of 7 needed", "Your range" to "after 7 nights"), band = false)
    private val d90 = hrv(early + last30, "Lower than a month ago.", "Your average has drifted down since mid-October, the weeks your nights got shorter.",
        listOf("7-night avg" to "53 ms", "90-day avg" to "59 ms", "Your range" to "55–64 ms"))

    private val vo2Empty = SeriesDetailState("VO2 max", "One outdoor run gets you an estimate.", MetricUi("VO2 max", "—", "ml/kg/min", ""), emptyList(), null, null, "",
        rangeLine = "Your strap needs about 10 minutes of steady running outside, with GPS on.")
    private val vo2Value = SeriesDetailState("VO2 max", "41, good for your age.", MetricUi("VO2 max", "41", "ml/kg/min", ""), listOf(41f), 38f, 44f, "",
        dates = listOf(LocalDate.of(2026, 11, 3)), rangeLine = "It moves slowly. Check back monthly.",
        stats = listOf("Runs counted" to "2", "Last run" to "3 Nov", "Trend" to "—"), moversTitle = "What moves it",
        movers = listOf(MoverUi("Steady outdoor runs, 2–3 a week", ""), MoverUi("Longer easy runs over months", "")))

    @Test fun hrvDefault() = shoot("hrv", "default") { SeriesDetailScreen(def, {}) }

    @Test fun hrvFew() = shoot("hrv", "few") { SeriesDetailScreen(few, {}) }

    @Test fun hrvD90() = shoot("hrv", "d90") { SeriesDetailScreen(d90, {}) }

    @Test fun vo2Default() = shoot("vo2", "default") { SeriesDetailScreen(vo2Empty, {}) }

    @Test fun vo2Value() = shoot("vo2", "value") { SeriesDetailScreen(vo2Value, {}) }
}
