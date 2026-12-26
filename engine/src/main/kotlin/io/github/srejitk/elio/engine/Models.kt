package io.github.srejitk.elio.engine

import java.time.*

/** [EVERYDAY] is not a workout: Elio derives it from all-day heart rate outside sessions (see [EverydayEngine]). */
// stored by name: add new activities at the end
enum class Activity { WALK, RUN, TABLE_TENNIS, MEDITATION, STRENGTH, OTHER, EVERYDAY, BADMINTON }
enum class Stage { AWAKE, LIGHT, DEEP, REM }

/** Who recorded a session: Elio itself, Zepp (the strap's app), or [OTHER] apps writing to Health Connect. */
enum class Source { ELIO, ZEPP, OTHER }
enum class WindowKind { WARMING_UP, SHARP, DIP, SECOND_WIND, WIND_DOWN }
enum class Level { NORMAL, LIGHTER, LIGHTER_PLUS }

/** [SHORT_SLEEP] is last night alone; [SHORT_NIGHTS] is most of the last few nights, and both can stand at once. */
enum class Flag { HRV_LOW, RHR_HIGH, RR_HIGH, SHORT_SLEEP, SHORT_NIGHTS }
data class StageSpan(val start: Instant, val end: Instant, val stage: Stage)

/** [zone] is the clock the night was slept on; null (nothing recorded it) reads as the zone the phone is in now. */
data class SleepRecord(val start: Instant, val end: Instant, val asleepMin: Int, val stages: List<StageSpan> = emptyList(),
    val zone: ZoneId? = null) {
    /** [start] and [end] on that clock; [now] is the phone's zone. */
    fun startIn(now: ZoneId): ZonedDateTime = start.atZone(zone ?: now)
    fun endIn(now: ZoneId): ZonedDateTime = end.atZone(zone ?: now)
}

/**
 * One night's sleep, keyed by the date it ended on. [missed] marks a night Zepp recorded no main sleep for, which Elio counts
 * anyway ([SleepProcessor.withMissed]): [tstMin] is then 0 (a night awake) or the hours the user entered, and [main] is null.
 */
data class SleepDay(val date: LocalDate, val main: SleepRecord?, val naps: List<SleepRecord>, val tstMin: Int, val midsleepHour: Double,
    val missed: Boolean = false)

/** A night with no recorded sleep the app counts as [asleepMin] of sleep (0 = awake all night), for [SleepProcessor.withMissed]. */
data class MissedNightInput(val date: LocalDate, val asleepMin: Int)
data class CaffeineDose(val at: Instant, val mg: Double)
data class EnergyCheckIn(val at: Instant, val rating: Int)
data class CurvePoint(val at: Instant, val alertness: Double)
data class Window(val kind: WindowKind, val start: LocalTime, val end: LocalTime)
data class NightSignals(val date: LocalDate, val hrvMs: Double?, val rhrBpm: Double?, val respRate: Double?, val spo2: Double?, val asleepMin: Int?)
data class RecoveryRead(val flags: Set<Flag>, val level: Level, val multiplier: Double, val hrvRange: ClosedFloatingPointRange<Double>?,
    /** How many of the last [RecoveryEngine.RUN_NIGHTS] nights were short; 0 unless [Flag.SHORT_NIGHTS] is set. */
    val shortNights: Int = 0)
data class HrSample(val at: Instant, val bpm: Int)
data class HrParams(val rest: Double, val max: Double, val male: Boolean)

/**
 * [hcType], [hcTitle] and [hcNotes] are the raw Health Connect fields of a session another app wrote (null for Elio's
 * own); [origin] is that app's package. [activeSec] is set on [Activity.EVERYDAY] only: its seconds in zone 2+.
 */
data class ActivitySession(val id: String, val activity: Activity, val start: Instant, val end: Instant?, val source: Source, val pts: Int = 0,
    val hcType: Int? = null, val hcTitle: String? = null, val hcNotes: String? = null, val origin: String? = null,
    val activeSec: Int? = null,
    /**
     * Whether a chest strap supplied this session's HR: null = not an Elio session, or recorded before this flag
     * existed; true = the strap supplied HR; false = an Elio session that ran without strap HR (its zones and pts
     * come later from the HR a watch syncs to Health Connect).
     */
    val strapHr: Boolean? = null)

/** True for the synthetic everyday-activity session: derived, never written, deleted or relabelled. */
val ActivitySession.isEveryday: Boolean get() = activity == Activity.EVERYDAY
data class RoomOption(val activity: Activity, val minutes: Int)

/** What a timed action is; the app has its words and its icon. */
enum class ActionKind { DIP, LAST_CALL, WIND_DOWN, BREATHE, BED, OTHER }
data class TimedAction(val at: LocalTime, val kind: ActionKind)

/** The one thing to do now; the app has its words. */
enum class Directive {
    PAST_BEDTIME,
    WIND_DOWN,
    EASY_EVENING,
    BUDGET_SPENT,
    STEADY_AFTER_SHORT_NIGHTS,
    EASY_AFTER_SHORT_NIGHTS,
    STEADY,
    EASY,
    STEADY_AFTER_HARD_DAY,
    PUSH,
    BY_FEEL,
    EASY_SESSION,
}
data class PlanInput(val now: Instant, val zone: ZoneId, val budgetPts: Int, val spentPts: Int, val level: Level,
    val ptsPerMin: Map<Activity, Double>, val windows: List<Window>, val lastCall: Instant?, val lightsOut: Instant, val sessions: List<ActivitySession>,
    /** Minutes before bed the wind-down starts. */
    val windDownLeadMin: Int = 45,
    /** False while the app does not know enough (no last night, still learning, under-recovered) to tell anyone to push. */
    val confident: Boolean = true,
    /** Activities of the user's own recent sessions, one entry per session; the rooms offered lead with the ones done most. */
    val recent: List<Activity> = emptyList(),
    /** True when yesterday went over its budget and today's was lowered for it. */
    val afterHardDay: Boolean = false,
    /** True when most of the last few nights were short ([Flag.SHORT_NIGHTS]), so a lighter plan names them as the reason. */
    val shortNights: Boolean = false,
    /** Orders and caps the rooms offered where [recent] says nothing. */
    val defaults: Defaults = Defaults.GENERAL)
data class DayPlan(val directive: Directive, val leftPts: Int, val roomFor: List<RoomOption>, val actions: List<TimedAction>)
