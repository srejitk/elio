package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.screens.after.AfterScene
import io.github.srejitk.elio.ui.screens.week.DayLine
import io.github.srejitk.elio.ui.screens.week.WeekAskUi
import io.github.srejitk.elio.ui.screens.week.WeekSleepUi
import io.github.srejitk.elio.ui.screens.week.WeekVerdictUi
import kotlinx.serialization.Serializable
import java.time.*

/** One day of the 7-day activity chart; [pts] null when nothing was recorded that day (shown as "–"). */
data class ActivityDayUi(val label: String, val date: LocalDate, val pts: Int?, val isToday: Boolean, val workouts: Int = 0)

/** A session shown in a Week row: icon by [activity] and a short [label] like "Run 45 min". */
data class WorkoutUi(val activity: Activity, val label: String)

/**
 * One Week row. [bedtime] is tonight's planned bed (today only). [segments] are the compact budget bar (sessions then
 * reserve) over max(spent, budget); [budgetPts] null when unknown. [sleepLine] like "Slept 7h 10 · bed 23:40 · up 07:05",
 * [extraLine] like "6,200 steps · HRV 58 ms · RHR 54"; both null when there is nothing to say.
 */
data class WeekDayUi(val label: String, val date: LocalDate, val rows: List<SessionRowUi>, val bedtime: String?, val isToday: Boolean,
    val spentPts: Int = 0, val budgetPts: Int? = null, val segments: List<Segment> = emptyList(),
    val workouts: List<WorkoutUi> = emptyList(), val sleepLine: String? = null, val extraLine: String? = null)

/** The days still to come, folded into one row: [title] like "Thu–Sun open", [detail] like "usual budget 890 pts · bed by 22:45". */
data class UpcomingUi(val title: String, val detail: String)

/**
 * [range] like "19–25 Oct"; [line] the points headline ("170 of 2,240 pts so far"); [summary] short lines under it
 * (workouts and active minutes, sleep and bedtime spread). [monday] is the week shown (null in samples); [hasNext] when a
 * later week can be paged to. [days] holds today and earlier; [upcoming] folds the days after today into one row.
 */
data class WeekState(val title: String, val line: String, val days: List<WeekDayUi>, val range: String = "",
    val monday: LocalDate? = null, val hasNext: Boolean = false, val summary: List<String> = emptyList(),
    val coaching: CoachingUi? = null, val upcoming: UpcomingUi? = null,
    val activity: ActivityMeterUi? = null,
    /** The sleep card (last 7 nights against the need), the verdict sentence, the forecast points per day and the one ask. */
    val sleepCard: WeekSleepUi? = null, val verdict: WeekVerdictUi? = null,
    val forecast: Map<LocalDate, Int> = emptyMap(), val ask: WeekAskUi? = null)

/**
 * The week's active minutes against the WHO adult target: [minutes] moderate-equivalent of [goal] (hard effort counts
 * double), [progress] 0..1, [hint] what is left and what to do about it, and the muscle-strengthening days
 * ([strengthDays] of [strengthGoal]) in [strengthLine]. [source] names where the target comes from.
 */
data class ActivityMeterUi(val minutes: Int, val goal: Int, val progress: Float, val line: String, val hint: String,
    val strengthDays: Int, val strengthGoal: Int, val strengthLine: String, val source: String)

/**
 * Weekly coaching card, verdict first: [title] is the one-sentence verdict ("Sleep averages 40 min under your need"),
 * [wentWell] one specific positive (empty = nothing to say), [focus] the one concrete thing to improve, and label/value
 * [rows] the raw numbers, shown behind a "Details" toggle.
 */
data class CoachingUi(val title: String, val rows: List<Pair<String, String>>, val focus: String, val wentWell: String = "")

/** Per-day context for the Week builder that the model does not hold: the night into the day, steps and that day's budget. */
data class DayExtras(val sleep: SleepDay? = null, val steps: Int? = null, val budgetPts: Int? = null)

/**
 * [ptsLine] sums the day in words ("170 pts spent of 560 budget"); the screen shows [spentPts] against [budgetPts] with
 * [segments]. The night card shows [slept], [bed] and [wake] (null when no night was recorded, then [sleepLine] says so).
 * [stats] are labelled values: steps, HRV, resting heart, tonight's bedtime.
 */
data class DayDetailState(val title: String, val rows: List<SessionRowUi>, val sleepLine: String, val ptsLine: String,
    val spentPts: Int = 0, val budgetPts: Int? = null, val segments: List<Segment> = emptyList(),
    val nightTitle: String = "", val slept: String? = null, val bed: String? = null, val wake: String? = null,
    val stats: List<Pair<String, String>> = emptyList(),
    /** The day's line, its verdict [headline] and [sub], the night's "Up 08:35 · 3h 57 short" and the "5 more walks · 1h 04" row. */
    val line: DayLine = DayLine(), val headline: String? = null, val sub: String? = null, val nightSub: String? = null,
    val moreLine: String? = null,
    /** The past-day screen: verdict [tone] and [eyebrow], the Tue–Sun [strip] plus today, the 0–28 h [blocks] and their [readingDefault], the [pointsNote] under the bar, and the night's numbers. */
    val tone: DayTone = DayTone.OK, val eyebrow: String = "", val strip: List<DayTileUi> = emptyList(),
    val blocks: List<DayBlockUi> = emptyList(), val readingDefault: String = "", val pointsNote: String = "",
    val nightShortMin: Int = 0, val needMin: Int = 0, val asleepMin: Int? = null, val metrics: List<Pair<String, String>> = emptyList())

/** The verdict card's colour: amber at or over budget, else sleep when the night ran 30+ min short, else ok. */
enum class DayTone { OK, SLEEP, AMBER }

/** One tile of the week strip: [fill] is pts over budget (0..1), [over] when past budget. */
data class DayTileUi(val date: LocalDate, val dow: String, val day: String, val fill: Float, val over: Boolean, val today: Boolean, val selected: Boolean = false)
enum class DayBlockKind { NIGHT, SESSION, BED }

/** A block on the 0–28 h line (hours from midnight); [ppm] is points per minute (sessions), [tag] the label over it, [reading] the line shown when tapped. */
data class DayBlockUi(val kind: DayBlockKind, val startH: Float, val endH: Float, val ppm: Float, val activity: Activity?,
    val sessionId: String?, val tag: String?, val reading: String)
enum class LiveMode { LIVE, PAUSED, STRAP_LOST }
data class LiveSessionState(val activity: Activity, val title: String, val mode: LiveMode, val elapsedSec: Long, val spentPts: Int,
    val easeOffPts: Int, val leftPts: Int, val bpm: Int?, val zone: Int?, val guidance: String, val tips: List<String>,
    val steps: Int? = null,
    /** True with no strap connected and no zone time yet: the zones come later, from the watch's HR in Health Connect. */
    val zonesPending: Boolean = false,
    /** The spent pts as zone-shaded slices, oldest first; empty without strap HR (the ribbon then draws one plain fill). */
    val ribbon: List<RibbonSlice> = emptyList(),
    /** Minutes until [easeOffPts] at the recent pace: 0 once there, null when the pace is unknown or it is far off. */
    val easeOffMin: Int? = null,
    /** The session's plan: what was left when it began. Unlike [spentPts] + [leftPts] it stays put once spending passes it. */
    val planPts: Int = spentPts + leftPts,
    /** The user's own bpm for zones 1..5 (zone 5 open-ended), for the dial's heart rate ring; null on nonsense HR params. */
    val zoneBpm: List<IntRange>? = null,
    /** Recent heart rate bars (bpm), oldest first; empty without strap HR. */
    val hrBars: List<Int> = emptyList(),
    /** Upper bpm bound of zones 1..4, for the zone bar; empty when unknown. */
    val zoneBounds: List<Int> = emptyList(),
    /** The zones the plan aims for (e.g. 2..3); null when there is no target. */
    val targetZones: IntRange? = null,
    /** One short tip line under the guidance. */
    val tip: String = "",
    val avgBpm: Int? = null, val peakBpm: Int? = null) {
    /** Same as `mode == STRAP_LOST`. */
    val strapLost: Boolean get() = mode == LiveMode.STRAP_LOST

    /** Alias of [easeOffMin]. */
    val minutesToEaseOff: Int? get() = easeOffMin
}

/** One point of the summary's heart rate line: [sec] into the session, [bpm] averaged over its window, null in a gap. */
data class TracePoint(val sec: Int, val bpm: Int?)

/**
 * The session inside today's budget: [earlierPts] spent before it, then its own pts as zone [slices] (zone 0 for time
 * with no heart rate), against [dayPts]. [line] says what that means, in one sentence.
 */
data class SessionCost(val dayPts: Int, val earlierPts: Int, val slices: List<RibbonSlice>, val line: String)

/**
 * [peakBpm] and [avgBpm] are null without HR; [summaryLine] is duration and average HR, e.g. "60 min · avg 116 bpm".
 * [durationMin] with [durationLabel] is the headline stat ("Duration", or "Zone 2+" for everyday activity).
 */
data class AfterState(val activity: Activity, val title: String, val spentPts: Int, val planLine: String, val zoneMinutes: List<Int>,
    val peakBpm: Int?, val summaryLine: String, val outlook: List<String>,
    val canChangeActivity: Boolean = false, val sourceLine: String? = null,
    val durationMin: Int? = null, val avgBpm: Int? = null, val durationLabel: String = "Duration", val steps: Int? = null,
    /** Where the session sits on the evening line (18:00 to 23:00); null when it falls outside it. */
    val scene: AfterScene? = null,
    /** Seconds in zones 1..5: the lanes show m:ss so 5 s in zone 3 is not rounded away. */
    val zoneSecs: List<Int> = zoneMinutes.map { it * 60 },
    /** The whole session's heart rate, smoothed, for the zone lanes; empty draws the lanes without a line. */
    val trace: List<TracePoint> = emptyList(),
    /** The session's length in seconds and its clock times, for the lanes' axis. */
    val durationSec: Int = (durationMin ?: 0) * 60, val startLabel: String? = null, val endLabel: String? = null,
    /** The user's bpm per zone, labelling the lanes; null hides the labels. */
    val zoneBpm: List<IntRange>? = null,
    /** Today's budget with this session in it; null for a session on another day. */
    val cost: SessionCost? = null,
    /** The heart rate trace in bpm per step, null in a gap; [gapLabel] names the gap ("No signal 12:10 to 12:25"). */
    val traceBpm: List<Int?> = emptyList(), val gapLabel: String? = null,
    /** Per-zone bpm range labels ("120 to 138"), zones 1..5. */
    val zoneRanges: List<String> = emptyList(),
    /** Pts spent earlier today and the day's budget, for the after card's cost bar. */
    val earlierPts: Int? = null, val budgetPts: Int? = null,
    val meaning: List<MeaningRowUi> = emptyList(),
    val outcome: AfterOutcome = AfterOutcome.ON_PLAN) {
    /** Alias of [zoneSecs]. */
    val zoneSec: List<Int> get() = zoneSecs
}
enum class AfterOutcome { ON_PLAN, OVER_PLAN, EASY, NO_HR }
enum class MeaningIcon { HEART, MOON, SUN }
data class MeaningRowUi(val head: String, val text: String, val icon: MeaningIcon)
enum class MeditationMode { READY, RUNNING, FINISHED }
data class MeditationState(val mode: MeditationMode, val totalSec: Int, val remainingSec: Int, val hrStart: Int?, val hrNow: Int?, val line: String,
    val hrBars: List<Int> = emptyList(), val restingBpm: Int? = null)
data class SettingsState(val profile: Profile, val sleepNeedLine: String, val caffeineLine: String, val reminderLine: String,
    val appearance: ThemePref, val hcLine: String, val version: String,
    val wakeLine: String = "", val learnedWake: LocalTime = io.github.srejitk.elio.engine.Defaults.GENERAL.wake, val bedLine: String = "",
    /** The water goal as the row reads it, and the usual goal for the weight (what "Use my usual" restores). */
    val waterLine: String = "", val waterUsualMl: Int = 2400,
    /** The Nudges row value, "5 of 7 on". */
    val nudgesLine: String = "",
    /** The bedtime Elio steers toward tonight, "02:25"; empty when it is the same as the target. */
    val tonightBed: String = "",
    /** The You tab's sleep need value ("7h 22" or "Still learning") and its tile note. */
    val sleepNeedValue: String = "", val sleepNeedNote: String = "")
data class HcPermissionUi(val label: String, val granted: Boolean, val optional: Boolean = false)
data class HealthConnectState(
    val available: Boolean, val allGranted: Boolean, val rows: List<HcPermissionUi>, val lastSync: String,
    /** "Background sync paused" when the last background sync was refused or failed; empty when it went through. */
    val background: String = "",
    /** What the activity found on the phone; only that check says Health Connect is missing, not a failed read. */
    val hc: io.github.srejitk.elio.data.HcAvailability = io.github.srejitk.elio.data.HcAvailability.AVAILABLE,
)
enum class FirstRunStep { WELCOME, HEALTH_CONNECT, PROFILE }
data class FirstRunState(
    val step: FirstRunStep, val hcGranted: Boolean, val age: Int?, val male: Boolean?, val weightKg: Double?,
    /** Whether Health Connect is on this phone at all; the step offers an install or update when it is not. */
    val hc: io.github.srejitk.elio.data.HcAvailability = io.github.srejitk.elio.data.HcAvailability.AVAILABLE,
    /** The permission request came back without what Elio needs. */
    val hcDenied: Boolean = false,
)
