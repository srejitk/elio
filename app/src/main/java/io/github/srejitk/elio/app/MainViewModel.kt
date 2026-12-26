package io.github.srejitk.elio.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.srejitk.elio.data.BackupResult
import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.FocusTopic
import io.github.srejitk.elio.data.HcAvailability
import io.github.srejitk.elio.data.HealthSync
import io.github.srejitk.elio.data.HistoryBackfill
import io.github.srejitk.elio.data.LiveSnapshot
import io.github.srejitk.elio.data.PastDay
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.data.WaterEntry
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HrSample
import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.session.SessionService
import io.github.srejitk.elio.ui.screens.details.DetailsStates
import io.github.srejitk.elio.ui.state.AfterState
import io.github.srejitk.elio.ui.state.BodyState
import io.github.srejitk.elio.ui.state.CoffeeLog
import io.github.srejitk.elio.ui.state.DayDetailState
import io.github.srejitk.elio.ui.state.EnergyState
import io.github.srejitk.elio.ui.state.FirstRunExtras
import io.github.srejitk.elio.ui.state.HabitsUi
import io.github.srejitk.elio.ui.state.HealthConnectState
import io.github.srejitk.elio.ui.state.LiveSessionState
import io.github.srejitk.elio.ui.state.LogCoffeeState
import io.github.srejitk.elio.ui.state.OverviewUi
import io.github.srejitk.elio.ui.state.PlanCheckUi
import io.github.srejitk.elio.ui.state.RegularityState
import io.github.srejitk.elio.ui.state.ReviewState
import io.github.srejitk.elio.ui.state.SeriesDetailState
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.state.SleepState
import io.github.srejitk.elio.ui.state.StagesState
import io.github.srejitk.elio.ui.state.StressUi
import io.github.srejitk.elio.ui.state.TodayState
import io.github.srejitk.elio.ui.state.TrendsUi
import io.github.srejitk.elio.ui.state.WaterLog
import io.github.srejitk.elio.ui.state.WeekState
import io.github.srejitk.elio.ui.state.WhyState
import io.github.srejitk.elio.ui.state.WindDownState
import io.github.srejitk.elio.ui.state.YourWeekUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * The app's one view model: what every screen reads and every tap calls. The work itself is in the parts below, one
 * file each, which share [DayState]; this class only puts them together and hands their state to the UI.
 */
class MainViewModel(
    private val container: AppContainer,
    startService: (Activity) -> Unit = container.startService,
    scope: CoroutineScope? = null,
    /** Brings the store's past days up to date before each refresh; null (tests, fakes) skips it. */
    healthSync: HealthSync? = null,
    /** The one-time "Import full history" backfill; null (tests, fakes) disables the row. */
    historyBackfill: HistoryBackfill? = null,
) : ViewModel() {
    // the order matters: each part starts following the day as it is made
    private val state = DayState(container, scope ?: viewModelScope)
    private val loader = DayLoader(state, healthSync)

    init {
        // Session problems (not saved, not in Health Connect, no Bluetooth) arrive from the controller and the service.
        container.session.onProblem = { state.error.value = it }
    }

    private val reviews = ReviewActions(state, loader)
    private val sessions = SessionActions(state, loader, startService)
    private val screens = ScreenStates(state)
    private val trendsTab = TrendsModel(state, screens)
    private val history = HistoryImport(state, historyBackfill)
    private val coffee = CoffeeActions(state, loader)
    private val water = WaterActions(state, loader)
    private val answers = AnswerActions(state, loader)
    private val profiles = ProfileActions(state, loader)

    // the session's notification reads the same state the session screen draws
    private val liveForNotice: () -> LiveSessionState? = { liveState() }

    init { SessionService.liveStateProvider = liveForNotice }

    override fun onCleared() {
        // a newer view model may already have taken over
        if (SessionService.liveStateProvider === liveForNotice) SessionService.liveStateProvider = null
        super.onCleared()
    }

    // ---- the day, and messages ----

    val model: StateFlow<DayModel?> = state.model
    val today: StateFlow<TodayState> = state.today

    /** Past days read from Health Connect so far; grows as the Week tab pages back. Collect it to recompose. */
    val past: StateFlow<Map<LocalDate, PastDay>> = state.past
    val needsFirstRun: StateFlow<Boolean> = state.needsFirstRun

    /** The last failure, for the UI to show once as a snackbar with Retry. The UI calls [clearError] after showing it. */
    val error: StateFlow<String?> = state.error

    /** True when a refresh failed and there is still no model to show: screens show an error with Retry, not a skeleton. */
    val loadFailed: StateFlow<Boolean> = state.loadFailed

    /** True while a refresh (which includes the Health Connect sync) is running; drives "Syncing\u2026" and the Sync now button. */
    val syncing: StateFlow<Boolean> = loader.syncing

    fun clearError() { state.error.value = null }

    /** Tells the user [message] as a snackbar, for failures only the Activity sees (a missing app, a refused permission). */
    fun report(message: String) { state.error.value = message }

    /** The clock now, for callers that turn "minutes ago" into a time. */
    fun now(): Instant = container.clock.instant()

    /** Milliseconds on a clock that only moves forward; tests replace it. */
    internal var monotonicMs: () -> Long by loader::monotonicMs

    fun refresh() = loader.refresh()

    /** The Sync now button: the same read as pull to refresh, always run (never skipped as recent). */
    fun syncNow() = loader.refresh()
    fun refreshOnResume() = loader.refreshOnResume()
    fun refreshIfStale() = loader.refreshIfStale()
    fun refreshLocal() = loader.refreshLocal()
    fun leftForOtherApp() = loader.leftForOtherApp()
    fun loadWeek(weekOf: LocalDate) = loader.loadWeek(weekOf)
    fun loadRecent(days: Int = RECENT_DAYS) = loader.loadRecent(days)

    // ---- coffee, water and answers ----

    /** Water entries Health Connect has not taken yet; each refresh tries them again. */
    val unsyncedWater: StateFlow<Set<WaterEntry>> = state.unsyncedWater

    fun logCoffeeState(): LogCoffeeState = coffee.logCoffeeState()
    fun logCoffee(mg: Int, at: Instant = now(), onResult: ((CoffeeLog) -> Unit)? = null) = coffee.logCoffee(mg, at, onResult)
    fun removeCoffee(dose: CaffeineDose): Boolean = coffee.removeCoffee(dose)
    fun restoreCoffee(dose: CaffeineDose): Boolean = coffee.restoreCoffee(dose)
    fun editCoffee(oldAtMs: Long, mg: Int, at: Instant): Boolean = coffee.editCoffee(oldAtMs, mg, at)
    fun logWater(ml: Int, at: Instant = now(), onResult: ((WaterLog) -> Unit)? = null) = water.logWater(ml, at, onResult)
    fun removeWater(entry: WaterEntry): Boolean = water.removeWater(entry)
    fun editWater(old: WaterEntry, ml: Int, at: Instant): Boolean = water.editWater(old, ml, at)
    fun checkIn(rating: Int): Boolean = answers.checkIn(rating)
    fun answerSleepCheck(asleepMin: Int): Boolean = answers.answerSleepCheck(asleepMin)

    // ---- sessions ----

    val live: StateFlow<LiveSnapshot?> = sessions.live
    internal val hrBuffer: HrBuffer get() = sessions.hrBuffer

    /** HR read per session id for sessions before today; collect it to recompose the after screen. */
    val sessionHr: StateFlow<Map<String, List<HrSample>>> = sessions.sessionHr

    /** Steps counted during a session, by session id; collect it to recompose the live and after screens. */
    val sessionSteps: StateFlow<Map<String, Int>> = sessions.sessionSteps

    fun startSession(a: Activity): Boolean = sessions.startSession(a)
    fun pauseSession() = container.session.pause()
    fun resumeSession() = container.session.resume()
    fun endSession() = sessions.endSession()
    fun undoEnd() = sessions.undoEnd()
    fun discardSession() = sessions.discardSession()
    fun deleteSession(id: String) = sessions.deleteSession(id)
    fun canDeleteSession(id: String): Boolean = sessions.canDeleteSession(id)
    fun changeActivity(id: String, a: Activity) = sessions.changeActivity(id, a)
    fun loadSessionSteps(sessionId: String) = sessions.loadSessionSteps(sessionId)
    fun loadSessionHr(sessionId: String) = sessions.loadSessionHr(sessionId)
    fun liveState(): LiveSessionState? = sessions.liveState()
    fun liveStartedLabel(): String? = sessions.liveStartedLabel()
    fun meditationHr(): Pair<List<Int>, Int?> = sessions.meditationHr()
    fun after(sessionId: String): AfterState? = sessions.after(sessionId)

    // ---- the day's moments ----

    /** Today's moments for the review screen; null until loaded. */
    val review: StateFlow<ReviewState?> = reviews.review

    /** Today's stress score, found from the same moments as the review; null until the first read. */
    val stress: StateFlow<StressUi?> = reviews.stress

    /** Test seams for the two pure steps; the real objects by default. */
    internal var momentsFn by reviews::momentsFn
    internal var reviewFn by reviews::reviewFn

    fun loadReview() = reviews.loadReview()
    fun labelMoment(key: String, label: MomentLabel?) = reviews.labelMoment(key, label)

    // ---- the Trends tab ----

    val trends: StateFlow<TrendsUi?> = trendsTab.trends
    val overview: StateFlow<OverviewUi?> = trendsTab.overview
    val planCheck: StateFlow<PlanCheckUi?> = trendsTab.planCheck
    val habits: StateFlow<HabitsUi?> = trendsTab.habits

    /** The focus chosen for this week, on the overview or in Your week; null with none or when it was for an earlier week. */
    val weekFocus: StateFlow<FocusTopic?> = trendsTab.weekFocus

    fun setHabits(date: LocalDate, habits: Set<Habit>?) = trendsTab.setHabits(date, habits)
    fun setWeekFocus(topic: FocusTopic?) {
        val before = weekFocus.value
        trendsTab.setWeekFocus(topic)
        // the strap focus is a reminder: the day is rebuilt so it is set, or taken back, at once
        if (topic == FocusTopic.STRAP || before == FocusTopic.STRAP) refreshLocal()
    }

    // ---- the profile and settings ----

    /** The saved profile. Updated on the same frame as [saveProfile], before any refresh, so settings rows react to one tap. */
    val profile: StateFlow<Profile?> = state.profile

    /** The appearance preference; the Activity collects it so a tap on Light/Dark/System applies immediately. */
    val theme: StateFlow<ThemePref> = state.theme

    fun saveProfile(p: Profile): Boolean = profiles.saveProfile(p)
    fun setTheme(t: ThemePref) = profiles.setTheme(t)
    fun enableWindDownReminder(): Boolean = profiles.enableWindDownReminder()
    fun setEveningReview(on: Boolean) = profiles.setEveningReview(on)
    fun setHabitLog(on: Boolean) = profiles.setHabitLog(on)
    fun setSleepGoal(bed: LocalTime?, wake: LocalTime?) = profiles.setSleepGoal(bed, wake)
    fun settings(): SettingsState = profiles.settings()
    fun healthConnect(granted: Set<String>, mindfulness: Boolean = true, hc: HcAvailability? = null, background: Boolean = false): HealthConnectState =
        profiles.healthConnect(granted, mindfulness, hc, background)

    // ---- backup and history import ----

    /** The backup JSON (see [io.github.srejitk.elio.data.Backup]); null when this store cannot export. Call off the main thread. */
    fun exportBackup(): String? = container.store.exportBackup(container.clock.millis())

    /**
     * Merges a backup in and refreshes, so restored settings and history show at once. Throws
     * [io.github.srejitk.elio.data.BackupException] for a file that is not a backup. Call off the main thread.
     */
    fun importBackup(text: String): BackupResult =
        container.store.importBackup(text).also { trendsTab.reloadHabits(); refresh() }

    /** True while [importFullHistory] is running; drives the row's progress line and disabled state. */
    val historyBackfillRunning: StateFlow<Boolean> = history.historyBackfillRunning

    /** The oldest date imported so far in the running (or last) backfill; null before one has run. */
    val historyBackfillProgress: StateFlow<LocalDate?> = history.historyBackfillProgress

    /** True once a backfill has saved at least one resume point (not necessarily finished to the earliest date). */
    val historyBackfillStarted: StateFlow<Boolean> = history.historyBackfillStarted
    fun importFullHistory() = history.importFullHistory()

    // ---- detail screens ----

    fun energy(): EnergyState? = screens.energy()
    fun why(): WhyState? = screens.why()
    fun windDown(): WindDownState? = screens.windDown()
    fun sleep(): SleepState? = screens.sleep()
    fun stages(): StagesState? = screens.stages()
    fun regularity(): RegularityState? = screens.regularity()
    fun body(): BodyState? = screens.body()
    fun hrv(): SeriesDetailState? = screens.hrv()
    fun vo2(): SeriesDetailState? = screens.vo2()
    fun details(): DetailsStates? = screens.details()
    fun firstRunExtras(): FirstRunExtras = screens.firstRunExtras()
    fun yourWeek(): YourWeekUi? = screens.yourWeek()
    fun week(weekOf: LocalDate? = null): WeekState? = screens.week(weekOf)
    fun day(date: LocalDate): DayDetailState? = screens.day(date)
}

/** Where Meditation came from decides its finished button: from wind-down it goes back there. */
internal fun meditationDoneLabel(previousRoute: String?): String = if (previousRoute == "winddown") "Back to wind-down" else "Back to Now"
