package io.github.srejitk.elio.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

/** Trends opens on the overview; its focus is kept for the week and the charts are one tap down. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "+w390dp-h1400dp")
class OverviewNavTest {
    @get:Rule val rule = createComposeRule()

    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 10, 22) // a Thursday

    private class FakeHealth(val nights: List<SleepRecord>) : HealthSource {
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant) = nights.filter { it.end > from && it.start < to }
        override suspend fun heartRate(from: Instant, to: Instant) = emptyList<HrSample>()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant) = emptyList<ActivitySession>()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> = emptyMap()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class FakeStore : Store {
        var focus: WeekFocus? = null
        val kept = mutableListOf<PlannedDay>()
        override fun plans(from: LocalDate) = kept.filter { !it.date.isBefore(from) }
        override fun savePlan(p: PlannedDay) { kept.removeAll { it.date == p.date }; kept += p }
        var sync: LastSync? = null
        override fun lastSync() = sync
        override fun saveLastSync(s: LastSync) { sync = s }
        override fun weekFocus() = focus
        override fun saveWeekFocus(f: WeekFocus?) { focus = f }
        var saved = Profile(40, true, 75.0)
        var answers = mapOf<LocalDate, Set<Habit>>()
        override fun habitDays() = answers.map { (d, h) -> HabitDay(d, h) }.sortedBy { it.date }
        override fun saveHabits(date: LocalDate, habits: Set<Habit>?) { answers = if (habits == null) answers - date else answers + (date to habits) }
        override fun profile() = saved
        override fun saveProfile(p: Profile) { saved = p }
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = emptyList<ActivitySession>()
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    /** Twenty nights of 5 h 20: short sleep is the one thing to change. */
    private fun vm(store: Store, day: LocalDate = today, count: Long = 20, sync: Boolean = false): MainViewModel {
        val nights = (0L until count).map { i ->
            val d = day.minusDays(i)
            SleepRecord(d.minusDays(1).atTime(23, 50).atZone(zone).toInstant(), d.atTime(5, 30).atZone(zone).toInstant(), 320)
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val clock = Clock.fixed(day.atTime(10, 40).atZone(zone).toInstant(), zone)
        val health = FakeHealth(nights)
        val c = AppContainer(store, health, clock, scope)
        return MainViewModel(c, {}, scope, if (sync) HealthSync(health, store, c.repository) else null)
    }

    private fun open(v: MainViewModel) {
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        rule.onNodeWithTag("navTab_Trends").performClick(); rule.waitForIdle()
    }

    @Test fun chartsAreOneTapDownAndBackReturns() {
        open(vm(FakeStore()))
        rule.onNodeWithTag("all_charts").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Sleep, stages, HRV and more").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle()
        rule.onNode(hasTestTag("navTab_Trends") and isSelected()).assertIsDisplayed()
        rule.onNodeWithText("Your last 7 days").assertIsDisplayed()
    }

    @Test fun thePlanCheckOpensFromTrendsAndBackReturns() {
        open(vm(FakeStore()))
        rule.onNodeWithTag("plan_check").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Last 6 weeks").assertIsDisplayed()
        rule.onNodeWithTag("plan_part_BED").assertExists()
        rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Your last 7 days").assertExists()
    }

    @Test fun aRefreshKeepsTodaysPlanUntilItsBedtime() {
        val s = FakeStore()
        val v = vm(s); v.refresh(); rule.waitForIdle()
        val m = v.model.value!!
        val plan = PlannedDay(today, m.lightsOut, m.budgetPts)
        assertEquals(listOf(plan), s.kept)
        val repo = DayRepository(FakeHealth(emptyList()), s, Clock.systemUTC())
        // a change before the bedtime moves the plan; one after it does not
        repo.keepPlan(m.copy(budgetPts = 640))
        assertEquals(640, s.kept.single().budgetPts)
        repo.keepPlan(m.copy(snapshot = m.snapshot.copy(now = m.lightsOut.plusSeconds(60)), lightsOut = m.lightsOut.plusSeconds(3600)))
        assertEquals(plan.copy(budgetPts = 640), s.kept.single())
    }

    @Test fun focusIsSavedAndUndone() {
        val s = FakeStore()
        open(vm(s))
        rule.onNodeWithTag("overview_cta").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(WeekFocus(FocusTopic.SLEEP, LocalDate.of(2026, 10, 19)), s.focus)
        rule.onNodeWithTag("overview_undo").performClick(); rule.waitForIdle()
        assertNull(s.focus)
        rule.onNodeWithTag("overview_cta").assertExists()
    }

    @Test fun theStrapReminderIsSavedAndReachesTheDay() {
        val s = FakeStore()
        val v = vm(s, count = 1); v.refresh(); rule.waitForIdle()
        v.setWeekFocus(FocusTopic.STRAP); rule.waitForIdle()
        assertEquals(WeekFocus(FocusTopic.STRAP, LocalDate.of(2026, 10, 19)), s.focus)
        rule.waitUntil { v.model.value!!.snapshot.strapReminder }
        v.setWeekFocus(null)
        rule.waitUntil { !v.model.value!!.snapshot.strapReminder }
    }

    @Test fun refreshingClearsAFailedSyncButNotARefusedOne() {
        fun after(before: SyncResult): SyncResult? {
            val s = FakeStore().apply { sync = LastSync(before, Instant.EPOCH) }
            vm(s, sync = true).refresh(); rule.waitForIdle()
            return s.sync?.result
        }
        assertEquals(SyncResult.OK, after(SyncResult.FAILED))
        assertEquals(SyncResult.DENIED, after(SyncResult.DENIED))
    }

    @Test fun notNowPutsTheSyncNoteAwayForTheDay() {
        val s = FakeStore().apply { sync = LastSync(SyncResult.DENIED, today.atTime(9, 0).atZone(zone).toInstant()) }
        val v = vm(s)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        rule.onNodeWithText("Background sync is paused").assertExists()
        // the hero has a "Not now" of its own; the note comes first
        rule.onAllNodesWithText("Not now")[0].performClick(); rule.waitForIdle()
        rule.onNodeWithText("Background sync is paused").assertDoesNotExist()
        assertEquals(today, io.github.srejitk.elio.ui.state.SyncNoteStore(androidx.test.core.app.ApplicationProvider.getApplicationContext()).hiddenOn())
    }

    @Test fun focusOutlivesTheAppButNotTheWeek() {
        val s = FakeStore().apply { focus = WeekFocus(FocusTopic.SLEEP, LocalDate.of(2026, 10, 19)) }
        val same = vm(s); same.refresh(); rule.waitForIdle()
        assertEquals(FocusTopic.SLEEP, same.weekFocus.value)
        val next = vm(s, today.plusWeeks(1)); next.refresh(); rule.waitForIdle()
        assertNull(next.weekFocus.value)
    }

    // on the day's own label: the middle of a column can fall on a row's title, which opens that row
    private fun tapDay(i: Int) { rule.onNodeWithTag("overview_day_$i").performScrollTo().performTouchInput { click(bottomCenter - Offset(0f, 12f)) } }

    @Test fun tappingADayReadsItAndTappingAgainGoesBack() {
        open(vm(FakeStore()))
        tapDay(4); rule.waitForIdle()
        rule.onNodeWithText("Tuesday 20 October").assertExists()
        tapDay(4); rule.waitForIdle()
        rule.onNodeWithText("How it fits together").assertExists()
    }

    @Test fun nowAsksAboutYesterdayAndTakesMoreThanOneHabit() {
        val s = FakeStore()
        val v = vm(s)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        rule.onNodeWithTag("habit_ALCOHOL").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("habit_LATE_MEAL").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(mapOf(today.minusDays(1) to setOf(Habit.ALCOHOL, Habit.LATE_MEAL)), s.answers)
        // "none" clears them, and taking "none" off leaves the day unanswered
        rule.onNodeWithTag("habit_NONE").performClick(); rule.waitForIdle()
        assertEquals(mapOf(today.minusDays(1) to emptySet<Habit>()), s.answers)
        rule.onNodeWithTag("habit_NONE").performClick(); rule.waitForIdle()
        assertEquals(emptyMap<LocalDate, Set<Habit>>(), s.answers)
    }

    @Test fun anAnsweredDayIsOneRowAndASwitchTurnsTheQuestionOff() {
        val s = FakeStore().apply { answers = mapOf(today.minusDays(1) to emptySet()) }
        val v = vm(s)
        rule.setContent { ElioTheme(false) { ElioNavHost(v) } }
        v.refresh(); rule.waitForIdle()
        rule.onNodeWithTag("habitAsk").assertDoesNotExist()
        rule.onNodeWithText("Yesterday: none of these").assertExists()
        v.setHabitLog(false); rule.waitForIdle()
        rule.onNodeWithTag("habitRow").assertDoesNotExist()
    }

    @Test fun trendsOpensHabitsWhereAnEarlierDayCanBeLogged() {
        val s = FakeStore()
        open(vm(s))
        rule.onNodeWithTag("habits_card").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("See what your habits do").assertIsDisplayed()
        rule.onNodeWithTag("habit_day_Tu").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("habit_STRESS").performClick(); rule.waitForIdle()
        assertEquals(mapOf(today.minusDays(2) to setOf(Habit.STRESS)), s.answers)
        rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Your last 7 days").assertIsDisplayed()
    }

    @Test fun aHabitIsReadAgainstTheNightThatFollowedIt() {
        val s = FakeStore().apply { answers = (0L..20L).associate { today.minusDays(it) to (if (it == 1L) setOf(Habit.ALCOHOL) else emptySet()) } }
        val v = vm(s); v.refresh(); rule.waitForIdle()
        val input = io.github.srejitk.elio.ui.state.habitsInput(v.model.value!!, s.habitDays())
        // today's night is still to come, and the twenty recorded nights follow days 1 to 20
        assertEquals(today.minusDays(1), input.nights.last().date)
        assertEquals(setOf(Habit.ALCOHOL), input.nights.last().habits)
        assertEquals(20, input.nights.count { it.sleepMin == 320 })
    }

    @Test fun aRowOpensItsDetails() {
        open(vm(FakeStore()))
        rule.onNodeWithTag("overview_lane_ACTIVITY").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Sleep, stages, HRV and more").assertIsDisplayed()
    }
}
