package io.github.srejitk.elio.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.srejitk.elio.data.FocusTopic
import io.github.srejitk.elio.data.HcAvailability
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.WaterEntry
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.session.SessionService
import io.github.srejitk.elio.ui.components.Cue
import io.github.srejitk.elio.ui.components.DrawInGate
import io.github.srejitk.elio.ui.components.ElioNavBar
import io.github.srejitk.elio.ui.components.ElioScaffold
import io.github.srejitk.elio.ui.components.ErrorState
import io.github.srejitk.elio.ui.components.Feedback
import io.github.srejitk.elio.ui.components.LoadingView
import io.github.srejitk.elio.ui.components.LocalFeedback
import io.github.srejitk.elio.ui.components.LocalSceneFrame
import io.github.srejitk.elio.ui.components.SceneFrame
import io.github.srejitk.elio.ui.components.SoundPlayer
import io.github.srejitk.elio.ui.components.TAB_SCENE_H
import io.github.srejitk.elio.ui.components.plainError
import io.github.srejitk.elio.ui.components.rememberFeedback
import io.github.srejitk.elio.ui.components.rememberReveal
import io.github.srejitk.elio.ui.components.sceneShift
import io.github.srejitk.elio.ui.screens.after.AfterScreen
import io.github.srejitk.elio.ui.screens.details.DetailsActions
import io.github.srejitk.elio.ui.screens.details.DetailsRoute
import io.github.srejitk.elio.ui.screens.energy.LogCoffeeSheet
import io.github.srejitk.elio.ui.screens.energy.coffeeLogged
import io.github.srejitk.elio.ui.screens.energy.coffeeRemoved
import io.github.srejitk.elio.ui.screens.firstrun.FirstRunScreen
import io.github.srejitk.elio.ui.screens.habits.HabitsScreen
import io.github.srejitk.elio.ui.screens.meditation.MeditationScreen
import io.github.srejitk.elio.ui.screens.plancheck.PlanCheckScreen
import io.github.srejitk.elio.ui.screens.session.LiveSessionScreen
import io.github.srejitk.elio.ui.screens.settings.HealthConnectScreen
import io.github.srejitk.elio.ui.screens.settings.SettingsDetailScreen
import io.github.srejitk.elio.ui.screens.settings.SettingsScreen
import io.github.srejitk.elio.ui.screens.settings.SleepGoalDialog
import io.github.srejitk.elio.ui.screens.today.TodayScreen
import io.github.srejitk.elio.ui.screens.today.waterLogged
import io.github.srejitk.elio.ui.screens.today.waterRemoved
import io.github.srejitk.elio.ui.screens.trends.OverviewScreen
import io.github.srejitk.elio.ui.screens.trends.TrendsScreen
import io.github.srejitk.elio.ui.screens.week.DayDetailScreen
import io.github.srejitk.elio.ui.screens.why.WhyScreen
import io.github.srejitk.elio.ui.screens.winddown.WindDownScreen
import io.github.srejitk.elio.ui.screens.you.YouScreen
import io.github.srejitk.elio.ui.screens.yourweek.YourWeekScreen
import io.github.srejitk.elio.ui.state.ActivityMeterUi
import io.github.srejitk.elio.ui.state.CoffeeLog
import io.github.srejitk.elio.ui.state.DetailMetric
import io.github.srejitk.elio.ui.state.FirstRunState
import io.github.srejitk.elio.ui.state.FirstRunStep
import io.github.srejitk.elio.ui.state.FocusKind
import io.github.srejitk.elio.ui.state.GoalChime
import io.github.srejitk.elio.ui.state.GoalChimeStore
import io.github.srejitk.elio.ui.state.NowAction
import io.github.srejitk.elio.ui.state.OverviewLane
import io.github.srejitk.elio.ui.state.SyncNoteStore
import io.github.srejitk.elio.ui.state.WaterLog
import io.github.srejitk.elio.ui.state.WeekBuilder
import io.github.srejitk.elio.ui.state.WhyState
import io.github.srejitk.elio.ui.state.toDose
import io.github.srejitk.elio.ui.state.withoutSyncNote
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioMotion
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.MotionTokens
import io.github.srejitk.elio.widget.PendingWidgetAction
import io.github.srejitk.elio.widget.WidgetAction
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** Things only an Activity can do. Defaults make the host usable in tests. */
class HostEnv(
    val granted: Set<String> = emptySet(),
    /** Whether this Health Connect can take mindfulness sessions; the page hides their permissions when not. */
    val mindfulness: Boolean = true,
    val requestHc: () -> Unit = {},
    val openZepp: () -> Unit = {},
    val openHealthConnect: () -> Unit = {},
    /** Asks for runtime permissions on the first session, then runs the block. */
    val beforeStart: (proceed: () -> Unit) -> Unit = { it() },
    /** Sets a one-off nap reminder at the given time. False when notifications are not allowed. */
    val scheduleNap: (Instant) -> Boolean = { false },
    /** Whether Health Connect is on this phone; [requestHc] opens its Play page instead of asking when it is not. */
    val hc: HcAvailability = HcAvailability.AVAILABLE,
    /** Counts the times the Health Connect permission request has come back, so first run can wait for the answer. */
    val hcAnswers: Int = 0,
    /** Asks for notification permission when Android needs it and it is not granted yet; otherwise does nothing. */
    val askNotifications: () -> Unit = {},
    /** Saves a backup through the system file picker, then reports one plain line ("Backup saved."). Null: not offered. */
    val exportData: (((String) -> Unit) -> Unit)? = null,
    /** Picks a backup file and merges it in, then reports what it restored. Null: not offered. */
    val importData: (((String) -> Unit) -> Unit)? = null,
    /** A screen a notification asked for ("review", "winddown", "week"); null when none. */
    val pendingRoute: String? = null,
    /** Tells the Activity the pending route was handled, so a rotation does not navigate twice. */
    val consumeRoute: () -> Unit = {},
    /** Whether this Health Connect can grant reading in the background; the page offers it when not yet allowed. */
    val background: Boolean = false,
)

/** The three tabs, in pager order: Now, Trends, You. They are pages of the one "today" destination, not routes of their own. */
private val TABS = listOf("Now", "Trends", "You")

/**
 * Shows [value] once there is one. With no model yet: the loading skeleton, or an error with Retry when the last
 * refresh failed. With a model but no [value] (the thing asked for does not exist) it shows nothing.
 */
@Composable
private fun <T> LoadGate(value: T?, hasModel: Boolean, failed: Boolean, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when {
        value != null -> content(value)
        hasModel -> Unit
        failed -> ErrorState("Couldn't load your data.", onRetry)
        else -> LoadingView()
    }
}

@Composable
fun ElioNavHost(vm: MainViewModel, env: HostEnv = HostEnv()) {
    val nav = rememberNavController()
    val needsFirstRun by vm.needsFirstRun.collectAsStateWithLifecycle()
    val todayRead by vm.today.collectAsStateWithLifecycle()
    val model by vm.model.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()

    // Getters below read the latest model and live snapshot; these keys make them recompose.
    @Suppress("UNUSED_VARIABLE") val keys = model to live
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val failed by vm.loadFailed.collectAsStateWithLifecycle()
    val hasModel = model != null
    val error by vm.error.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val unsyncedWater by vm.unsyncedWater.collectAsStateWithLifecycle()
    val onHome = route == "today" || (route == null && !needsFirstRun)
    val ctx = LocalContext.current
    val off = remember(ctx) { io.github.srejitk.elio.ui.theme.ElioMotion.animationsOff(ctx) }
    val pager = rememberPagerState { TABS.size }
    val scope = rememberCoroutineScope()
    val gate = remember { DrawInGate() }
    val snackbar = remember { SnackbarHostState() }
    val profileNow by vm.profile.collectAsStateWithLifecycle()
    val soundsOn by rememberUpdatedState(profileNow?.sounds ?: true)
    val player = remember(ctx) { SoundPlayer(ctx) }
    DisposableEffect(player) { onDispose { player.release() } }
    val feedback = rememberFeedback(snackbar, scope, sounds = { player.play(it, soundsOn) })
    // The week's active-minutes goal chimes once per week, when this week's meter first reaches it.
    val goalStore = remember(ctx) { GoalChimeStore(ctx) }
    val thisWeek = if (model != null) vm.week(null) else null
    LaunchedEffect(thisWeek?.activity?.minutes, thisWeek?.monday) {
        chimeGoalOnce(thisWeek?.activity, thisWeek?.monday, goalStore, feedback)
    }
    // "Not now" on the background-sync note puts it away for the day
    val syncNotes = remember(ctx) { SyncNoteStore(ctx) }
    var syncNoteHidden by remember { mutableStateOf(syncNotes.hiddenOn()) }
    val modelDay = model?.snapshot?.date
    val today = if (syncNoteHidden != null && (modelDay == null || syncNoteHidden == modelDay)) todayRead.withoutSyncNote() else todayRead
    // the sleep goal chosen in First run; saved with the profile once it exists
    var goalBedMin by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(-1) }
    var goalWakeMin by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(-1) }
    // A failure shows once, in plain words, with Retry; the model keeps working underneath.
    LaunchedEffect(error) {
        error?.let { feedback.reject(); feedback.show(plainError(it), "Retry", vm::refresh); vm.clearError() }
    }
    BackHandler(enabled = onHome && pager.currentPage != 0) { scope.launch { pager.animateScrollToPage(0) } }
    // saved: a rotation must not close the coffee sheet mid-choice
    var coffeeSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var coffeeLoggedTick by remember { mutableIntStateOf(0) }
    var lastWaterEntry by remember { mutableStateOf<WaterEntry?>(null) }
    var lastCoffeeDose by remember { mutableStateOf<CaffeineDose?>(null) }
    var goalDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var backupDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var step by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(FirstRunStep.WELCOME) }
    // the answer count when Allow was tapped (-1: not waiting), and whether that answer fell short
    var hcAskedAt by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(-1) }
    var hcDenied by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val hcAllowed = env.granted.containsAll(io.github.srejitk.elio.data.HealthConnectSource.REQUIRED)
    // First run moves on only once Android has answered: on to the profile when allowed, a plain note when not.
    LaunchedEffect(env.hcAnswers, hcAllowed) {
        if (hcAskedAt < 0 || env.hcAnswers <= hcAskedAt) return@LaunchedEffect
        hcAskedAt = -1
        if (hcAllowed) { hcDenied = false; if (step == FirstRunStep.HEALTH_CONNECT) step = FirstRunStep.PROFILE } else hcDenied = true
    }
    val med = rememberMeditationTimer()
    LaunchedEffect(med.running) {
        if (med.tick()) { feedback.confirm(); feedback.cue(Cue.BELL) }
    }
    // the first heart rate of the sit is what the finish line compares against
    LaunchedEffect(med.running, live?.bpm) { med.noteHr(live?.bpm) }

    // The gear on Now opens the You tab (Settings itself is one row of it).
    val openSettings: () -> Unit = { scope.launch { pager.animateScrollToPage(TABS.indexOf("You")) }; Unit }
    val openAllSettings = { nav.navigate("settings") { launchSingleTop = true }; Unit }
    val start = if (needsFirstRun) "firstrun" else "today"
    fun back() { nav.popBackStack() }
    fun startSession(a: Activity) {
        if (a == Activity.MEDITATION) { med.reset(); nav.navigate("meditation") { launchSingleTop = true }; return }
        env.beforeStart { if (vm.startSession(a)) { feedback.cue(Cue.SESSION_START); nav.navigate("session") { launchSingleTop = true } } }
    }

    // A widget button was tapped: act once the app is open, but never during first run. Start while a session is running
    // (the 5 s undo window after End does not count) goes to that session; SessionController.start would replace it.
    val widgetTap by PendingWidgetAction.pending.collectAsStateWithLifecycle()
    LaunchedEffect(widgetTap, needsFirstRun) {
        if (widgetTap == null) return@LaunchedEffect
        if (needsFirstRun) { PendingWidgetAction.clear(); return@LaunchedEffect }
        when (val action = PendingWidgetAction.take(System.currentTimeMillis())) {
            null -> Unit
            WidgetAction.Coffee -> coffeeSheet = true
            is WidgetAction.Start -> {
                val running = vm.live.value?.takeIf { it.session.end == null }
                when {
                    running == null -> startSession(action.activity)
                    running.session.activity == Activity.MEDITATION -> nav.navigate("meditation") { launchSingleTop = true }
                    else -> nav.navigate("session") { launchSingleTop = true }
                }
            }
        }
    }

    // A notification asked for a screen: go once the model is there, never during first run, ignore unknown names.
    LaunchedEffect(env.pendingRoute, hasModel, needsFirstRun, entry != null) {
        val wanted = env.pendingRoute ?: return@LaunchedEffect
        when {
            needsFirstRun || (wanted !in listOf("review", "winddown", "week", "session") && !isDayRoute(wanted) && !wanted.startsWith("after/") && wanted !in listOf("sleep", "energy")) -> env.consumeRoute()
            // the Tonight and Coffee widgets open their Details
            wanted == "sleep" || wanted == "energy" -> if (hasModel && entry != null) { nav.navigate(wanted) { launchSingleTop = true }; env.consumeRoute() }
            // the live session's notification: back to the session while it runs, else Now
            wanted == "session" -> if (hasModel && entry != null) {
                if (live != null) nav.navigate("session") { launchSingleTop = true }
                env.consumeRoute()
            }
            // a finished session's notification opens its summary
            wanted.startsWith("after/") -> if (hasModel && entry != null) { nav.navigate(wanted) { launchSingleTop = true }; env.consumeRoute() }
            isDayRoute(wanted) -> if (hasModel && entry != null) { nav.navigate(wanted) { launchSingleTop = true }; env.consumeRoute() }
            wanted == "winddown" -> if (hasModel) { nav.navigate("winddown") { launchSingleTop = true }; env.consumeRoute() }
            // the weekly notification opens the Your week screen
            wanted == "week" -> if (hasModel && entry != null) {
                nav.navigate("yourweek") { launchSingleTop = true }
                env.consumeRoute()
            }
            hasModel && entry != null -> { nav.navigate("review") { launchSingleTop = true }; env.consumeRoute() }
        }
    }

    CompositionLocalProvider(LocalFeedback provides feedback, LocalAnimationsOff provides off) {
        ElioScaffold(
            // Every tab draws its own header with a Settings gear. The scaffold bar stays only
            // while nothing is loaded, so the gear is always reachable.
            title = if (onHome && !hasModel) TABS[pager.currentPage] else null,
            snackbarHostState = snackbar,
            onSettings = if (onHome && !hasModel) openAllSettings else null,
            bottomBar = if (onHome) ({
                ElioNavBar(
                    pager.currentPage,
                    { i -> if (i != pager.currentPage) feedback.tick(); scope.launch { if (off) pager.scrollToPage(i) else pager.animateScrollToPage(i, animationSpec = ElioMotion.spatial()) } },
                    Modifier.navigationBarsPadding().testTag("navBar"),
                )
            }) else null,
        ) {
            NavHost(
                nav, startDestination = start,
                enterTransition = { NavMotion.enter(initialState.destination.route, targetState.destination.route, off, dayDir(initialState, targetState)) },
                exitTransition = { NavMotion.exit(initialState.destination.route, targetState.destination.route, off, dayDir(initialState, targetState)) },
                popEnterTransition = { NavMotion.popEnter(initialState.destination.route, targetState.destination.route, off) },
                popExitTransition = { NavMotion.popExit(initialState.destination.route, targetState.destination.route, off) },
            ) {
                composable("firstrun") {
                    FirstRunScreen(
                        FirstRunState(step, hcAllowed, null, null, null, env.hc, hcDenied),
                        onNext = { step = if (step == FirstRunStep.WELCOME) FirstRunStep.HEALTH_CONNECT else FirstRunStep.PROFILE },
                        // with Health Connect missing this opens its Play page; the step stays until it is there
                        onAllowHc = { if (env.hc == HcAvailability.AVAILABLE) hcAskedAt = env.hcAnswers; env.requestHc() },
                        onBack = { step = if (step == FirstRunStep.PROFILE) FirstRunStep.HEALTH_CONNECT else FirstRunStep.WELCOME },
                        // Sleep and Ready live in the screen after About you; the profile is saved once, at the end
                        onProfile = { age, male, kg ->
                            vm.saveProfile(Profile(age, male, kg))
                            if (goalBedMin >= 0) vm.setSleepGoal(java.time.LocalTime.ofSecondOfDay(goalBedMin * 60L), java.time.LocalTime.ofSecondOfDay(goalWakeMin * 60L))
                        },
                        extras = vm.firstRunExtras(),
                        onSleep = { alarm, needMin ->
                            val bed = alarm.minusMinutes(needMin.toLong())
                            goalBedMin = bed.hour * 60 + bed.minute
                            goalWakeMin = alarm.hour * 60 + alarm.minute
                            vm.setSleepGoal(bed, alarm)
                        },
                        onDone = {
                            // nudges are on by default; on Android 13+ none can show until notifications are allowed
                            nav.navigate("today") { launchSingleTop = true; popUpTo("firstrun") { inclusive = true } }
                            env.askNotifications()
                        },
                    )
                }
                composable("today") {
                    // Now, Trends and You are pages of one pager: swipe or use the nav bar, they stay in sync.
                    LaunchedEffect(model) { vm.loadRecent() }
                    val overview by vm.overview.collectAsStateWithLifecycle()
                    val planCheck by vm.planCheck.collectAsStateWithLifecycle()
                    val weekFocus by vm.weekFocus.collectAsStateWithLifecycle()
                    val habits by vm.habits.collectAsStateWithLifecycle()
                    val settingsState = vm.settings()
                    val bodyState = vm.body()
                    var pagerW by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    val widthPx = pagerW.toFloat()
                    // the Now page tints through the day; with animations off it snaps
                    val dark = ElioTheme.colors.base == EbColors.Dark.base
                    val tint by animateColorAsState(ColorMath.nowTint(today.nowMin / 60f, dark), if (off) snap() else tween(MotionTokens.PAGE_TINT_MS), label = "nowTint")
                    val onAction: (NowAction) -> Unit = { a ->
                        when (a) {
                            NowAction.START_WALK -> startSession(Activity.WALK)
                            NowAction.START_SESSION -> startSession(today.hero?.activity ?: Activity.WALK)
                            NowAction.BACK_TO_SESSION -> nav.navigate("session") { launchSingleTop = true }
                            NowAction.WIND_DOWN -> nav.navigate("winddown") { launchSingleTop = true }
                            NowAction.LOG_COFFEE -> coffeeSheet = true
                            NowAction.OPEN_ZEPP -> env.openZepp()
                            NowAction.ALLOW_SYNC -> nav.navigate("hc") { launchSingleTop = true }
                            NowAction.REFRESH -> vm.refresh()
                            NowAction.HIDE_SYNC_NOTE -> model?.snapshot?.date?.let { syncNotes.hide(it); syncNoteHidden = it }
                            NowAction.STAYED_UP -> vm.answerSleepCheck(0)
                            // the minutes were saved by onSlept just before
                            NowAction.SLEPT, NowAction.NONE -> Unit
                        }
                    }
                    Column(Modifier.fillMaxSize()) {
                        HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f).onSizeChanged { pagerW = it.width }.testTag("pager"), key = { it }) { page ->
                            val settled = !pager.isScrollInProgress && pager.currentPage == page
                            // Coarse identity: draw once per session.
                            val pending = remember(settled) { gate.pending(page, Unit) }
                            val play = settled && pending
                            val hold = !settled && pending
                            LaunchedEffect(play) { if (play) gate.markPlayed(page, Unit) }
                            val reveal = rememberReveal(play, off, hold)
                            val frame = SceneFrame(
                                TAB_SCENE_H, fadeBottom = true,
                                shiftX = { sceneShift(page, pager.currentPage, pager.currentPageOffsetFraction, widthPx) },
                                reveal = { reveal.value },
                            )
                            CompositionLocalProvider(LocalSceneFrame provides frame) {
                                when (page) {
                                    0 -> Box(Modifier.fillMaxSize().background(tint)) {
                                        if (!hasModel && failed) ErrorState("Couldn't load your data.", vm::refresh) else TodayScreen(
                                            today, onWhy = { nav.navigate("why") { launchSingleTop = true } }, onSleep = { nav.navigate("sleep") { launchSingleTop = true } },
                                            onEnergy = { nav.navigate("energy") { launchSingleTop = true } },
                                            onRow = { id -> if (live?.session?.id == id) nav.navigate("session") { launchSingleTop = true } else nav.navigate("after/$id") { launchSingleTop = true } },
                                            onStart = ::startSession, onOpenZepp = env.openZepp, onRefresh = vm::refresh,
                                            stress = vm.stress.collectAsStateWithLifecycle().value,
                                            onLogCoffee = { coffeeSheet = true },
                                            habits = habits?.yesterday?.takeIf { profileNow?.habitLog != false },
                                            onHabits = { set -> habits?.let { vm.setHabits(it.yesterday.date, set) } },
                                            onOpenHabits = { nav.navigate("habits") { launchSingleTop = true } },
                                            onReview = if (hasModel) ({ nav.navigate("review") { launchSingleTop = true } }) else null,
                                            onAddWater = { ml ->
                                                val at = vm.now()
                                                val entry = WaterEntry(at, ml)
                                                lastWaterEntry = entry
                                                vm.logWater(ml, at) { r ->
                                                    if (r is WaterLog.Saved) lastWaterEntry = r.entry
                                                    else if (r is WaterLog.Failed && lastWaterEntry == entry) lastWaterEntry = null
                                                    feedback.waterLogged(r) { e -> vm.removeWater(e) }
                                                }
                                            },
                                            onAddWaterAt = { ml, atMs ->
                                                val now = vm.now()
                                                val at = Instant.ofEpochMilli(atMs)
                                                val entry = WaterEntry(minOf(at, now), ml)
                                                lastWaterEntry = entry
                                                vm.logWater(ml, at) { r ->
                                                    if (r is WaterLog.Saved) lastWaterEntry = r.entry
                                                    else if (r is WaterLog.Failed && lastWaterEntry == entry) lastWaterEntry = null
                                                    feedback.waterLogged(r) { e -> vm.removeWater(e) }
                                                }
                                            },
                                            onUndoWater = { lastWaterEntry?.let { if (vm.removeWater(it)) lastWaterEntry = null } },
                                            onUndoCoffee = { lastCoffeeDose?.let { if (vm.removeCoffee(it)) lastCoffeeDose = null } },
                                            coffeeLoggedTick = coffeeLoggedTick,
                                            onEditWater = { e, ml, atMs -> vm.editWater(WaterEntry(Instant.ofEpochMilli(e.atMs), e.ml), ml, Instant.ofEpochMilli(atMs)) },
                                            onRemoveWater = { e ->
                                                val old = WaterEntry(Instant.ofEpochMilli(e.atMs), e.ml)
                                                if (vm.removeWater(old)) feedback.waterRemoved(old) { vm.logWater(it.ml, it.at) }
                                            },
                                            unsyncedWater = unsyncedWater.map { it.at.toEpochMilli() }.toSet(),
                                            onStayedUp = { vm.answerSleepCheck(0) },
                                            onSlept = { min -> vm.answerSleepCheck(min) },
                                            onSettings = openSettings,
                                            onAction = onAction,
                                            background = androidx.compose.ui.graphics.Color.Transparent,
                                        )
                                    }
                                    1 -> LoadGate(overview, hasModel, failed, vm::refresh) {
                                        OverviewScreen(
                                            it, weekFocus,
                                            habits = habits,
                                            onHabits = { nav.navigate("habits") { launchSingleTop = true } },
                                            onFocus = { topic -> vm.setWeekFocus(topic); if (topic != null) feedback.confirm() },
                                            onTodayPlan = { scope.launch { pager.animateScrollToPage(TABS.indexOf("Now")) } },
                                            onSleepGoal = { goalDialog = true },
                                            onLane = { lane ->
                                                val route = when (lane) {
                                                    OverviewLane.COFFEE -> "energy"
                                                    OverviewLane.SLEEP -> "sleep"
                                                    OverviewLane.RECOVERY -> "hrv"
                                                    OverviewLane.ACTIVITY -> "charts"
                                                }
                                                nav.navigate(route) { launchSingleTop = true }
                                            },
                                            onAllCharts = { nav.navigate("charts") { launchSingleTop = true } },
                                            plan = planCheck,
                                            onPlan = { nav.navigate("plancheck") { launchSingleTop = true } },
                                        )
                                    }
                                    else -> LoadGate(bodyState, hasModel, failed, vm::refresh) { body ->
                                        YouScreen(
                                            settingsState, body,
                                            onOpen = { k ->
                                                when (k) {
                                                    "sleepGoal" -> goalDialog = true
                                                    "backup" -> if (env.exportData != null || env.importData != null) backupDialog = true else nav.navigate("settings") { launchSingleTop = true }
                                                    "settings" -> nav.navigate("settings") { launchSingleTop = true }
                                                    "hc" -> nav.navigate("hc") { launchSingleTop = true }
                                                    else -> nav.navigate("settings/$k") { launchSingleTop = true }
                                                }
                                            },
                                            onAppearance = { nav.navigate("settings/appearance") { launchSingleTop = true } },
                                            onOpenZepp = env.openZepp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                composable("habits") {
                    val habits by vm.habits.collectAsStateWithLifecycle()
                    LoadGate(habits, hasModel, failed, vm::refresh) { HabitsScreen(it, vm::setHabits, ::back) }
                }
                composable("charts") {
                    LaunchedEffect(model) { vm.loadRecent() }
                    val trends by vm.trends.collectAsStateWithLifecycle()
                    LoadGate(trends, hasModel, failed, vm::refresh) {
                        TrendsScreen(
                            it, ::back,
                            onReview = { nav.navigate("yourweek") { launchSingleTop = true } },
                            onSleep = { nav.navigate("sleep") { launchSingleTop = true } },
                            onDay = { d -> nav.navigate("day/$d") { launchSingleTop = true } },
                            onDetails = { nav.navigate("sleep") { launchSingleTop = true } },
                        )
                    }
                }
                composable("plancheck") {
                    val planCheck by vm.planCheck.collectAsStateWithLifecycle()
                    LoadGate(planCheck, hasModel, failed, vm::refresh) { PlanCheckScreen(it, ::back) }
                }
                composable("yourweek") {
                    // the two weeks before this one are what it reads
                    LaunchedEffect(model) { model?.snapshot?.date?.let { d -> vm.loadWeek(d.minusWeeks(1)); vm.loadWeek(d.minusWeeks(2)) } }
                    @Suppress("UNUSED_VARIABLE") val loaded = vm.past.collectAsStateWithLifecycle().value
                    val weekFocus by vm.weekFocus.collectAsStateWithLifecycle()
                    LoadGate(vm.yourWeek(), hasModel, failed, vm::refresh) {
                        // saved for the week; a sleep focus is the overview's too, and the strap one sets a reminder
                        val topic = if (it.focus.kind == FocusKind.STRAP) FocusTopic.STRAP else FocusTopic.SLEEP
                        YourWeekScreen(
                            it, onClose = { nav.popBackStack("today", false) },
                            onDetails = { nav.navigate("sleep") { launchSingleTop = true } },
                            onFocus = { vm.setWeekFocus(topic); if (topic == FocusTopic.STRAP) env.askNotifications() },
                            onUndoFocus = { vm.setWeekFocus(null) },
                            focusSet = weekFocus == topic,
                            onStart = { nav.popBackStack("today", false) },
                        )
                    }
                }
                composable("why") {
                    val route: (String) -> Unit = { r -> if (r in setOf("sleep", "hrv", "vo2", "stages", "regularity")) nav.navigate(r) { launchSingleTop = true } }
                    val why = vm.why()
                    // no model yet: the screen's own skeleton, or its calm retry when the last refresh failed
                    if (why != null) WhyScreen(why, ::back, route)
                    else if (!hasModel) WhyScreen(WhyState("", "", emptyList()), ::back, route, loading = !failed, error = failed, onRetry = vm::refresh)
                }
                for ((name, metric) in listOf(
                    "sleep" to DetailMetric.SLEEP, "stages" to DetailMetric.STAGES, "regularity" to DetailMetric.REGULARITY,
                    "hrv" to DetailMetric.HRV, "vo2" to DetailMetric.VO2, "energy" to DetailMetric.ENERGY,
                )) {
                    composable(name) {
                        @Suppress("UNUSED_VARIABLE") val loaded = vm.past.collectAsStateWithLifecycle().value
                        LaunchedEffect(model) { vm.loadRecent() }
                        LoadGate<io.github.srejitk.elio.ui.screens.details.DetailsStates>(vm.details(), hasModel, failed, vm::refresh) { st ->
                            DetailsRoute(metric, st, ::back, DetailsActions(
                                onRemind = {
                                    if (vm.enableWindDownReminder()) {
                                        env.askNotifications()
                                        feedback.confirm()
                                        val lead = io.github.srejitk.elio.data.WindDownCue.lead(vm.profile.value?.windDownLeadMin ?: 45)
                                        val rings = runCatching { java.time.LocalTime.parse(vm.windDown()?.bedtime).minusMinutes(lead.toLong()) }.getOrNull()
                                        feedback.show(if (rings == null) "Wind-down reminder on." else "Wind-down reminder on. It rings at %02d:%02d, $lead min before bed.".format(rings.hour, rings.minute))
                                    } else feedback.show("Couldn't turn the reminder on. Try again.")
                                },
                                onStartRun = { startSession(Activity.RUN) },
                                onLogCoffee = { coffeeSheet = true },
                                onCheckIn = { r -> vm.checkIn(r) },
                                // Picking a dip option only selects it; the pill acts on the selection.
                                onPrimary = { id ->
                                    val en = st.energy
                                    when (id) {
                                        null -> { coffeeSheet = true }
                                        "walk" -> startSession(Activity.WALK)
                                        else -> {
                                            val at = en?.dipAtMs?.let(Instant::ofEpochMilli)
                                            val label = at?.let { io.github.srejitk.elio.ui.theme.Format.time(it, java.time.ZoneId.systemDefault()) }
                                            when {
                                                at == null -> nav.navigate("winddown") { launchSingleTop = true }
                                                !at.isAfter(vm.now().plusSeconds(60)) ->
                                                    feedback.show("$label has passed. A 20-minute nap now still helps the dip.")
                                                env.scheduleNap(at) -> { feedback.confirm(); feedback.show("Nap reminder set for $label.") }
                                                else -> { env.askNotifications(); feedback.show("Allow notifications to get a nap reminder.") }
                                            }
                                        }
                                    }
                                },
                                onDeleteDose = { d ->
                                    if (vm.removeCoffee(d.toDose())) feedback.coffeeRemoved(d) { r -> vm.restoreCoffee(r.toDose()) }
                                },
                            ))
                        }
                    }
                }
                composable("session") {
                    var endedId by remember { mutableStateOf<String?>(null) }
                    fun toAfter() {
                        val id = endedId ?: return
                        endedId = null
                        nav.navigate("after/$id") { launchSingleTop = true; popUpTo("session") { inclusive = true } }
                    }
                    // End goes straight to the summary; its Undo bar covers the same few seconds the live screen's used to
                    LaunchedEffect(endedId) { if (endedId != null) toAfter() }
                    @Suppress("UNUSED_VARIABLE") val stepsLoaded = vm.sessionSteps.collectAsStateWithLifecycle().value
                    val liveId = live?.session?.id
                    // follow the walk's steps as the phone or watch reports them
                    LaunchedEffect(liveId) {
                        while (liveId != null) { vm.loadSessionSteps(liveId); kotlinx.coroutines.delay(15_000) }
                    }
                    LoadGate(vm.liveState(), hasModel, failed, vm::refresh) {
                        LiveSessionScreen(
                            it, vm::pauseSession, vm::resumeSession,
                            startedLabel = vm.liveStartedLabel(),
                            onEnd = { endedId = vm.live.value?.session?.id; vm.endSession(); feedback.cue(Cue.SESSION_END) },
                            onUndo = { endedId = null; vm.undoEnd() },
                            onBack = { if (endedId != null) toAfter() else back() },
                            onDiscard = {
                                endedId = null
                                vm.discardSession()
                                nav.popBackStack("today", false)
                            },
                            onRetryStrap = { SessionService.controllerProvider?.invoke()?.retryStrap() },
                        )
                    }
                }
                composable("after/{id}", listOf(navArgument("id") { type = NavType.StringType })) { e ->
                    val id = e.arguments?.getString("id").orEmpty()
                    // its summary is open: the notification pointing here has done its job
                    val ctx = LocalContext.current
                    LaunchedEffect(id) { io.github.srejitk.elio.session.SessionService.clearSummary(ctx, id) }

                    @Suppress("UNUSED_VARIABLE") val hrLoaded = vm.sessionHr.collectAsStateWithLifecycle().value

                    @Suppress("UNUSED_VARIABLE") val stepsLoaded = vm.sessionSteps.collectAsStateWithLifecycle().value
                    LaunchedEffect(id, model) { vm.loadSessionHr(id); vm.loadSessionSteps(id) }
                    // the session stays undoable until it is saved, a few seconds after End
                    val saved = live?.session?.takeIf { it.id == id && it.end != null } == null
                    var undoShown by remember(id) { mutableStateOf(true) }
                    LaunchedEffect(id) { kotlinx.coroutines.delay(5_000); undoShown = false }
                    val undoable = !saved && undoShown
                    val onDelete: (() -> Unit)? = if (vm.canDeleteSession(id)) {
                        { vm.deleteSession(id); nav.popBackStack("today", false) }
                    } else null
                    LoadGate(vm.after(id), hasModel, failed, vm::refresh) { st ->
                        val onChange: ((Activity) -> Unit)? = if (st.canChangeActivity) { a -> vm.changeActivity(id, a) } else null
                        Box(Modifier.fillMaxSize()) {
                            AfterScreen(
                                st, onDelete, onChange,
                                undoText = if (undoable) "Ended" else null,
                                onUndo = { vm.undoEnd(); nav.navigate("session") { launchSingleTop = true; popUpTo("after/$id") { inclusive = true } } },
                            ) { vm.refresh(); nav.popBackStack("today", false) }
                        }
                    }
                }
                composable("meditation") {
                    val hr = live?.bpm
                    val doneLabel = remember { meditationDoneLabel(nav.previousBackStackEntry?.destination?.route) }
                    val (sitBars, sitRest) = vm.meditationHr()
                    MeditationScreen(
                        WeekBuilder.meditation(med.total, med.left, med.hrStart, hr, med.ended, sitBars, sitRest),
                        onStart = { env.beforeStart { if (vm.startSession(Activity.MEDITATION)) { med.ended = false; med.running = true; feedback.cue(Cue.BELL) } } },
                        onEndEarly = { med.endEarly(); vm.endSession(); feedback.cue(Cue.BELL) },
                        onDone = { med.running = false; vm.endSession(); back() },
                        doneLabel = doneLabel,
                    )
                }
                composable("winddown") {
                    androidx.lifecycle.compose.LifecycleResumeEffect(hasModel) { // "Now" is as old as the model: rebuild one older than 15 minutes
                        if (hasModel) vm.refreshIfStale()
                        onPauseOrDispose { }
                    }
                    LoadGate(vm.windDown(), hasModel, failed, vm::refresh) {
                        WindDownScreen(it, { nav.navigate("meditation") { launchSingleTop = true } }, ::back,
                            { nav.navigate("settings/reminder") { launchSingleTop = true } }, onSetGoal = vm::setSleepGoal)
                    }
                }
                composable("review") {
                    val state by vm.review.collectAsStateWithLifecycle()
                    androidx.lifecycle.compose.LifecycleResumeEffect(hasModel) { // one load on entry or when the model arrives, one per later resume
                        if (hasModel) vm.loadReview()
                        onPauseOrDispose { }
                    }
                    val st = state
                    if (st == null) LoadingView() else io.github.srejitk.elio.ui.screens.review.ReviewScreen(
                        st, vm::labelMoment, env.openZepp,
                        { nav.navigate("winddown") { launchSingleTop = true } }, ::back,
                    )
                }
                composable("settings") {
                    val prof = vm.profile.collectAsStateWithLifecycle().value
                    val appCtx = androidx.compose.ui.platform.LocalContext.current
                    var strapLive by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(io.github.srejitk.elio.ble.StrapLog.enabled(appCtx)) }
                    SettingsScreen(vm.settings(), ::back, { k -> if (k == "hc") nav.navigate("hc") { launchSingleTop = true } else nav.navigate("settings/$k") { launchSingleTop = true } }, env.openZepp,
                        onSounds = { on -> prof?.let { vm.saveProfile(it.copy(sounds = on)) } },
                        onEveningReview = vm::setEveningReview,
                        onHabitLog = vm::setHabitLog,
                        onSleepGoal = vm::setSleepGoal,
                        strapLive = strapLive,
                        onStrapLive = { on ->
                            if (!on) { io.github.srejitk.elio.ble.StrapLog.setEnabled(appCtx, false); strapLive = false } else env.beforeStart {
                                // the permission sheet comes back even when refused; only turn on once Bluetooth is allowed
                                val ok = android.os.Build.VERSION.SDK_INT < 31 ||
                                    appCtx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (ok) { io.github.srejitk.elio.ble.StrapLog.setEnabled(appCtx, true); strapLive = true } else feedback.show("Allow Bluetooth for Elio to turn this on.")
                            }
                        },
                        onExport = env.exportData?.let { ex -> { ex { msg -> feedback.show(msg) } } },
                        onImport = env.importData?.let { im -> { im { msg -> feedback.show(msg) } } })
                }
                composable("settings/{kind}", listOf(navArgument("kind") { type = NavType.StringType })) { e ->
                    // the profile flow updates on the tap itself, so the selection and theme change on the same frame
                    @Suppress("UNUSED_VARIABLE") val prof = vm.profile.collectAsStateWithLifecycle().value
                    // turning a nudge or the wind-down reminder on is the moment to ask for notifications
                    SettingsDetailScreen(e.arguments?.getString("kind").orEmpty(), vm.settings(), { p ->
                        if (turnsNudgesOn(vm.profile.value, p)) env.askNotifications()
                        vm.saveProfile(p)
                    }, ::back)
                }
                composable("hc") {
                    val backfillRunning by vm.historyBackfillRunning.collectAsStateWithLifecycle()
                    val backfillProgress by vm.historyBackfillProgress.collectAsStateWithLifecycle()
                    val backfillStarted by vm.historyBackfillStarted.collectAsStateWithLifecycle()
                    HealthConnectScreen(
                        vm.healthConnect(env.granted, env.mindfulness, env.hc, env.background), env.requestHc, env.openHealthConnect, ::back, syncing, vm::syncNow,
                        // nothing older than 30 days can be read without the history permission
                        onImportHistory = if (io.github.srejitk.elio.data.HealthConnectSource.HISTORY in env.granted) vm::importFullHistory else null, historyBackfillRunning = backfillRunning,
                        historyBackfillProgress = backfillProgress, historyBackfillStarted = backfillStarted,
                    )
                }
                composable("day/{date}", listOf(navArgument("date") { type = NavType.StringType })) { e ->
                    val d = runCatching { LocalDate.parse(e.arguments?.getString("date")) }.getOrNull()

                    @Suppress("UNUSED_VARIABLE") val loaded = vm.past.collectAsStateWithLifecycle().value
                    LaunchedEffect(d) { d?.let(vm::loadWeek) }
                    val modelDate = model?.snapshot?.date
                    fun goDay(to: LocalDate) = nav.navigate("day/$to") { launchSingleTop = true; popUpTo("day/{date}") { inclusive = true } }
                    LoadGate(d?.let { vm.day(it) }, hasModel, failed, vm::refresh) {
                        DayDetailScreen(
                            it, ::back,
                            onSession = { id -> nav.navigate("after/$id") { launchSingleTop = true } },
                            onNight = { nav.navigate("sleep") { launchSingleTop = true } },
                            onDay = { x -> if (x != d) goDay(x) },
                            onToday = { nav.popBackStack("today", false) },
                            onPrev = { d?.let { x -> goDay(x.minusDays(1)) } },
                            onNext = { d?.let { x -> if (modelDate != null && x.isBefore(modelDate)) goDay(x.plusDays(1)) } },
                        )
                    }
                }
            }
        }
    }
    if (goalDialog) {
        val p = vm.settings().profile
        SleepGoalDialog(p.goalBed.takeIf { p.goalOn }, p.targetWake.takeIf { p.goalOn },
            { b, w -> vm.setSleepGoal(b, w); goalDialog = false }, { vm.setSleepGoal(null, null); goalDialog = false }, { goalDialog = false })
    }
    if (backupDialog) {
        AlertDialog(
            onDismissRequest = { backupDialog = false },
            title = { Text("Your data") },
            text = { Text("Sessions, coffee, water and settings, as one file.") },
            confirmButton = {
                env.exportData?.let { ex -> TextButton({ backupDialog = false; ex { msg -> feedback.show(msg) } }, Modifier.testTag("backup_export")) { Text("Export a backup") } }
            },
            dismissButton = {
                env.importData?.let { im -> TextButton({ backupDialog = false; im { msg -> feedback.show(msg) } }, Modifier.testTag("backup_import")) { Text("Import a backup") } }
            },
        )
    }
    // Log coffee opens from Today and from Energy and caffeine.
    if (coffeeSheet) {
        val doses = vm.energy()?.loggedToday.orEmpty()
        CompositionLocalProvider(LocalAnimationsOff provides off) {
            LogCoffeeSheet(
                vm.logCoffeeState(),
                { mg, ago ->
                    val now = vm.now()
                    val at = now.minusSeconds(ago * 60L)
                    val state = vm.logCoffeeState()
                    val dose = CaffeineDose(at.coerceIn(Instant.ofEpochMilli(state.dayStartMs), now), mg.toDouble())
                    lastCoffeeDose = dose
                    vm.logCoffee(mg, at) { r ->
                        when (r) {
                            is CoffeeLog.Saved -> {
                                lastCoffeeDose = r.dose
                                coffeeLoggedTick++
                            }
                            else -> if (lastCoffeeDose == dose) lastCoffeeDose = null
                        }
                        feedback.coffeeLogged(r) { d -> vm.removeCoffee(d) }
                    }
                    coffeeSheet = false
                },
                { coffeeSheet = false },
                now = { vm.now() },
                doses = doses,
                onEdit = { oldAtMs, mg, atMs ->
                    vm.editCoffee(oldAtMs, mg, Instant.ofEpochMilli(atMs))
                },
                onRemove = { atMs ->
                    doses.firstOrNull { it.atMs == atMs }?.let { d ->
                        if (vm.removeCoffee(d.toDose())) feedback.coffeeRemoved(d) { r -> vm.restoreCoffee(r.toDose()) }
                    }
                },
            )
        }
    }
}

/** True when [new] switches on a nudge or the wind-down reminder that [old] had off. */
internal fun turnsNudgesOn(old: Profile?, new: Profile): Boolean {
    if (old == null) return false
    return (old.nudgesOff - new.nudgesOff).isNotEmpty() || (new.windDownReminder && !old.windDownReminder)
}

/** Plays GOAL and remembers the week, once per week, when the meter has reached its goal. */
internal fun chimeGoalOnce(a: ActivityMeterUi?, monday: LocalDate?, store: GoalChimeStore, feedback: Feedback) {
    if (a == null || monday == null) return
    if (GoalChime.shouldChime(a.minutes, a.goal, monday, store.lastChimed())) {
        feedback.cue(Cue.GOAL)
        store.markChimed(monday)
    }
}

private fun dayDir(from: NavBackStackEntry, to: NavBackStackEntry): Int =
    NavMotion.lateralDirection(from.arguments?.getString("date"), to.arguments?.getString("date")).let { if (it == 0) 1 else it }

/** A "day/yyyy-MM-dd" route with a real date; anything else in an intent extra is dropped, not navigated to. */
internal fun isDayRoute(route: String): Boolean =
    route.startsWith("day/") && runCatching { java.time.LocalDate.parse(route.removePrefix("day/")) }.isSuccess
