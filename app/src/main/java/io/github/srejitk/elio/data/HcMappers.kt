package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.HrSample
import io.github.srejitk.elio.engine.Source
import io.github.srejitk.elio.engine.Stage
import io.github.srejitk.elio.engine.StageSpan
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import androidx.health.connect.client.records.ExerciseSessionRecord as Ex
import androidx.health.connect.client.records.SleepSessionRecord as Sl

/** Pure mapping helpers between Health Connect constants and engine models. */
object HcMappers {
    const val ZEPP_PACKAGE = "com.huami.watch.hmwatchmanager"
    const val TITLE_PREFIX = "Elio · "

    fun activityOf(exerciseType: Int): Activity = when (exerciseType) {
        Ex.EXERCISE_TYPE_RUNNING, Ex.EXERCISE_TYPE_RUNNING_TREADMILL -> Activity.RUN
        Ex.EXERCISE_TYPE_WALKING, Ex.EXERCISE_TYPE_HIKING -> Activity.WALK
        Ex.EXERCISE_TYPE_TABLE_TENNIS -> Activity.TABLE_TENNIS
        Ex.EXERCISE_TYPE_BADMINTON -> Activity.BADMINTON
        Ex.EXERCISE_TYPE_GUIDED_BREATHING -> Activity.MEDITATION
        Ex.EXERCISE_TYPE_STRENGTH_TRAINING, Ex.EXERCISE_TYPE_WEIGHTLIFTING, Ex.EXERCISE_TYPE_CALISTHENICS -> Activity.STRENGTH
        else -> Activity.OTHER
    }

    private val KEYWORDS: List<Pair<Regex, Activity>> = listOf(
        Regex("table tennis|ping ?pong") to Activity.TABLE_TENNIS,
        Regex("badminton") to Activity.BADMINTON,
        Regex("\\b(runs?|running|jogs?|jogging)\\b") to Activity.RUN,
        Regex("\\b(walks?|walking|hikes?|hiking)\\b") to Activity.WALK,
        Regex("strength|\\b(weights|weight training|weightlifting|gym)\\b") to Activity.STRENGTH,
        Regex("meditat|breath") to Activity.MEDITATION,
    )

    /** Activity from free text (a record's title or notes) by keyword; OTHER when nothing matches. */
    fun activityOfText(vararg texts: String?): Activity {
        for (t in texts) {
            val norm = t?.lowercase()?.replace(Regex("[-_·]"), " ")?.replace(Regex("\\s+"), " ")?.trim() ?: continue
            if (norm.isEmpty()) continue
            KEYWORDS.firstOrNull { it.first.containsMatchIn(norm) }?.let { return it.second }
        }
        return Activity.OTHER
    }

    /** [activityOf], falling back to [title] then [notes] when the type alone says OTHER (Zepp often writes OTHER_WORKOUT). */
    fun activityOf(exerciseType: Int, title: String?, notes: String? = null): Activity =
        activityOf(exerciseType).takeIf { it != Activity.OTHER } ?: activityOfText(title, notes)

    /**
     * The activity to show for [s]: the user's pick for this session ([overrides], by id), else what they taught
     * Elio for its app's raw Health Connect type ([learned], keyed by [learnKey]), else [activityOf] on its raw fields.
     * Elio's own sessions, everyday activity and sessions without raw fields keep their activity.
     */
    fun resolve(s: ActivitySession, overrides: Map<String, Activity>, learned: Map<String, Activity>): Activity {
        if (s.source == Source.ELIO || s.activity == Activity.EVERYDAY) return s.activity
        overrides[s.id]?.let { return it }
        val t = s.hcType ?: return s.activity
        return learned[learnKey(originOf(s), t)] ?: activityOf(t, s.hcTitle, s.hcNotes)
    }

    /** Package that wrote [s]: its [ActivitySession.origin], or Zepp for Zepp sessions saved before origins were kept. */
    fun originOf(s: ActivitySession): String =
        s.origin ?: if (s.source == Source.ZEPP) ZEPP_PACKAGE else ""

    /**
     * Key for an activity learned for raw type [hcType] from app [origin]: one app's mapping never clobbers
     * another's (Zepp's OTHER_WORKOUT can be table tennis while Samsung Health's is something else).
     */
    fun learnKey(origin: String, hcType: Int): String = "$origin#$hcType"

    /** True for a package Elio itself wrote with (this build or a side-by-side debug build). */
    fun isOwn(pkg: String, ownPackage: String): Boolean =
        pkg == ownPackage || pkg.startsWith(ELIO_PACKAGE_PREFIX)

    private const val ELIO_PACKAGE_PREFIX = "io.github.srejitk.elio"

    fun sourceOf(pkg: String): Source = if (pkg == ZEPP_PACKAGE) Source.ZEPP else Source.OTHER

    /** Session id for a Health Connect exercise record: Zepp ids keep their old "zepp-" form so corrections still apply. */
    fun sessionId(pkg: String, recordId: String): String =
        if (pkg == ZEPP_PACKAGE) "zepp-$recordId" else "hc-$recordId"

    private val APP_NAMES: Map<String, String> = mapOf(
        ZEPP_PACKAGE to "Zepp",
        "com.sec.android.app.shealth" to "Samsung Health",
        "com.google.android.apps.fitness" to "Google Fit",
        "com.google.android.apps.healthdata" to "Health Connect",
        "com.strava" to "Strava",
        "com.garmin.android.apps.connectmobile" to "Garmin Connect",
        "com.fitbit.FitbitMobile" to "Fitbit",
        "com.mi.health" to "Mi Fitness",
        "com.xiaomi.wearable" to "Mi Fitness",
        "com.ouraring.oura" to "Oura",
        "com.whoop.android" to "WHOOP",
        "com.withings.wiscale2" to "Withings",
        "com.nike.plusgps" to "Nike Run Club",
    )
    private val GENERIC_SEGMENTS = setOf("com", "org", "net", "android", "app", "apps", "mobile", "health", "fitness")

    /** A readable name for app [pkg]: a known app's name, else its most telling package segment ("com.foo.bar" -> "Bar"). */
    fun appName(pkg: String?): String {
        if (pkg.isNullOrBlank()) return "another app"
        APP_NAMES[pkg]?.let { return it }
        val seg = pkg.split('.').lastOrNull { it.isNotBlank() && it.lowercase() !in GENERIC_SEGMENTS } ?: pkg
        return seg.replaceFirstChar { it.uppercase() }
    }

    /**
     * Drops sessions that mostly repeat a higher-priority one: Elio's own beat Zepp's, Zepp's beat other apps'
     * (two apps often mirror the same workout). Elio's are always kept; another is dropped when more than half of it is covered by one
     * kept before it. Everyday activity passes through untouched; it is derived from what remains.
     */
    fun dedupe(sessions: List<ActivitySession>, now: Instant): List<ActivitySession> {
        val (everyday, recorded) = sessions.partition { it.activity == Activity.EVERYDAY }
        val ordered = recorded.sortedWith(
            compareBy<ActivitySession> { it.source.ordinal }
                .thenByDescending { Duration.between(it.start, it.end ?: now).toMillis() }
                .thenBy { it.start },
        )
        val kept = mutableListOf<ActivitySession>()
        for (s in ordered) if (s.source == Source.ELIO || kept.none { mostlyCovers(it, s, now) }) kept += s
        return (kept + everyday).sortedBy { it.start }
    }

    /** True when more than 50% of [s]'s duration is covered by [by]. */
    fun mostlyCovers(by: ActivitySession, s: ActivitySession, now: Instant): Boolean {
        val sEnd = s.end ?: now
        val total = Duration.between(s.start, sEnd).toMillis()
        if (total <= 0) return false
        val a = maxOf(s.start, by.start)
        val b = minOf(sEnd, by.end ?: now)
        return Duration.between(a, b).toMillis() * 2 > total
    }

    /** An other-app sample closer than this to an accepted one is the same moment seen twice. */
    const val HR_FILL_GAP_SEC = 150L

    /**
     * One HR series from several sources, best first: [layers][0] is Elio's own strap (the most accurate, and it only
     * exists during sessions), then Zepp's, then the other apps'. Each later layer only fills where the series so far
     * has no sample within [HR_FILL_GAP_SEC], so two devices worn together are not double counted and a window the
     * strap and Zepp missed entirely falls back to the other apps.
     */
    fun mergeHr(layers: List<List<HrSample>>): List<HrSample> {
        var acc = layers.firstOrNull().orEmpty().sortedBy { it.at }
        for (layer in layers.drop(1)) {
            val times = acc.map { it.at.epochSecond }.toLongArray()
            val add = layer.filter { s -> !near(times, s.at.epochSecond) }
            if (add.isNotEmpty()) acc = (acc + add).sortedBy { it.at }
        }
        return acc
    }

    private fun near(sorted: LongArray, t: Long): Boolean {
        if (sorted.isEmpty()) return false
        var i = java.util.Arrays.binarySearch(sorted, t)
        if (i >= 0) return true
        i = -i - 1
        return (i < sorted.size && sorted[i] - t <= HR_FILL_GAP_SEC) || (i > 0 && t - sorted[i - 1] <= HR_FILL_GAP_SEC)
    }

    /**
     * Records per [key] (e.g. the night's wake date) from one app only: Zepp's when it has any for that key, else the
     * other app with the most total [duration] there, so a night Zepp missed comes from one other app, not from two.
     */
    fun <T> preferZepp(items: List<T>, key: (T) -> Any, origin: (T) -> String, duration: (T) -> Long): List<T> =
        items.groupBy(key).values.flatMap { group ->
            val byOrigin = group.groupBy(origin)
            byOrigin[ZEPP_PACKAGE] ?: byOrigin.values.maxBy { g -> g.sumOf(duration) }
        }

    private val TYPE_NAMES: Map<Int, String> = mapOf(
        Ex.EXERCISE_TYPE_OTHER_WORKOUT to "OTHER_WORKOUT",
        Ex.EXERCISE_TYPE_BADMINTON to "BADMINTON",
        Ex.EXERCISE_TYPE_BIKING to "BIKING",
        Ex.EXERCISE_TYPE_BIKING_STATIONARY to "BIKING_STATIONARY",
        Ex.EXERCISE_TYPE_BOOT_CAMP to "BOOT_CAMP",
        Ex.EXERCISE_TYPE_CALISTHENICS to "CALISTHENICS",
        Ex.EXERCISE_TYPE_DANCING to "DANCING",
        Ex.EXERCISE_TYPE_ELLIPTICAL to "ELLIPTICAL",
        Ex.EXERCISE_TYPE_EXERCISE_CLASS to "EXERCISE_CLASS",
        Ex.EXERCISE_TYPE_GUIDED_BREATHING to "GUIDED_BREATHING",
        Ex.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to "HIIT",
        Ex.EXERCISE_TYPE_HIKING to "HIKING",
        Ex.EXERCISE_TYPE_PILATES to "PILATES",
        Ex.EXERCISE_TYPE_RACQUETBALL to "RACQUETBALL",
        Ex.EXERCISE_TYPE_ROWING_MACHINE to "ROWING_MACHINE",
        Ex.EXERCISE_TYPE_RUNNING to "RUNNING",
        Ex.EXERCISE_TYPE_RUNNING_TREADMILL to "RUNNING_TREADMILL",
        Ex.EXERCISE_TYPE_SQUASH to "SQUASH",
        Ex.EXERCISE_TYPE_STRENGTH_TRAINING to "STRENGTH_TRAINING",
        Ex.EXERCISE_TYPE_STRETCHING to "STRETCHING",
        Ex.EXERCISE_TYPE_SWIMMING_POOL to "SWIMMING_POOL",
        Ex.EXERCISE_TYPE_TABLE_TENNIS to "TABLE_TENNIS",
        Ex.EXERCISE_TYPE_TENNIS to "TENNIS",
        Ex.EXERCISE_TYPE_WALKING to "WALKING",
        Ex.EXERCISE_TYPE_WEIGHTLIFTING to "WEIGHTLIFTING",
        Ex.EXERCISE_TYPE_YOGA to "YOGA",
    )

    /** Short Health Connect constant name for common exercise types ("OTHER_WORKOUT"), null when not in the table. */
    fun exerciseTypeName(t: Int): String? = TYPE_NAMES[t]

    fun exerciseTypeOf(a: Activity): Int = when (a) {
        Activity.RUN -> Ex.EXERCISE_TYPE_RUNNING
        Activity.WALK -> Ex.EXERCISE_TYPE_WALKING
        Activity.TABLE_TENNIS -> Ex.EXERCISE_TYPE_TABLE_TENNIS
        Activity.BADMINTON -> Ex.EXERCISE_TYPE_BADMINTON
        Activity.MEDITATION -> Ex.EXERCISE_TYPE_GUIDED_BREATHING
        Activity.STRENGTH -> Ex.EXERCISE_TYPE_STRENGTH_TRAINING
        // never written: everyday activity is derived, not a workout
        Activity.OTHER, Activity.EVERYDAY -> Ex.EXERCISE_TYPE_OTHER_WORKOUT
    }

    /** Which Health Connect record an Elio meditation is written as. */
    enum class MeditationTarget { MINDFULNESS, EXERCISE }

    /**
     * Mindfulness minutes need the provider to support them and the user to have allowed the write; otherwise
     * the session is kept as the guided-breathing exercise it has always been. Never both.
     */
    fun meditationTarget(featureAvailable: Boolean, permissionGranted: Boolean): MeditationTarget =
        if (featureAvailable && permissionGranted) MeditationTarget.MINDFULNESS else MeditationTarget.EXERCISE

    /**
     * An Elio session from one of Elio's own mindfulness records, or null when [clientRecordId] is not a session's.
     * Only meditation is ever written as mindfulness, so that is the activity restored.
     */
    fun ownMindfulnessSession(clientRecordId: String?, start: Instant, end: Instant, origin: String? = null): ActivitySession? {
        val id = sessionIdOfClient(clientRecordId) ?: return null
        return ActivitySession(id, Activity.MEDITATION, start, end, Source.ELIO, 0, origin = origin)
    }

    fun stageOf(hcStage: Int): Stage = when (hcStage) {
        Sl.STAGE_TYPE_AWAKE, Sl.STAGE_TYPE_AWAKE_IN_BED, Sl.STAGE_TYPE_OUT_OF_BED -> Stage.AWAKE
        Sl.STAGE_TYPE_DEEP -> Stage.DEEP
        Sl.STAGE_TYPE_REM -> Stage.REM
        else -> Stage.LIGHT // LIGHT, SLEEPING, UNKNOWN
    }

    private fun name(a: Activity) = when (a) {
        Activity.WALK -> "Walk"
        Activity.RUN -> "Run"
        Activity.TABLE_TENNIS -> "Table tennis"
        Activity.BADMINTON -> "Badminton"
        Activity.MEDITATION -> "Meditation"
        Activity.STRENGTH -> "Strength"
        Activity.OTHER -> "Workout"
        Activity.EVERYDAY -> "Everyday activity"
    }

    fun titleOf(a: Activity) = TITLE_PREFIX + name(a)

    private const val SESSION_CLIENT_PREFIX = "elio-session-"
    fun sessionClientId(id: String) = "$SESSION_CLIENT_PREFIX$id"

    /** The Elio session id a record's client id was made from, or null for a record Elio did not write as a session. */
    fun sessionIdOfClient(clientId: String?): String? =
        clientId?.takeIf { it.startsWith(SESSION_CLIENT_PREFIX) }?.removePrefix(SESSION_CLIENT_PREFIX)?.ifEmpty { null }
    private const val HR_CLIENT_PREFIX = "elio-hr-"

    /** Client id of the one HeartRateRecord holding the strap's HR for Elio session [sessionId]. */
    fun hrClientId(sessionId: String) = "$HR_CLIENT_PREFIX$sessionId"
    const val CAFFEINE_CLIENT_PREFIX = "elio-caffeine-"
    fun caffeineClientId(at: Instant) = "$CAFFEINE_CLIENT_PREFIX${at.toEpochMilli()}"
    const val WATER_CLIENT_PREFIX = "elio-water-"
    fun waterClientId(e: WaterEntry) = "$WATER_CLIENT_PREFIX${e.at.toEpochMilli()}-${e.ml}"

    /**
     * The zone a Health Connect record says it was made in. UTC counts as unknown: an app that does not bother writes
     * that, and reading a 07:00 wake as 01:30 would lose the night.
     */
    fun recordZone(offset: ZoneOffset?): ZoneId? = offset?.takeIf { it != ZoneOffset.UTC }

    /** Minutes asleep: non-awake stage time, or the whole span when no stages exist. */
    fun asleepMin(start: Instant, end: Instant, stages: List<StageSpan>): Int =
        if (stages.isEmpty()) Duration.between(start, end).toMinutes().toInt()
        else stages.filter { it.stage != Stage.AWAKE }
            .sumOf { Duration.between(it.start, it.end).seconds }.div(60).toInt()

    /** Zepp-origin step buckets sorted by start; other origins and empty counts dropped; duplicates of one slot keep the larger count. */
    fun zeppBuckets(records: List<Triple<String, Instant, Instant>>, counts: List<Long>): List<io.github.srejitk.elio.engine.StepBucket> =
        records.zip(counts)
            .filter { (r, n) -> r.first == ZEPP_PACKAGE && n > 0 }
            .groupBy { (r, _) -> r.second to r.third }
            .map { (k, v) -> io.github.srejitk.elio.engine.StepBucket(k.first, k.second, v.maxOf { it.second }.toInt()) }
            .sortedBy { it.start }
}
