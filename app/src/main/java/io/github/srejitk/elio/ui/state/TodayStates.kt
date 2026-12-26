package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.*
import kotlinx.serialization.Serializable

enum class Tone { NORMAL, ESTIMATED }

@Serializable data class Segment(val activity: Activity?, val pts: Int, val planned: Boolean)

@Serializable data class SessionRowUi(val id: String, val activity: Activity, val title: String, val subtitle: String, val pts: Int, val done: Boolean,
    /** False where a row has no screen to open (everyday activity on a past day). */
    val canOpen: Boolean = true)

@Serializable data class WindowUi(val kind: WindowKind, val label: String, val startX: Float, val endX: Float)

/** x and y are 0..1 over the waking day (x) and alertness range (y). */
@Serializable data class EnergyStripUi(val title: String, val curve: List<Pair<Float, Float>>, val nowX: Float?, val windows: List<WindowUi>,
    val coffeeXs: List<Float>, val lastCallX: Float?, val bedX: Float?, val footer: String,
    /** Clock time at x = 0 (minutes since midnight) and the minutes x = 0..1 spans, for axis and scrubber labels. */
    val startMin: Int = 360, val spanMin: Int = 1080,
    /** x of bed when the curve runs on past it (you stayed up): the points after it are drawn muted. Null when it ends at bed. */
    val lateFromX: Float? = null,
    /** The same curve with no coffee ("Without coffee"), on the same y scale; empty when no coffee changes the chart. */
    val baseline: List<Pair<Float, Float>> = emptyList())

/** One drink in today's water list; [atMs] and [ml] identify the entry for edit and delete. */
@Serializable data class WaterEntryUi(val atMs: Long, val ml: Int, val timeLabel: String)

/** Today's water: [line] reads "750 of 2,400 ml", [hint] says what to do next, [progress] is 0..1, [entries] today's drinks, newest first. */
@Serializable data class WaterUi(val totalMl: Int, val goalMl: Int, val line: String, val hint: String, val progress: Float,
    val entries: List<WaterEntryUi> = emptyList())

/** "No sleep recorded last night" with the two answers: Stayed up, or I slept (for how long). */
@Serializable data class SleepCheckUi(val title: String, val body: String)

/** A quiet card on Today when background sync has stopped or did not finish. */
@Serializable data class SyncNoteUi(val title: String, val body: String,
    /** The last sync stopped partway; false when Health Connect has not allowed it. */
    val failed: Boolean = false)

/** The planned activity (or the wind-down) as a callout on the Today scene: [atHour] is a clock hour, past 24 after midnight. */
@Serializable data class PlanMarkUi(val activity: Activity?, val atHour: Float, val line1: String, val line2: String)

/** A finished session as a check mark on the Today curve at [atHour]. */
@Serializable data class DoneMarkUi(val atHour: Float, val label: String)
enum class TodayMode { LOADING, FIRST_WEEK, NOT_SYNCED, NORMAL }

@Serializable data class TodayState(val mode: TodayMode, val dateLine: String, val directive: String, val leftPts: Int, val totalPts: Int,
    val tone: Tone, val segments: List<Segment>, val rows: List<SessionRowUi>, val roomFor: String,
    val quickStart: List<Activity>, val strip: EnergyStripUi?, val nightsLearned: Int, val activeSessionId: String?,
    val water: WaterUi? = null,
    /** Set while Elio is guessing last night was spent awake and the user has not said so: the card that asks. */
    val sleepCheck: SleepCheckUi? = null,
    /** The activity the plan has room for, or the wind-down once there is none; null with neither to draw. */
    val ask: PlanMarkUi? = null,
    /** The latest finished session, as the check mark on the curve. */
    val done: DoneMarkUi? = null,
    /** Today's budget minus the usual one (negative = held back); 0 hides the "vs usual" link. */
    val usualDeltaPts: Int = 0,
    /** Why the budget is not the usual one, "120 pts lower than usual: yesterday went over budget."; empty when it is. */
    val usualNote: String = "",
    /** The part of the points left that the plan holds back, never planned for. */
    val reservePts: Int = 0,
    /** Clock time the wind-down starts, "01:00"; empty when unknown. */
    val windDownFrom: String = "",
    /** How old the newest strap reading is; null while it is fresh or there has never been one. */
    val dataAge: DataAgeUi? = null,
    /** The first two weeks ([Baseline]); null once the baseline is learned. */
    val learning: LearningUi? = null,
    /** Set when the last background sync was refused or failed; null when it went through (or none has run yet). */
    val syncNote: SyncNoteUi? = null,
    /** The clock at the last refresh, minutes since the day's midnight (15:30 by default); past 1440 until you sleep. */
    val nowMin: Int = 930,
    /** The moment of the day, as a word; empty when unknown. */
    val moment: String = "",
    /** The one thing to do now (Now screen); null draws none. */
    val hero: NowHeroUi? = null,
    /** A quiet note when there is nothing to act on (syncing, no readings, ...). */
    val note: NowNoteUi? = null,
    /** The latest heart rate reading; null with none. */
    val heartBpm: Int? = null,
    /** What the home-screen widgets draw; null while loading. */
    val glance: GlanceUi? = null)

/**
 * What the home-screen widgets need beyond the points: Now's [input], so a widget can move it on to the minute it is
 * drawn at and ask NowRules for the same hero Now shows; the last seven nights; and the caffeine.
 */
@Serializable data class GlanceUi(
    val input: NowInput,
    /** The last seven nights' main sleep in minutes, oldest first; null for a night with no record. */
    val nights: List<Int?>,
    /** Day labels under the first and last night: "Tue 8", "Mon 14". */
    val nightsFrom: String, val nightsTo: String,
    /** Coffee's last call, minutes since midnight; null with no room left today. */
    val lastCallMin: Int?,
    /** Caffeine at lights out from what is already in, and with one more cup now. */
    val atBedMg: Int, val cupNowMg: Int,
    /** Coffees logged today. */
    val cups: Int,
    /** The sleep-safe line at lights out. */
    val safeMg: Int)

/** What the Now hero's button does. */
enum class NowAction { START_WALK, LOG_COFFEE, START_SESSION, BACK_TO_SESSION, WIND_DOWN, OPEN_ZEPP, ALLOW_SYNC, REFRESH, HIDE_SYNC_NOTE, STAYED_UP, SLEPT, NONE }

/** The colour family of the Now hero. */
enum class NowTint { ACTIVITY, CAFFEINE, SLEEP, RECOVERY }

enum class NowNoteKind { SYNCING, NO_READINGS, SYNC_PAUSED, SYNC_FAILED, NO_SLEEP, SESSION_MISSED }

/** The Now hero: [eyebrow], [title], [why], the [cta] button label (null for none) and its [action]; [alt] is a second choice. */
@Serializable data class NowHeroUi(val eyebrow: String, val title: String, val why: String, val cta: String?, val action: NowAction,
    val tint: NowTint, val activity: Activity? = null, val alt: NowHeroUi? = null)

@Serializable data class NowNoteUi(val kind: NowNoteKind, val title: String, val body: String, val primary: String?, val secondary: String?,
    val warm: Boolean)

/** One check on the wind-down "ready for bed" list. */
data class ReadyCheckUi(val title: String, val detail: String, val state: String, val ok: Boolean)

/** "Learning your baseline · night 3 of 14" and what is still standard or estimated. */
@Serializable data class LearningUi(val line: String, val sub: String)

/**
 * The newest reading's age. [stale] (a day or more) is a banner with a way to sync; otherwise [line] is a quiet note
 * by the plan, "Last reading 07:40", so a plan made from old data does not read as live.
 */
@Serializable data class DataAgeUi(val line: String, val stale: Boolean)

/** The day's stress so far: [score] out of 100, from [minutes] of heart-up time spent still. */
data class StressUi(val score: Int, val minutes: Int)
data class CaffeinePoint(val x: Float, val mg: Float)
data class DipOption(val id: String, val title: String, val subtitle: String, val selected: Boolean)
data class EnergyState(val syncedLine: String, val strip: EnergyStripUi, val caffeine: List<CaffeinePoint>, val lastCallLabel: String,
    val lateX: Float, val tooLateX: Float, val dipTitle: String, val dipOptions: List<DipOption>, val checkInRating: Int?,
    val checkInLine: String, val primaryLabel: String, val loggedToday: List<LoggedDoseUi> = emptyList(),
    val felt: FeltHistoryUi? = null,
    /** When the felt dip is expected (epoch ms): the time a nap reminder is set for. Null with no dip today. */
    val dipAtMs: Long? = null,
    /** What the latest coffee does, "Coffee at 14:00 lifts you most around 15:00 and fades by about 17:30."; empty with none on the chart. */
    val coffeeLine: String = "",
    /** The verdict under the scene ("In the dip. A walk beats a coffee now.") and the line under it. */
    val headline: String = "", val headSub: String = "",
    /** [caffeine] again with one more 65 mg coffee taken now; empty when it is too late to draw it. */
    val ghost: List<CaffeinePoint> = emptyList(),
    /** The most caffeine that may still be in the body at bed (mg): the sleep-safe line. */
    val safeMg: Float? = null, val hero: DetailHeroUi? = null)

/** One hourly bar of "How you usually feel": [label] is the clock time, [mean] the average rating (null with no check-ins), [dip] the felt dip hour. */
data class FeltHourUi(val label: String, val mean: Float?, val n: Int, val dip: Boolean)
data class FeltHistoryUi(val bars: List<FeltHourUi>, val line: String)

/** One caffeine entry in the "Logged today" list: [atMs] and [mg] identify the dose for delete; [drink] is inferred from the amount. */
data class LoggedDoseUi(val atMs: Long, val mg: Int, val timeLabel: String, val drink: String)
data class CoffeePreset(val label: String, val mg: Int)

/** The drinks as presets, those named in [recent] (newest first) leading, the rest in their saved order. */
fun orderedPresets(drinks: List<io.github.srejitk.elio.data.Drink>, recent: List<String>): List<CoffeePreset> {
    val first = recent.distinct().mapNotNull { n -> drinks.firstOrNull { it.name == n } }
    return (first + drinks.filter { it !in first }).map { CoffeePreset(it.name.take(24), it.mg) }
}

/**
 * nowMin: the clock at the last refresh, minutes since midnight (the sheet reads the live clock itself).
 * [dayStartMs] is the start of the logical day (yesterday until the wake is recorded): the earliest time that can be
 * logged, though never more than 24 h back. [zone] is the day's zone.
 */
data class LogCoffeeState(val presets: List<CoffeePreset>, val residualLine: String, val lastCallLine: String, val nowMin: Int,
    val dayStartMs: Long = 0L, val zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    /** Caffeine already in the body against the sleep-safe line, for the preview; null before the day has loaded. */
    val forecast: io.github.srejitk.elio.ui.screens.energy.CoffeeForecast? = null)
data class ContributorUi(val title: String, val value: String, val effect: String, val route: String?, val delta: Int = 0)

/** [summary] says in one sentence how far today sits from usual and why; empty when there is no difference. */
data class WhyState(val directive: String, val budgetLine: String, val contributors: List<ContributorUi>, val summary: String = "",
    /** The usual and today's budget for the ruler; null falls back to the numbers in [budgetLine]. */
    val usualPts: Int? = null, val todayPts: Int? = null,
    /** Points held back as reserve; 0 draws no reserve. */
    val reservePts: Int = 0,
    /** The closing line under the card. */
    val foot: String = "",
    /** What was spent against today's budget, "526 spent of 300"; empty before anything is spent. */
    val spentLine: String = "")

/** [atMs] is the row's instant in epoch milliseconds, for placing it on the chart; 0 when unknown. */
data class WindDownRow(val time: String, val text: String, val state: String, val atMs: Long = 0, val kind: io.github.srejitk.elio.engine.ActionKind = io.github.srejitk.elio.engine.ActionKind.OTHER)

/** One alertness sample of the day's curve, [atMs] in epoch milliseconds. */
data class ChartPoint(val atMs: Long, val alertness: Double)

/** What the Wind down chart draws: the day's real curve and the three times that frame it. */
data class WindChartData(
    val curve: List<ChartPoint>, val nowMs: Long, val windDownMs: Long, val lightsOutMs: Long,
    val zoneId: String = "UTC",
)

/** [planLine] is the user's if-then plan ("At 21:45, I will put my phone down."), empty until they pick a first move. */
data class WindDownState(val directive: String, val bedtime: String, val rows: List<WindDownRow>, val tomorrowLine: String, val active: Boolean,
    val planLine: String = "",
    /** The clock time of the Now marker, "21:45". */
    val nowLabel: String = "",
    /** The line under the title: the next step and its time. */
    val subLine: String = "",
    /** "Your goal gives 7h 00m. Elio thinks you need 7h 25m." when a sleep goal is shorter than the need; else empty. */
    val needLine: String = "",
    /** True with no sleep goal set: the screen offers one. */
    val noGoal: Boolean = false,
    /** The chart's data; null draws no curve. */
    val chart: WindChartData? = null,
    /** The ready-for-bed checks; empty draws none. */
    val checks: List<ReadyCheckUi> = emptyList(),
    /** The clock now, minutes since midnight; null when unknown. */
    val clockMin: Int? = null)
