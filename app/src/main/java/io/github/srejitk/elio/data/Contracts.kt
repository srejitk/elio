package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import java.time.*

enum class ThemePref { SYSTEM, LIGHT, DARK }

/** A drink the user logs: [name] (at most 24 characters) and its caffeine in mg. */
data class Drink(val name: String, val mg: Int)

/** The drinks a new user starts with, in mg per usual serving (Mayo Clinic's caffeine table, rounded to 5). */
val DEFAULT_DRINKS: List<Drink> = listOf(Drink("Coffee", 95), Drink("Espresso", 65), Drink("Instant coffee", 60),
    Drink("Black tea", 45), Drink("Green tea", 30), Drink("Cola", 35), Drink("Energy drink", 80))

/** The drinks before [Defaults.GENERAL]. A profile saved without any drinks reads as these; never change them. */
val ORIGINAL_DRINKS: List<Drink> = listOf(Drink("Espresso", 65), Drink("Filter coffee", 110), Drink("Coffee", 95),
    Drink("Cold coffee", 120), Drink("Ginger tea", 40), Drink("Diet Coke", 42), Drink("Energy drink", 80))
data class Profile(val age: Int, val male: Boolean, val weightKg: Double, val caffeineHalfLifeH: Double = 5.0,
    val windDownReminder: Boolean = true, val theme: ThemePref = ThemePref.SYSTEM,
    val targetWake: LocalTime? = null, val heightCm: Double? = null, val waistCm: Double? = null,
    val nudgesOff: Set<String> = emptySet(),
    /** Daily water goal in ml; null means the usual for the weight ([Hydration.defaultGoalMl]). */
    val waterGoalMl: Int? = null,
    /** Most caffeine, in mg, that may be left in the body at bedtime; one of [CaffeineEngine.THRESHOLD_CHOICES]. */
    val caffeineThresholdMg: Int = CaffeineEngine.DEFAULT_THRESHOLD_MG.toInt(),
    /** The evening plan: the wind-down starts this many minutes before bed ([WindDownCue.LEAD_CHOICES]), and the first move is [windDownAction] (a [WindDownCue.ACTIONS] id; null = just the reminder). */
    val windDownLeadMin: Int = WindDownCue.DEFAULT_LEAD_MIN, val windDownAction: String? = null,
    /** The drinks offered when logging caffeine. */
    val drinks: List<Drink> = DEFAULT_DRINKS,
    /** Quiet audio cues on or off. */
    val sounds: Boolean = true,
    /** The evening "Review today" cue and its moments screen. */
    val eveningReview: Boolean = true,
    /** Goal bedtime; with [targetWake] it is the sleep goal, and a goal is on only when both are set. */
    val goalBed: LocalTime? = null,
    /** What Elio assumes where nothing is set or learned; fixed when the profile is first made. */
    val defaults: Defaults = Defaults.GENERAL,
    /** Whether Now asks which habits yesterday had. */
    val habitLog: Boolean = true) {
    val goalOn: Boolean get() = goalBed != null && targetWake != null
}

/**
 * An if-then plan for the evening ("At 21:45, I will put my phone down"): when the wind-down starts and the one thing
 * to do first. The first move is the user's pick; the choices are plain, one-step actions.
 */
object WindDownCue {
    const val DEFAULT_LEAD_MIN = 45
    val LEAD_CHOICES = listOf(30, 45, 60)

    /** [phrase] reads after "I will", [imperative] is what the reminder says. */
    data class Action(val id: String, val label: String, val phrase: String, val imperative: String)

    val ACTIONS = listOf(
        Action("PHONE", "Phone down", "put my phone down", "Put your phone down"),
        Action("LIGHTS", "Dim the lights", "dim the lights", "Dim the lights"),
        Action("SHOWER", "Warm shower", "take a warm shower", "Take a warm shower"),
        Action("READ", "Read", "read a few pages", "Read a few pages"),
        Action("BREATHE", "Breathe for 10 min", "breathe for 10 minutes", "Breathe for 10 minutes"),
    )

    fun action(id: String?): Action? = ACTIONS.firstOrNull { it.id == id }

    /** A saved lead that is not one of the choices reads as the default. */
    fun lead(min: Int): Int = if (min in LEAD_CHOICES) min else DEFAULT_LEAD_MIN
}

/**
 * A night Zepp recorded no sleep for, counted anyway: [asleepMin] 0 is a night awake, more is what the user said they
 * slept. [confirmed] is false for a night Elio found itself and true once the user has answered. Kept in Elio only.
 */
data class MissedNight(val date: LocalDate, val asleepMin: Int, val confirmed: Boolean)

/** What the user can choose to work on for a week. [STRAP] also sets a reminder to put the strap on before bed. */
enum class FocusTopic { SLEEP, COFFEE, STRAP }

/** The focus chosen for the week that starts on [monday]; it lapses when the next week begins. */
data class WeekFocus(val topic: FocusTopic, val monday: LocalDate)

/**
 * The plan Elio gave for [date]: [bed] for that evening and [budgetPts] for the day. Kept so a past day is judged by what
 * it was asked for, not by what today's settings would ask.
 */
data class PlannedDay(val date: LocalDate, val bed: Instant, val budgetPts: Int)

/** How the last background sync ended: it read everything, Health Connect refused a read (a permission was revoked), or it failed. */
enum class SyncResult { OK, DENIED, FAILED }

/** The last background sync's [result] and when it ended. */
data class LastSync(val result: SyncResult, val at: Instant)

/** Water drunk at [at], in millilitres. */
data class WaterEntry(val at: Instant, val ml: Int)

data class DaySnapshot(val date: LocalDate, val zone: ZoneId, val now: Instant, val profile: Profile,
    val sleepRecords: List<SleepRecord>, val nights: List<NightSignals>, val hrToday: List<HrSample>,
    val sessions: List<ActivitySession>, val dailyPts: List<Int>, val doses: List<CaffeineDose>,
    val checkIns: List<EnergyCheckIn>, val vo2: Double?, val stepsToday: Int?, val lastSyncAt: Instant?,
    val hcWeightKg: Double? = null, val hcHeightCm: Double? = null,
    /** Points per past day by date, which [dailyPts] has no dates for: tells whether yesterday went over its budget. */
    val ptsByDay: Map<LocalDate, Int> = emptyMap(),
    /** Exercise read from Health Connect, relabelled, before deduping against Elio's sessions; lets a store-only rebuild redo the dedupe. */
    val hcExercise: List<ActivitySession> = emptyList(),
    /** Water logged since midnight. */
    val water: List<WaterEntry> = emptyList(),
    /** Nights with no recorded sleep that Elio counts anyway, over the same days as [sleepRecords]. */
    val missedNights: List<MissedNight> = emptyList(),
    /** Activities of Elio's own sessions over the last two weeks (everyday activity left out), so the plan suggests what the user does. */
    val recentActivities: List<Activity> = emptyList(),
    /** How the last background sync ended; null before the first one. */
    val lastSync: LastSync? = null,
    /** The zones the phone has been in, for reading a past day on the clock it was lived on. */
    val zones: ZoneHistory = ZoneHistory.NONE,
    /** The user asked this week to be reminded at bedtime to wear the strap ([FocusTopic.STRAP]). */
    val strapReminder: Boolean = false) {
    /** The clock to read [date] on: today's own [zone], and for a past day the one the phone was on then. */
    fun zoneOn(date: LocalDate): ZoneId = if (date.isBefore(this.date)) zones.zoneOn(date, zone) else zone
}

/** Everything derived once per refresh from a DaySnapshot by DayModelFactory. */
data class DayModel(val snapshot: DaySnapshot, val sleepDays: List<SleepDay>, val lastNight: SleepDay?,
    val needH: Double, val debtH: Double, val recovery: RecoveryRead, val hr: HrParams,
    val budgetPts: Int, val budgetEstimated: Boolean, val sessions: List<ActivitySession>, val spentPts: Int,
    val wake: Instant?, val lightsOut: Instant, val curve: List<CurvePoint>, val windows: List<Window>,
    val lastCall: Instant?, val residualAtBedMg: Double, val plan: DayPlan, val nightsAvailable: Int,
    val wakeTarget: LocalTime = Defaults.GENERAL.wake, val idealLightsOut: Instant? = null,
    val weightKg: Double = 75.0, val heightCm: Double? = null, val curvePlanned: Boolean = false,
    val dipTuning: DipTuning = DipTuning(null, 0, emptyList()), val predictedDip: Window? = null,
    /** True when last night is a [SleepDay.missed] one: the curve is planned from the usual wake with no sleep inertia. */
    val sleepless: Boolean = false,
    /**
     * [curve] again with no coffee taken: same inputs and the same end, the doses left out. Empty when no dose changes the
     * chart (none logged, or all too early or too late to matter), so the strip draws no "Without coffee" line then.
     */
    val curveNoCaffeine: List<CurvePoint> = emptyList(),
    /** Points taken off [budgetPts] because yesterday went over its own budget; 0 when nothing was. */
    val easePts: Int = 0) {
    /**
     * The day's night with no recorded sleep that Elio counts anyway (0 min = a night awake), if any. It has no main
     * sleep, so [lastNight] is null while it exists.
     */
    val missedNight: SleepDay? get() = sleepDays.firstOrNull { it.date == snapshot.date && it.missed }

    /**
     * [curve] up to bed. [curve] itself runs on to now once bed has passed, so use this for anything about the
     * day up to bedtime (windows, the last point's alertness).
     */
    val bedCurve: List<CurvePoint> get() = curve.filter { !it.at.isAfter(lightsOut) }

    /** True when the app knows enough to tell the user to push: last night read, baseline learned, recovery normal. */
    val confident: Boolean get() = isConfident(lastNight != null, nightsAvailable, recovery.level)

    companion object {
        /** Nights of baseline before the engine's ranges mean anything. */
        const val LEARNED_NIGHTS = 14
        fun isConfident(hasLastNight: Boolean, nights: Int, level: Level) =
            hasLastNight && nights >= LEARNED_NIGHTS && level == Level.NORMAL
    }
}

/**
 * One past day as read from Health Connect: exercise other apps wrote ([zepp]: Zepp's and other apps', pts scored
 * from that day's HR, not yet deduped against Elio's), the night into it, its steps, and the day's [everyday] activity.
 */
data class PastDay(val date: LocalDate, val zepp: List<ActivitySession>, val sleep: SleepDay?,
    val steps: Int? = null, val everyday: ActivitySession? = null) {
    /** Everything this day holds that is not in Elio's store: Health Connect exercise plus everyday activity. */
    val sessions: List<ActivitySession> get() = zepp + listOfNotNull(everyday)
}

data class LiveSnapshot(val session: ActivitySession, val paused: Boolean, val strapConnected: Boolean,
    val bpm: Int?, val elapsedSec: Long, val spentPts: Int, val zoneSeconds: List<Int>,
    /** True once a strap has connected or sent HR in this session, so a dropped one can be told from one never worn. */
    val strapSeen: Boolean = strapConnected,
    /** The strap's session as stretches in one zone, oldest first, for the live ribbon. */
    val runs: List<ZoneRun> = emptyList())

/**
 * A stretch of a live session spent in one [zone] (1..5): from [startSec] of active time, [sec] long, carrying [load]
 * (LoadEngine.load per minute, times minutes). A session's pts split across runs by their share of the load.
 */
data class ZoneRun(val zone: Int, val startSec: Double, val sec: Double, val load: Double)

/** Final [nights] (more than two days old) read from Health Connect. Every date in [from]..[to] was read, so a date with no entry had no sleep. */
data class NightCache(val from: LocalDate, val to: LocalDate, val nights: List<NightSignals>)

/** Days Health Connect reports changed since a token; [tokenExpired] means the token is too old to trust and everything must be re-read. */
data class ChangeSet(val dates: Set<LocalDate>, val nextToken: String?, val tokenExpired: Boolean)

/**
 * What Elio reads or reaches in Health Connect but can work without. The user may refuse any of these and the rest
 * keeps syncing; sleep and heart rate are not here because Elio needs both ([HealthSource.hasAllPermissions]).
 */
enum class OptionalRead {
    EXERCISE,
    STEPS,
    VO2_MAX,
    HRV,
    RESTING_HEART_RATE,
    BREATHING_RATE,
    BLOOD_OXYGEN,

    /** Records from more than 30 days before Elio was first allowed in. */
    OLDER_HISTORY;

    companion object {
        /** The ones kept per night in the store's night cache. */
        val NIGHTLY: Set<OptionalRead> = setOf(HRV, RESTING_HEART_RATE, BREATHING_RATE, BLOOD_OXYGEN)
    }
}

/** A read of a type the user refused gives nothing (an empty list or null) rather than failing; see [allowedReads]. */
interface HealthSource {
    suspend fun available(): Boolean

    /** Whether everything Elio cannot work without is allowed: sleep and heart rate. */
    suspend fun hasAllPermissions(): Boolean

    /** The optional reads the user allows right now. */
    suspend fun allowedReads(): Set<OptionalRead> = OptionalRead.entries.toSet()
    suspend fun sleep(from: Instant, to: Instant): List<SleepRecord>

    /** Step counts in [from]..[to] as buckets; sources that cannot read steps return none. */
    suspend fun stepBuckets(from: Instant, to: Instant): List<StepBucket> = emptyList()

    /** All-day HR: Elio's own strap samples first, then Zepp's, then other apps' only where nothing is nearby ([HcMappers.mergeHr]). */
    suspend fun heartRate(from: Instant, to: Instant): List<HrSample>

    /** Per-night signals for [from]..[to]; the night itself (longest record per wake date) comes from [sleep], already read. */
    suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals>
    suspend fun exercise(from: Instant, to: Instant): List<ActivitySession>

    /** Sessions Elio itself wrote to Health Connect in [from]..[to], with their Elio ids; sources that keep none return none. */
    suspend fun ownExercise(from: Instant, to: Instant): List<ActivitySession> = emptyList()

    /** Steps taken in [from]..[to] (a session's own span), or null when nothing was counted or the source cannot say. */
    suspend fun stepsBetween(from: Instant, to: Instant): Int? = null

    /** Caffeine Elio itself wrote to Health Connect in [from]..[to]; sources that keep none return none. */
    suspend fun ownCaffeine(from: Instant, to: Instant): List<CaffeineDose> = emptyList()
    suspend fun vo2(): Double?
    suspend fun steps(date: LocalDate, zone: ZoneId): Int?

    /** Steps per day for [from]..[to] in one grouped read; days with no steps are absent. */
    suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int>
    suspend fun weightKg(): Double?
    suspend fun heightCm(): Double? = null
    suspend fun lastZeppRecordAt(): Instant?

    /** The start of the earliest sleep session this source holds, however far back; null when there is none. */
    suspend fun earliestRecordAt(): Instant? = null
    suspend fun writeSession(s: ActivitySession)

    /** Removes a session Elio wrote (by Elio session id), with the strap HR written for it. Sources that cannot delete ignore it. */
    suspend fun deleteSession(id: String) {}

    /**
     * Writes the strap's [samples] (real times) for Elio session [sessionId] to Health Connect, so they outlast the
     * app's memory. Needs an optional permission, so it may throw; sources that keep none ignore it.
     */
    suspend fun writeHeartRate(sessionId: String, samples: List<HrSample>) {}
    suspend fun writeCaffeine(d: CaffeineDose)

    /** Removes a caffeine entry Elio wrote (matched by its time). Sources that cannot delete ignore it. */
    suspend fun deleteCaffeine(d: CaffeineDose) {}

    /** Writes [e] to Health Connect as hydration. Sources that keep none ignore it. */
    suspend fun writeWater(e: WaterEntry) {}

    /** Removes a hydration entry Elio wrote (matched by its time). Sources that cannot delete ignore it. */
    suspend fun deleteWater(e: WaterEntry) {}

    /** A changes token for "now"; null when the source has no changes API. */
    suspend fun changeToken(): String? = null

    /** Days with records changed since [token]; an expired or unknown token gives tokenExpired = true. */
    suspend fun changedDates(token: String, zone: ZoneId): ChangeSet = ChangeSet(emptySet(), null, true)
}

interface Store {
    /**
     * A one-time plain note when the saved data could not be read and the store started empty (null otherwise, and
     * after it has been taken once), so the app can tell the user rather than look like a fresh install.
     */
    fun takeRecoveryNote(): String? = null

    /** Heart rate Elio heard live from the strap between [from] and [to], one sample per minute; empty when it was not listening. */
    fun strapHr(from: Instant, to: Instant): List<HrSample> = emptyList()
    fun profile(): Profile?
    fun saveProfile(p: Profile)
    fun doses(from: Instant): List<CaffeineDose>
    fun addDose(d: CaffeineDose)

    /** Labels saved for moments starting at or after [from]. */
    fun momentLabels(from: Instant): List<MomentLabelRecord> = emptyList()
    fun saveMomentLabel(r: MomentLabelRecord) {}
    fun deleteMomentLabel(start: Instant) {}

    /** Removes one dose logged at [d].at with [d].mg (the first match). Stores that cannot delete ignore it. */
    fun removeDose(d: CaffeineDose) {}

    /** Water logged at or after [from], oldest first. */
    fun water(from: Instant): List<WaterEntry> = emptyList()
    fun addWater(e: WaterEntry) {}

    /** Removes one entry logged at [e].at with [e].ml (the first match). Stores that cannot delete ignore it. */
    fun removeWater(e: WaterEntry) {}
    fun checkIns(from: Instant): List<EnergyCheckIn>
    fun addCheckIn(c: EnergyCheckIn)

    /** Saves [c] in place of any check-in at or after [replaceFrom]: a quick re-tap is a change of mind, not a new reading. */
    fun replaceCheckIn(c: EnergyCheckIn, replaceFrom: Instant) = addCheckIn(c)
    fun sessions(from: Instant): List<ActivitySession>
    fun upsertSession(s: ActivitySession)
    fun deleteSession(id: String)
    fun dailyPts(): Map<LocalDate, Int>
    fun saveDailyPts(date: LocalDate, pts: Int)

    /** Saves many days at once; stores that write files should override this to write once. */
    fun saveDailyPts(all: Map<LocalDate, Int>) { all.forEach { (d, p) -> saveDailyPts(d, p) } }

    /** Earliest day the baseline sync has read from Health Connect; days from it on are covered even with no stored points. */
    fun pastSyncedFrom(): LocalDate? = null
    fun savePastSyncedFrom(d: LocalDate) {}

    /** Nights already read and final, so a snapshot only reads the recent ones; null before the first read. */
    fun nightCache(): NightCache? = null
    fun saveNightCache(c: NightCache) {}

    /**
     * Saves [nights] as final rows, permanently: unlike [saveNightCache], no range is deleted first, so this never
     * disturbs the rolling night cache or any other historical row.
     */
    fun saveHistoricalNights(nights: List<NightSignals>) {}

    /** The oldest date the one-time history backfill has imported so far; null before it has started. */
    fun historyBackfillResumePoint(): LocalDate? = null
    fun saveHistoryBackfillResumePoint(d: LocalDate) {}

    /** Activities the user picked for single sessions other apps wrote, by session id. */
    fun activityOverrides(): Map<String, Activity> = emptyMap()
    fun saveActivityOverride(sessionId: String, a: Activity) {}

    /** Activities learned for an app's raw Health Connect exercise types that Elio maps to OTHER, by [HcMappers.learnKey]. */
    fun learnedActivities(): Map<String, Activity> = emptyMap()

    /** Learns [a] for [key] ([HcMappers.learnKey]); null forgets it. */
    fun saveLearnedActivity(key: String, a: Activity?) {}

    /** Past days stored by sync, [from]..[to] inclusive; days never stored are absent. */
    fun pastDays(from: LocalDate, to: LocalDate): Map<LocalDate, PastDay> = emptyMap()
    fun savePastDays(days: Collection<PastDay>) {}

    /** The wake date the "Last night is in" notice was last settled for (posted, or the user was already in the app). */
    fun lastWakeNotified(): LocalDate? = null
    fun saveLastWakeNotified(d: LocalDate) {}

    /** The Health Connect changes token of the last sync; null when none (or expired and cleared). */
    fun syncToken(): String? = null
    fun saveSyncToken(token: String?) {}

    /** What was allowed when the last sync read; null before the first sync that kept it. */
    fun syncedReads(): Set<OptionalRead>? = null
    fun saveSyncedReads(reads: Set<OptionalRead>) {}

    /** The focus the user last chose, whatever its week; null when none (or undone). */
    fun weekFocus(): WeekFocus? = null
    fun saveWeekFocus(f: WeekFocus?) {}

    /** The plans given for past days and today, dated [from] or later, oldest first. */
    fun plans(from: LocalDate): List<PlannedDay> = emptyList()

    /** Saves [p], replacing the one for its date; plans more than [PLAN_DAYS] older than it are dropped. */
    fun savePlan(p: PlannedDay) {}

    /** How the last background sync ended; null before the first one. */
    fun lastSync(): LastSync? = null
    fun saveLastSync(s: LastSync) {}

    /** The days the user has said which habits they had, oldest first; a day never answered is absent. */
    fun habitDays(): List<HabitDay> = emptyList()

    /** Saves the habits of [date], replacing any answer there; an empty set is "none of these" and null forgets the answer. */
    fun saveHabits(date: LocalDate, habits: Set<Habit>?) {}

    /** The time zones the phone has been in; empty before the first is saved. */
    fun zones(): ZoneHistory = ZoneHistory.NONE
    fun saveZones(z: ZoneHistory) {}

    /** Nights with no recorded sleep that Elio counts anyway, dated [from] or later, oldest first. */
    fun missedNights(from: LocalDate): List<MissedNight> = emptyList()

    /** Saves [n], replacing any stored for its date. */
    fun saveMissedNight(n: MissedNight) {}

    /** Everything only Elio holds, as a [BackupFile] JSON; null for stores that cannot export. */
    fun exportBackup(nowMs: Long): String? = null

    /** Merges a [BackupFile] JSON in (see [Backup.merge]); throws [BackupException] when the file is not one. */
    fun importBackup(text: String): BackupResult = throw BackupException("This phone's storage can't import a backup.")

    companion object {
        /** Days a plan is kept for; the comparison reads six weeks. */
        const val PLAN_DAYS = 120L
    }
}
