package io.github.srejitk.elio.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.WindowKind
import io.github.srejitk.elio.ui.components.BudgetBar
import io.github.srejitk.elio.ui.components.DayStrip
import io.github.srejitk.elio.ui.components.Glyphs
import io.github.srejitk.elio.ui.components.StripMark
import io.github.srejitk.elio.ui.screens.detail.SeriesDetailScreen
import io.github.srejitk.elio.ui.screens.settings.SettingsScreen
import io.github.srejitk.elio.ui.screens.sleep.SleepScreen
import io.github.srejitk.elio.ui.screens.sleep.SleepStates
import io.github.srejitk.elio.ui.screens.today.PlanBar
import io.github.srejitk.elio.ui.screens.today.SceneAsk
import io.github.srejitk.elio.ui.screens.today.TodayScene
import io.github.srejitk.elio.ui.screens.week.DayDetailScreen
import io.github.srejitk.elio.ui.screens.week.DayLine
import io.github.srejitk.elio.ui.screens.week.DayMark
import io.github.srejitk.elio.ui.state.DayDetailState
import io.github.srejitk.elio.ui.state.EnergyStripUi
import io.github.srejitk.elio.ui.state.MetricUi
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.state.SeriesDetailState
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.state.WindowUi
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

/** Shots of small fixes. Each records `papercut<N>-<theme>-<state>.png`. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PapercutsShotTest {
    // 1. budget bar labels
    private val three = listOf(Segment(Activity.WALK, 60, false), Segment(Activity.TABLE_TENNIS, 263, false), Segment(null, 580, false))
    private val plannedTt = listOf(Segment(Activity.WALK, 60, false), Segment(Activity.TABLE_TENNIS, 263, true), Segment(null, 580, false))
    private val wideTt = listOf(Segment(Activity.WALK, 60, false), Segment(Activity.TABLE_TENNIS, 600, false), Segment(null, 240, false))

    private fun bars(segs: List<Segment>, total: Int) = @androidx.compose.runtime.Composable {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            PlanBar(segs); Spacer(Modifier.height(16.dp))
            BudgetBar(segs, total, hero = true); Spacer(Modifier.height(16.dp))
            BudgetBar(segs, total, hero = false)
        }
    }

    @Test fun p1Spent100() = shoot("papercut1", "spent-100", height = 200) { bars(three, 903)() }

    @Test fun p1Spent200() = shoot("papercut1", "spent-200", fontScale = 2f, height = 260) { bars(three, 903)() }

    @Test fun p1Wide100() = shoot("papercut1", "wide-100", height = 200) { bars(wideTt, 900)() }

    @Test fun p1Planned200() = shoot("papercut1", "planned-200", fontScale = 2f, height = 260) { bars(plannedTt, 903)() }

    // 2. sleep chart label at the earliest hour
    private fun sleepEarly(fs: Float, h: Int, wind: String = "22:00") = shoot("papercut2", "wind-$wind".replace(":", "") + "-${(fs * 10).toInt()}", fontScale = fs, height = h) {
        SleepScreen(SleepStates.state.copy(bedtime = "23:30"), {}, {}, {}, {}, scene = SleepStates.scene.copy(windDown = wind, target = "22:26"))
    }

    @Test fun p2Earliest100() = sleepEarly(1f, 934)

    @Test fun p2Earliest200() = sleepEarly(2f, 1500)

    @Test fun p2Default100() = sleepEarly(1f, 934, "01:40")

    // 3. reminder strip: bell and moon at 30 / 45 / 60 min leads, and far apart
    private fun strip(lead: Int) = StripMark(23.5f - lead / 60f, Glyphs.bell, "Wind-down ${"%02d:%02d".format((23.5f - lead / 60f).toInt(), ((23.5f - lead / 60f) % 1 * 60).toInt())} · Bed 23:30")

    @Test fun p3Strips100() = shoot("papercut3", "leads-100", height = 520) {
        Column(Modifier.padding(20.dp)) {
            listOf(30, 45, 60, 120).forEach { l -> DayStrip(16, 34, listOf(strip(l), StripMark(23.5f, Glyphs.moon, ""))); Spacer(Modifier.height(12.dp)) }
        }
    }

    @Test fun p3Strips200() = shoot("papercut3", "leads-200", fontScale = 2f, height = 700) {
        Column(Modifier.padding(20.dp)) {
            listOf(30, 45, 60, 120).forEach { l -> DayStrip(16, 34, listOf(strip(l), StripMark(23.5f, Glyphs.moon, ""))); Spacer(Modifier.height(12.dp)) }
        }
    }

    // 4. HRV with the range toggle
    private fun hrv90(): SeriesDetailState {
        val today = LocalDate.of(2026, 11, 7)
        val s = List(90) { i -> (60 + 4 * Math.sin(i * .5) + 2 * Math.cos(i * 1.7) - maxOf(0, i - 80) * .4).toFloat() }
        return SeriesDetailState("Overnight HRV", "Lower than a month ago.", MetricUi("HRV", "64", "ms", ""), s, 55f, 64f,
            explainer = "HRV is the small variation between heartbeats while you sleep.", dates = s.indices.map { today.minusDays((89 - it).toLong()) },
            trend = s.indices.map { i -> s.subList(maxOf(0, i - 6), i + 1).average().toFloat() }, rangeLine = "Sub.",
            stats = listOf("7-night avg" to "53 ms", "90-day avg" to "59 ms", "Your range" to "55–64 ms"), today = today)
    }

    @Test fun p4Hrv30_100() = shoot("papercut4", "30d-100") { SeriesDetailScreen(hrv90(), {}) }

    @Test fun p4Hrv90_100() = shootAfter("papercut4", "90d-100", 1f, 844, { onNodeWithText("90 days").performClick() }) { SeriesDetailScreen(hrv90(), {}) }

    @Test fun p4Hrv30_200() = shoot("papercut4", "30d-200", fontScale = 2f, height = 1100) { SeriesDetailScreen(hrv90(), {}) }

    @Test fun p4Hrv90_200() = shootAfter("papercut4", "90d-200", 2f, 1100, { onNodeWithText("90 days").performClick() }) { SeriesDetailScreen(hrv90(), {}) }

    // 7. settings list
    private val settings = SettingsState(
        profile = Profile(34, true, 90.5, heightCm = 190.0).copy(windDownReminder = true),
        sleepNeedLine = "7h 22 · learned", caffeineLine = "Usual · last call 19:55", reminderLine = "45 min before bed",
        appearance = ThemePref.SYSTEM, hcLine = "Synced 16:12", version = "0.4.0", wakeLine = "07:03", learnedWake = LocalTime.of(7, 3), waterLine = "2,900 ml",
    )

    @Test fun p7Settings100() = shoot("papercut7", "list-100", height = 1500) { SettingsScreen(settings, {}, {}, {}, strapLive = false, onExport = {}, onImport = {}) }

    @Test fun p7Settings200() = shoot("papercut7", "list-200", fontScale = 2f, height = 2700) { SettingsScreen(settings, {}, {}, {}, strapLive = false, onExport = {}, onImport = {}) }

    // 10. sleep reminder button, both states
    @Test fun p10Off() = shoot("papercut10", "off", height = 934) { SleepScreen(SleepStates.state, {}, {}, {}, {}, scene = SleepStates.scene) }

    @Test fun p10On() = shoot("papercut10", "on", height = 934) { SleepScreen(SleepStates.state, {}, {}, {}, {}, reminderOn = true, scene = SleepStates.scene) }

    // 11. day scene: the bed label near the longest mark, and a longest session that is not a walk
    private val dayState = DayDetailState("Friday 6 Nov", emptyList(), "", "", 380, 330,
        listOf(Segment(Activity.WALK, 120, false), Segment(Activity.TABLE_TENNIS, 220, false), Segment(Activity.EVERYDAY, 40, false)),
        "That night", "3h 25", "04:30", "08:35", listOf("Points" to "380", "Left" to "0 pts", "Resting heart" to "64 bpm"))
    private val lateLine = DayLine(listOf(DayMark(9.5f, 30), DayMark(13f, 25), DayMark(27.2f, 70, Activity.TABLE_TENNIS)), 28.5f, "Bed 04:30", 2, "Longest other")
    private val walkLine = DayLine(listOf(DayMark(9.5f, 30), DayMark(13f, 25), DayMark(27.2f, 70, Activity.WALK)), 28.5f, "Bed 04:30", 2, "Longest walk")

    @Test fun p11NonWalk() = shoot("papercut11", "tt-100", height = 600) { DayDetailScreen(dayState, {}, line = lateLine, headline = "Late table tennis.", sub = "Then a short night.") }

    @Test fun p11NonWalk200() = shoot("papercut11", "tt-200", fontScale = 2f, height = 900) { DayDetailScreen(dayState, {}, line = lateLine, headline = "Late table tennis.", sub = "Then a short night.") }

    @Test fun p11Walk() = shoot("papercut11", "walk-100", height = 600) { DayDetailScreen(dayState, {}, line = walkLine, headline = "A late walk.", sub = "Then a short night.") }

    // 12. Today scene: Now pill beside the wind-down bell late in the day (08:00 to 02:00 span)
    private val pts = listOf(8f to .3f, 9f to .78f, 10.3f to .95f, 13f to .68f, 16.25f to .44f, 19f to .46f, 20.5f to .72f, 22f to .6f, 24f to .22f, 26f to .05f)
    private fun lateStrip(nowH: Float) = EnergyStripUi(
        "Energy", (0..100).map { i ->
            val h = 8f + i * .18f; val k = pts.indexOfLast { it.first <= h }.coerceAtMost(pts.size - 2); val (h0, v0) = pts[k]; val (h1, v1) = pts[k + 1]
            (h - 8f) / 18f to v0 + (v1 - v0) * ((h - h0) / (h1 - h0)).coerceIn(0f, 1f)
        },
        (nowH - 8f) / 18f, listOf(WindowUi(WindowKind.SHARP, "Sharp", .1f, .3f), WindowUi(WindowKind.WIND_DOWN, "Wind-down", .85f, 1f)),
        emptyList(), (19.9f - 8f) / 18f, (26f - 8f) / 18f, "", startMin = 480, spanMin = 1080,
    )
    private val wind = SceneAsk(null, 24.4f, "Wind down", "from 00:24")

    @Test fun p12NowNearBell() = shoot("papercut12", "near-100", height = 310) { TodayScene(lateStrip(24.2f), {}, wind) }

    @Test fun p12NowFarFromBell() = shoot("papercut12", "far-100", height = 310) { TodayScene(lateStrip(21.5f), {}, wind) }

    @Test fun p12NowNearBell200() = shoot("papercut12", "near-200", fontScale = 2f, height = 330) { TodayScene(lateStrip(24.2f), {}, wind) }
}
