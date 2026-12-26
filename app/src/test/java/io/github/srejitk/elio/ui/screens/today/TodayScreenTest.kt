package io.github.srejitk.elio.ui.screens.today

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.*
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodayScreenTest {
    @get:Rule val rule = createComposeRule()

    private val rows = listOf(
        SessionRowUi("w", Activity.WALK, "Walk", "07:30 · 20 min · done", 60, true),
        SessionRowUi("tt", Activity.TABLE_TENNIS, "Table tennis", "19:00 · 75 min · main event", 560, false),
    )
    private fun st(mode: TodayMode = TodayMode.NORMAL, tone: Tone = Tone.NORMAL, active: String? = null, strip: EnergyStripUi? = null) =
        TodayState(mode, "Wednesday 21 Oct · slept 7h 20", "Save your legs for 19:00", 840, 900, tone,
            listOf(Segment(Activity.WALK, 60, false), Segment(null, 280, true)), rows,
            "Room for 20 min of walking", listOf(Activity.RUN, Activity.MEDITATION), strip, 2, active)

    private fun show(s: TodayState, onWhy: () -> Unit = {}, onSleep: () -> Unit = {}, onEnergy: () -> Unit = {},
        onRow: (String) -> Unit = {}, onStart: (Activity) -> Unit = {}, onZepp: () -> Unit = {},
        onLogCoffee: (() -> Unit)? = null) =
        rule.setContent { ElioTheme(false) { TodayScreen(s, onWhy, onSleep, onEnergy, onRow, onStart, onZepp, {}, onLogCoffee) } }

    private val sampleStrip = EnergyStripUi("Sharp until 11:30", listOf(0f to .3f, .5f to .8f, 1f to .2f), .25f, emptyList(),
        emptyList(), .44f, .9f, "Dip from 12:30. Last call 14:00.")

    @Test fun logCoffeeOnEnergyCard() {
        var coffee = 0; var energy = 0
        show(st(strip = sampleStrip), onEnergy = { energy++ }, onLogCoffee = { coffee++ })
        rule.onNodeWithText("Log coffee").performScrollTo().performClick()
        assertEquals(1, coffee)
        assertEquals(0, energy)
    }

    @Test fun logCoffeeWithoutForecast() {
        var coffee = 0
        show(st(), onLogCoffee = { coffee++ })
        rule.onNodeWithText("Log coffee").performScrollTo().performClick()
        assertEquals(1, coffee)
    }

    @Test fun noLogCoffeeWithoutCallback() {
        show(st(strip = sampleStrip))
        rule.onNodeWithText("Log coffee").assertDoesNotExist()
    }

    @Test fun nowScreenSaysWhyTheBudgetIsNotUsual() {
        var why = 0
        val hero = NowHeroUi("Morning light", "Walk 10 min outside", "", "Start walk", NowAction.START_WALK, NowTint.ACTIVITY, Activity.WALK)
        show(st().copy(hero = hero, usualNote = "120 pts lower than usual: yesterday went over budget."), onWhy = { why++ })
        rule.onNodeWithText("120 pts lower than usual: yesterday went over budget.").performScrollTo().performClick()
        assertEquals(1, why)
    }

    @Test fun normalShowsDirectiveAndPts() {
        var why = 0; var sleep = 0
        show(st(), onWhy = { why++ }, onSleep = { sleep++ })
        rule.onNodeWithText("Save your legs for 19:00").assertIsDisplayed()
        rule.onNodeWithText("840").assertIsDisplayed()
        rule.onNodeWithText("pts left").performClick()
        rule.onNodeWithText("Wednesday 21 Oct · slept 7h 20").assertIsDisplayed()
        assertEquals(1, why); assertEquals(0, sleep)
        rule.onNodeWithText("Room for 20 min of walking").assertIsDisplayed()
    }

    @Test fun quickStartAsksBeforeStarting() {
        val got = mutableListOf<Activity>()
        show(st(), onStart = { got += it })
        rule.onNodeWithText("Run").performScrollTo().performClick()
        assertEquals("got=$got", emptyList<Activity>(), got)
        rule.onNodeWithText("Start run?").assertIsDisplayed()
        rule.onNodeWithText("Start").performClick()
        assertEquals("got=$got", listOf(Activity.RUN), got)
        rule.onNodeWithText("Start run?").assertDoesNotExist()
    }

    @Test fun quickStartCancelDoesNotStart() {
        val got = mutableListOf<Activity>()
        show(st(), onStart = { got += it })
        rule.onNodeWithText("Run").performScrollTo().performClick()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Start run?").assertDoesNotExist()
        assertEquals("got=$got", emptyList<Activity>(), got)
    }

    @Test fun meditationChipOpensDirectly() {
        val got = mutableListOf<Activity>()
        show(st(), onStart = { got += it })
        rule.onNodeWithText("Meditation").performScrollTo().performClick()
        assertEquals("got=$got", listOf(Activity.MEDITATION), got)
    }

    @Test fun loadingSkeleton() {
        show(st(TodayMode.LOADING))
        rule.onNodeWithTag("skeleton").assertIsDisplayed()
        rule.onNodeWithText("Save your legs for 19:00").assertDoesNotExist()
    }

    @Test fun firstWeekDashedTilde() {
        show(st(TodayMode.FIRST_WEEK, Tone.ESTIMATED).copy(learning = io.github.srejitk.elio.ui.state.LearningUi("Learning your baseline · night 2 of 14", "Sleep need is a standard 8h 00 until night 3.")))
        rule.onNodeWithTag("dashedHero").assertIsDisplayed()
        rule.onNodeWithText("~900").assertIsDisplayed()
        rule.onNodeWithText("~560").assertIsDisplayed()
        rule.onNodeWithText("Learning your baseline · night 2 of 14").assertIsDisplayed()
        rule.onNodeWithText("Sleep need is a standard 8h 00 until night 3.").assertIsDisplayed()
    }

    @Test fun learningAfterTheFirstWeekSitsUnderThePlan() {
        show(st(TodayMode.NORMAL, Tone.NORMAL).copy(learning = io.github.srejitk.elio.ui.state.LearningUi("Learning your baseline · night 10 of 14", "Recovery signals start at night 14.")))
        rule.onNodeWithTag("learning").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Learning your baseline · night 10 of 14").assertExists()
    }

    @Test fun notSyncedOpenZepp() {
        var n = 0
        show(st(TodayMode.NOT_SYNCED, Tone.ESTIMATED), onZepp = { n++ })
        rule.onNodeWithText("Last night still syncing").assertIsDisplayed()
        rule.onNodeWithText("Open Zepp").performClick()
        assertEquals(1, n)
    }

    @Test fun activeSessionRowCallsOnRow() {
        val got = mutableListOf<String>()
        show(st(active = "tt"), onRow = { got += it })
        rule.onNodeWithText("Session in progress").performClick()
        assertEquals(listOf("tt"), got)
    }

    private val water = WaterUi(750, 2400, "750 of 2,400 ml", "A glass now gets you back on pace.", 0.31f)
    private fun showWater(w: WaterUi?, onAdd: ((Int) -> Unit)?) =
        rule.setContent { ElioTheme(false) { TodayScreen(st().copy(water = w), {}, {}, {}, {}, {}, {}, {}, null, onAdd) } }

    @Test fun waterRowShowsProgressAndQuickAdd() {
        val added = mutableListOf<Int>()
        rule.setContent {
            ElioTheme(false) {
                TodayScreen(
                    NowSamples.s1530.copy(water = water), {}, {}, {}, {}, {}, {}, {}, null, { added += it },
                )
            }
        }
        rule.onNodeWithText("750 of 2,400 ml").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("A glass now gets you back on pace.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("+250 ml").performScrollTo().performClick()
        assertEquals(listOf(250), added)
    }

    @Test fun waterRowHiddenWithoutStateOrHandler() {
        rule.setContent {
            ElioTheme(false) { TodayScreen(NowSamples.s1530.copy(water = null), {}, {}, {}, {}, {}, {}, {}, null, {}) }
        }
        rule.onNodeWithTag("logWaterRow").assertDoesNotExist()
    }

    @Test fun headlinePerState() {
        val states = listOf(
            "Warm up, then go sharp" to 300, "Easy until the evening" to 300, "Good start. Save the rest." to 160,
            "Nicely done. Ease off now." to 20, "A full day. Rest counts too." to -30,
        )
        val idx = androidx.compose.runtime.mutableIntStateOf(0)
        rule.setContent { ElioTheme(false) { TodayScreen(st().copy(directive = states[idx.intValue].first, leftPts = states[idx.intValue].second), {}, {}, {}, {}, {}, {}, {}) } }
        states.indices.forEach { k ->
            idx.intValue = k
            rule.waitForIdle()
            rule.onNodeWithText(states[k].first).assertIsDisplayed()
        }
        rule.onNodeWithText("pts over").assertIsDisplayed()
    }

    @Test fun header_hidden() {
        rule.setContent { ElioTheme(false) { TodayScreen(st(), {}, {}, {}, {}, {}, {}, {}, showHeader = false) } }
        rule.onNodeWithText("Today").assertDoesNotExist()
        rule.onAllNodesWithContentDescription("Settings").assertCountEquals(0)
        rule.onAllNodesWithText("Wednesday 21 Oct · slept 7h 20").assertCountEquals(0)
    }

    @Test fun header_default() {
        show(st())
        rule.onNodeWithText("Today").assertExists()
    }

    @Test fun today_subtitle() {
        var n = 0
        rule.setContent { ElioTheme(false) { TodaySubtitle("Wed 21 Oct", { n++ }) } }
        rule.onNode(androidx.compose.ui.test.hasClickAction().and(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button)))
            .assertExists().performClick()
        rule.onNodeWithText("Wed 21 Oct").assertExists()
        assertEquals(1, n)
    }

    @Test fun today_subtitle_isA48dpTarget() {
        rule.setContent { ElioTheme(false) { TodaySubtitle("Wed 21 Oct", {}) } }
        rule.onNode(androidx.compose.ui.test.hasClickAction().and(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button)))
            .assertHeightIsAtLeast(48.dp)
    }

    @Test fun staleDataShowsTheBannerWithOpenZepp() {
        var opened = 0
        val st = st().copy(dataAge = io.github.srejitk.elio.ui.state.DataAgeUi("No new readings since yesterday 08:40. Open Zepp to sync your strap; the plan is from older data.", true))
        rule.setContent { ElioTheme(false) { TodayScreen(st, {}, {}, {}, {}, {}, { opened++ }, {}) } }
        rule.onNodeWithTag("staleBanner").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Open Zepp").performClick()
        assertEquals(1, opened)
        rule.onNodeWithTag("dataAge").assertDoesNotExist()
    }

    @Test fun agedDataShowsAQuietNoteByThePlan() {
        val st = st().copy(dataAge = io.github.srejitk.elio.ui.state.DataAgeUi("Last reading 06:58", false))
        rule.setContent { ElioTheme(false) { TodayScreen(st, {}, {}, {}, {}, {}, {}, {}) } }
        rule.onNodeWithTag("dataAge").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("staleBanner").assertDoesNotExist()
    }

    @Test fun heroActionRoutes() {
        val got = mutableListOf<NowAction>()
        val s = NowSamples.s1530
        rule.setContent { ElioTheme(false) { TodayScreen(s, {}, {}, {}, {}, {}, {}, {}, onAction = { got += it }) } }
        rule.onNodeWithText(s.hero!!.cta!!).performScrollTo().performClick()
        assertEquals(listOf(s.hero!!.action), got)
    }

    @Test fun nowOrderIsHeaderNoteHeroPointsLog() {
        val s = NowSamples.noSleep
        rule.setContent { ElioTheme(false) { TodayScreen(s, {}, {}, {}, {}, {}, {}, {}, onLogCoffee = {}, onAddWater = {}) } }
        fun top(t: String) = rule.onNodeWithText(t).performScrollTo().fetchSemanticsNode().positionInRoot.y
        val y = listOf(s.moment, s.note!!.title, s.hero!!.title, "Caffeine").map { top(it) }
        assertEquals(y.sorted(), y)
    }

    @Test fun runningHeroReplacesTheInProgressRow() {
        val s = NowSamples.s2015
        rule.setContent { ElioTheme(false) { TodayScreen(s, {}, {}, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Session in progress").assertDoesNotExist()
        rule.onNodeWithText("Your session is running").assertExists()
    }

    @Test fun loadingAndNotSyncedStillRenderWithNowData() {
        rule.setContent { ElioTheme(false) { TodayScreen(NowSamples.syncing, {}, {}, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Last night still syncing").assertExists()
    }

    @Test fun lastNightRowOpensSleep() {
        var sleep = 0
        val s = NowSamples.s1530
        rule.setContent { ElioTheme(false) { TodayScreen(s, {}, { sleep++ }, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Last night · 7h 29").performScrollTo().performClick()
        assertEquals(1, sleep)
    }

    @Test fun waterRowOpensTheSheet() {
        val e = WaterEntryUi(1_000L, 250, "08:15")
        val removed = mutableListOf<Long>()
        val s = NowSamples.s1530.copy(water = NowSamples.s1530.water!!.copy(entries = listOf(e)))
        rule.setContent { ElioTheme(false) { TodayScreen(s, {}, {}, {}, {}, {}, {}, {}, onAddWater = {}, onRemoveWater = { removed += it.atMs }) } }
        rule.onNodeWithTag("waterCard").assertDoesNotExist()
        rule.onNodeWithTag("logWaterRow").performScrollTo().performClick()
        rule.onNodeWithText("08:15 \u00b7 250").performClick()
        rule.onNodeWithText("Editing 08:15 drink").assertIsDisplayed()
        rule.onNodeWithText("Delete").performClick()
        assertEquals(listOf(1_000L), removed)
    }
}
