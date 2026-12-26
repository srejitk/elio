package io.github.srejitk.elio.data

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.Source
import io.github.srejitk.elio.engine.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HcMappersTest {
    @Test fun runningMapsToRun() {
        assertEquals(Activity.RUN, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING))
    }

    @Test fun tableTennisAndOthers() {
        assertEquals(Activity.TABLE_TENNIS, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS))
        assertEquals(Activity.WALK, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_WALKING))
        assertEquals(Activity.STRENGTH, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING))
        assertEquals(Activity.MEDITATION, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING))
        assertEquals(Activity.BADMINTON, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON))
    }

    @Test fun unknownTypeIsOther() {
        assertEquals(Activity.OTHER, HcMappers.activityOf(99999))
        assertEquals(Activity.OTHER, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_GOLF))
    }

    @Test fun moreTypesMap() {
        assertEquals(Activity.WALK, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_HIKING))
        assertEquals(Activity.STRENGTH, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING))
        assertEquals(Activity.STRENGTH, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS))
        assertEquals(Activity.RUN, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL))
        // other racquet sports are not table tennis (badminton has its own activity)
        for (t in listOf(ExerciseSessionRecord.EXERCISE_TYPE_TENNIS,
            ExerciseSessionRecord.EXERCISE_TYPE_SQUASH, ExerciseSessionRecord.EXERCISE_TYPE_RACQUETBALL)) {
            assertEquals(Activity.OTHER, HcMappers.activityOf(t))
        }
    }

    @Test fun textKeywords() {
        assertEquals(Activity.TABLE_TENNIS, HcMappers.activityOfText("TABLE TENNIS"))
        assertEquals(Activity.TABLE_TENNIS, HcMappers.activityOfText("Table-tennis"))
        assertEquals(Activity.TABLE_TENNIS, HcMappers.activityOfText("Ping Pong with a friend"))
        assertEquals(Activity.TABLE_TENNIS, HcMappers.activityOfText("pingpong"))
        assertEquals(Activity.TABLE_TENNIS, HcMappers.activityOfText("Elio · Table tennis"))
        assertEquals(Activity.RUN, HcMappers.activityOfText("Outdoor Running"))
        assertEquals(Activity.RUN, HcMappers.activityOfText("Morning jog"))
        assertEquals(Activity.WALK, HcMappers.activityOfText("Walking"))
        assertEquals(Activity.WALK, HcMappers.activityOfText("Hike"))
        assertEquals(Activity.STRENGTH, HcMappers.activityOfText("Strength Training"))
        assertEquals(Activity.STRENGTH, HcMappers.activityOfText("Free weights"))
        assertEquals(Activity.STRENGTH, HcMappers.activityOfText("Gym"))
        assertEquals(Activity.MEDITATION, HcMappers.activityOfText("Meditation"))
        assertEquals(Activity.MEDITATION, HcMappers.activityOfText("Breathing"))
        assertEquals(Activity.OTHER, HcMappers.activityOfText("Tennis"))
        assertEquals(Activity.BADMINTON, HcMappers.activityOfText("Badminton"))
        assertEquals(Activity.BADMINTON, HcMappers.activityOfText("Elio · Badminton"))
        // a shuttle run is a running drill, not badminton
        assertEquals(Activity.RUN, HcMappers.activityOfText("Shuttle run"))
        assertEquals(Activity.OTHER, HcMappers.activityOfText("Brunch"))
        assertEquals(Activity.OTHER, HcMappers.activityOfText(null, "", "  "))
        assertEquals(Activity.WALK, HcMappers.activityOfText(null, "dog walk"))
    }

    @Test fun otherFallsBackToTitleThenNotes() {
        val other = ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
        assertEquals(Activity.TABLE_TENNIS, HcMappers.activityOf(other, "Table Tennis"))
        assertEquals(Activity.RUN, HcMappers.activityOf(other, null, "easy run"))
        assertEquals(Activity.TABLE_TENNIS, HcMappers.activityOf(other, "Workout", "table tennis club"))
        assertEquals(Activity.OTHER, HcMappers.activityOf(other, null, null))
        // a specific type wins over the title
        assertEquals(Activity.RUN, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, "Table tennis"))
        assertEquals(Activity.OTHER, HcMappers.activityOf(ExerciseSessionRecord.EXERCISE_TYPE_TENNIS, "Tennis"))
    }

    @Test fun stageMapping() {
        assertEquals(Stage.DEEP, HcMappers.stageOf(SleepSessionRecord.STAGE_TYPE_DEEP))
        assertEquals(Stage.LIGHT, HcMappers.stageOf(SleepSessionRecord.STAGE_TYPE_SLEEPING))
        assertEquals(Stage.LIGHT, HcMappers.stageOf(SleepSessionRecord.STAGE_TYPE_LIGHT))
        assertEquals(Stage.REM, HcMappers.stageOf(SleepSessionRecord.STAGE_TYPE_REM))
        assertEquals(Stage.AWAKE, HcMappers.stageOf(SleepSessionRecord.STAGE_TYPE_AWAKE))
        assertEquals(Stage.AWAKE, HcMappers.stageOf(SleepSessionRecord.STAGE_TYPE_OUT_OF_BED))
    }

    @Test fun elioWritesUseElioTitle() {
        assertEquals("Elio · Run", HcMappers.titleOf(Activity.RUN))
        assertEquals("Elio · Table tennis", HcMappers.titleOf(Activity.TABLE_TENNIS))
        assertEquals("Elio · Badminton", HcMappers.titleOf(Activity.BADMINTON))
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON, HcMappers.exerciseTypeOf(Activity.BADMINTON))
        assertTrue(HcMappers.titleOf(Activity.OTHER).startsWith("Elio · "))
    }

    @Test fun clientRecordIdsAreStable() {
        assertEquals("elio-session-abc", HcMappers.sessionClientId("abc"))
        assertEquals("elio-hr-abc", HcMappers.hrClientId("abc"))
        assertEquals("elio-caffeine-1700000000000", HcMappers.caffeineClientId(java.time.Instant.ofEpochMilli(1700000000000)))
    }

    @Test fun exerciseTypeRoundTrips() {
        for (a in Activity.values()) if (a != Activity.OTHER && a != Activity.EVERYDAY) assertEquals(a, HcMappers.activityOf(HcMappers.exerciseTypeOf(a)))
    }

    @Test fun asleepMinExcludesAwake() {
        val t = java.time.Instant.parse("2026-01-01T22:00:00Z")
        val spans = listOf(
            io.github.srejitk.elio.engine.StageSpan(t, t.plusSeconds(3600), Stage.LIGHT),
            io.github.srejitk.elio.engine.StageSpan(t.plusSeconds(3600), t.plusSeconds(4200), Stage.AWAKE),
        )
        assertEquals(60, HcMappers.asleepMin(t, t.plusSeconds(4200), spans))
        assertEquals(70, HcMappers.asleepMin(t, t.plusSeconds(4200), emptyList()))
    }

    private val t0 = java.time.Instant.parse("2026-10-22T09:00:00Z")
    private fun zepp(id: String, type: Int?, title: String? = null) =
        ActivitySession(id, Activity.OTHER, t0, t0.plusSeconds(3600), Source.ZEPP, hcType = type, hcTitle = title)

    @Test fun resolveOverrideBeatsLearnedBeatsMapper() {
        val other = ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
        val s = zepp("zepp-a", other, "Morning run")
        // mapper alone: the title says run
        assertEquals(Activity.RUN, HcMappers.resolve(s, emptyMap(), emptyMap()))
        // learned type beats the mapper
        val learned = mapOf(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, other) to Activity.TABLE_TENNIS)
        assertEquals(Activity.TABLE_TENNIS, HcMappers.resolve(s, emptyMap(), learned))
        // the session's own override beats both
        assertEquals(Activity.WALK,
            HcMappers.resolve(s, mapOf("zepp-a" to Activity.WALK), learned))
        // learned applies by raw type only
        val tennis = zepp("zepp-b", ExerciseSessionRecord.EXERCISE_TYPE_TENNIS)
        assertEquals(Activity.OTHER, HcMappers.resolve(tennis, emptyMap(), learned))
        // and per app: Zepp's mapping does not apply to Samsung Health's OTHER_WORKOUT
        val samsung = s.copy(id = "hc-s", source = Source.OTHER, origin = "com.sec.android.app.shealth", hcTitle = null)
        assertEquals(Activity.OTHER, HcMappers.resolve(samsung, emptyMap(), learned))
        val samsungLearned = mapOf(HcMappers.learnKey("com.sec.android.app.shealth", other) to Activity.STRENGTH)
        assertEquals(Activity.STRENGTH, HcMappers.resolve(samsung, emptyMap(), learned + samsungLearned))
        assertEquals(Activity.TABLE_TENNIS, HcMappers.resolve(s, emptyMap(), learned + samsungLearned))
    }

    @Test fun resolveLeavesElioAndRawlessSessions() {
        val elio = ActivitySession("h1", Activity.RUN, t0, null, Source.ELIO)
        assertEquals(Activity.RUN, HcMappers.resolve(elio, mapOf("h1" to Activity.WALK), emptyMap()))
        val rawless = zepp("zepp-c", null).copy(activity = Activity.STRENGTH)
        assertEquals(Activity.STRENGTH, HcMappers.resolve(rawless, emptyMap(), mapOf(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 0) to Activity.WALK)))
        val everyday = ActivitySession("everyday-x", Activity.EVERYDAY, t0, t0, Source.ELIO, 40)
        assertEquals(Activity.EVERYDAY, HcMappers.resolve(everyday, mapOf("everyday-x" to Activity.RUN), emptyMap()))
    }

    @Test fun exerciseTypeNames() {
        assertEquals(0, ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT)
        assertEquals("OTHER_WORKOUT", HcMappers.exerciseTypeName(0))
        assertEquals("TABLE_TENNIS", HcMappers.exerciseTypeName(ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS))
        assertNull(HcMappers.exerciseTypeName(-42))
    }

    // ---- other apps ----

    private val samsung = "com.sec.android.app.shealth"
    private fun hr(sec: Long, bpm: Int) = io.github.srejitk.elio.engine.HrSample(t0.plusSeconds(sec), bpm)

    @Test fun sourcesIdsAndOwnPackages() {
        assertEquals(Source.ZEPP, HcMappers.sourceOf(HcMappers.ZEPP_PACKAGE))
        assertEquals(Source.OTHER, HcMappers.sourceOf(samsung))
        assertEquals("zepp-r1", HcMappers.sessionId(HcMappers.ZEPP_PACKAGE, "r1"))
        assertEquals("hc-r1", HcMappers.sessionId(samsung, "r1"))
        assertTrue(HcMappers.isOwn("io.github.srejitk.elio", "io.github.srejitk.elio"))
        assertTrue(HcMappers.isOwn("io.github.srejitk.elio.cloud", "io.github.srejitk.elio")) // side-by-side debug build
        assertTrue(!HcMappers.isOwn(samsung, "io.github.srejitk.elio"))
    }

    @Test fun appNames() {
        assertEquals("Samsung Health", HcMappers.appName(samsung))
        assertEquals("Google Fit", HcMappers.appName("com.google.android.apps.fitness"))
        assertEquals("Strava", HcMappers.appName("com.strava"))
        assertEquals("Zepp", HcMappers.appName(HcMappers.ZEPP_PACKAGE))
        assertEquals("Runkeeper", HcMappers.appName("com.fitnesskeeper.runkeeper"))
        assertEquals("another app", HcMappers.appName(null))
    }

    @Test fun mergeHrPrefersZeppAndFillsOnlyItsGaps() {
        val zepp = (0L until 10L).map { hr(it * 60, 100) } // 0..9 min
        val watch = (0L until 30L).map { hr(it * 60 + 30, 140) } // 0:30..29:30, same moments and beyond
        val m = HcMappers.mergeHr(listOf(zepp, watch))
        // inside Zepp's coverage only Zepp's samples; past it (from 12:00, more than 150 s after 9:00) the watch fills
        assertTrue(m.filter { it.at < t0.plusSeconds(10 * 60) }.all { it.bpm == 100 })
        assertEquals(10, m.count { it.bpm == 100 })
        assertEquals((11L until 30L).count { it * 60 + 30 - 9 * 60 > HcMappers.HR_FILL_GAP_SEC }, m.count { it.bpm == 140 })
        assertEquals(m.sortedBy { it.at }, m)
        // a window Zepp missed entirely comes from the other app
        assertEquals(watch, HcMappers.mergeHr(listOf(emptyList(), watch)))
        // a third app only fills what both before it missed
        val third = listOf(hr(40 * 60L, 120), hr(5 * 60L, 120))
        assertEquals(listOf(120), HcMappers.mergeHr(listOf(zepp, watch, third)).filter { it.bpm == 120 }.map { it.bpm })
    }

    @Test fun mergeHrStrapFirstThenZeppThenOthers() {
        val strap = (0L until 5L).map { hr(it * 60, 90) } // 0..4 min
        val zepp = (0L until 20L).map { hr(it * 60 + 30, 100) } // 0:30..19:30, the same minutes and beyond
        val other = (0L until 40L).map { hr(it * 60 + 15, 120) }
        val m = HcMappers.mergeHr(listOf(strap, zepp, other))
        // where the strap has samples (and 150 s around them) only the strap counts
        assertEquals(5, m.count { it.bpm == 90 })
        assertTrue(m.filter { it.at <= t0.plusSeconds(4 * 60 + HcMappers.HR_FILL_GAP_SEC) }.all { it.bpm == 90 })
        // then Zepp fills, then the other app only where neither reaches
        assertTrue(m.any { it.bpm == 100 })
        assertTrue(m.filter { it.bpm == 120 }.all { it.at > t0.plusSeconds(19 * 60 + 30 + HcMappers.HR_FILL_GAP_SEC) })
        assertTrue(m.any { it.bpm == 120 })
        assertEquals(m.sortedBy { it.at }, m)
        // a session with no strap is Zepp's, as before
        assertEquals(zepp, HcMappers.mergeHr(listOf(emptyList(), zepp)))
    }

    @Test fun preferZeppPerKeyElseOneOtherApp() {
        data class Rec(val night: Int, val origin: String, val min: Long)
        val recs = listOf(
            Rec(1, HcMappers.ZEPP_PACKAGE, 400), Rec(1, samsung, 450),
            Rec(2, samsung, 420), Rec(2, "com.google.android.apps.fitness", 300), Rec(2, samsung, 20),
        )
        val kept = HcMappers.preferZepp(recs, { it.night }, { it.origin }, { it.min })
        assertEquals(listOf(Rec(1, HcMappers.ZEPP_PACKAGE, 400), Rec(2, samsung, 420), Rec(2, samsung, 20)), kept)
    }

    @Test fun dedupePrefersElioThenZeppThenOtherApps() {
        fun s(id: String, src: Source, fromMin: Long, toMin: Long, origin: String? = null) =
            ActivitySession(id, Activity.RUN, t0.plusSeconds(fromMin * 60), t0.plusSeconds(toMin * 60), src, origin = origin)
        val now = t0.plusSeconds(86_400)
        val list = listOf(
            s("h", Source.ELIO, 0, 60),
            s("zepp-dup", Source.ZEPP, 2, 62),
            s("hc-dup", Source.OTHER, 5, 55, samsung),
            s("hc-a", Source.OTHER, 120, 180, samsung), // only other apps saw this one
            s("hc-a2", Source.OTHER, 125, 170, "com.google.android.apps.fitness"), // a mirror of it
            s("zepp-b", Source.ZEPP, 240, 270),
            s("hc-b", Source.OTHER, 238, 268, samsung),
            s("hc-short", Source.OTHER, 300, 310, samsung), // inside zepp-long: dropped
            s("zepp-long", Source.ZEPP, 290, 400),
            s("zepp-c", Source.ZEPP, 500, 510),
            s("hc-long", Source.OTHER, 450, 600, samsung), // holds zepp-c but is mostly its own: both stay
        )
        val kept = HcMappers.dedupe(list, now).map { it.id }
        assertEquals(listOf("h", "hc-a", "zepp-b", "zepp-long", "hc-long", "zepp-c"), kept)
        // everyday activity is never deduped
        val everyday = ActivitySession("everyday-1", Activity.EVERYDAY, t0, t0.plusSeconds(3600), Source.ELIO, 40)
        assertEquals(listOf("h", "everyday-1"), HcMappers.dedupe(listOf(list[0], everyday), now).map { it.id })
    }

    @Test fun sessionIdRoundTripsThroughClientId() {
        assertEquals("abc-1", HcMappers.sessionIdOfClient(HcMappers.sessionClientId("abc-1")))
        assertNull(HcMappers.sessionIdOfClient("elio-caffeine-123"))
        assertNull(HcMappers.sessionIdOfClient(null))
        assertNull(HcMappers.sessionIdOfClient("elio-session-"))
    }

    @Test fun meditationIsMindfulnessOnlyWhenSupportedAndAllowed() {
        val m = HcMappers.MeditationTarget.MINDFULNESS
        val e = HcMappers.MeditationTarget.EXERCISE
        assertEquals(m, HcMappers.meditationTarget(featureAvailable = true, permissionGranted = true))
        // each missing half keeps today's guided-breathing exercise; never both, never neither
        assertEquals(e, HcMappers.meditationTarget(featureAvailable = true, permissionGranted = false))
        assertEquals(e, HcMappers.meditationTarget(featureAvailable = false, permissionGranted = true))
        assertEquals(e, HcMappers.meditationTarget(featureAvailable = false, permissionGranted = false))
    }

    @Test fun ownMindfulnessRecordRestoresAsElioMeditation() {
        val t0 = Instant.parse("2026-11-01T07:00:00Z")
        val s = HcMappers.ownMindfulnessSession(HcMappers.sessionClientId("m-1"), t0, t0.plusSeconds(600), "io.github.srejitk.elio")!!
        assertEquals("m-1", s.id)
        assertEquals(Activity.MEDITATION, s.activity)
        assertEquals(Source.ELIO, s.source)
        assertEquals(t0, s.start)
        assertEquals(t0.plusSeconds(600), s.end)
        assertEquals(0, s.pts)
        assertEquals("io.github.srejitk.elio", s.origin)
        // a record Elio did not write as a session, or one with no client id (another app's), is not restored
        assertNull(HcMappers.ownMindfulnessSession("elio-caffeine-1", t0, t0.plusSeconds(60)))
        assertNull(HcMappers.ownMindfulnessSession("someone-elses", t0, t0.plusSeconds(60)))
        assertNull(HcMappers.ownMindfulnessSession(null, t0, t0.plusSeconds(60)))
    }

    @Test fun mindfulnessPermissionsAreOptionalNotRequired() {
        val w = "android.permission.health.WRITE_MINDFULNESS"
        val r = "android.permission.health.READ_MINDFULNESS"
        assertEquals(w, HealthConnectSource.MINDFULNESS_WRITE)
        assertEquals(r, HealthConnectSource.MINDFULNESS_READ)
        assertTrue(w in HealthConnectSource.OPTIONAL && r in HealthConnectSource.OPTIONAL)
        // users who granted everything before mindfulness existed stay fully connected
        assertTrue(w !in HealthConnectSource.REQUIRED && r !in HealthConnectSource.REQUIRED)
        assertTrue(w in HealthConnectSource.PERMISSIONS && r in HealthConnectSource.PERMISSIONS)
    }

    @Test fun mindfulnessPermissionsAreOnlyAskedForWhereSupported() {
        val w = HealthConnectSource.MINDFULNESS_WRITE
        val r = HealthConnectSource.MINDFULNESS_READ
        assertEquals(HealthConnectSource.PERMISSIONS, HealthConnectSource.permissionsFor(true))
        assertEquals(HealthConnectSource.OPTIONAL, HealthConnectSource.optionalFor(true))
        val without = HealthConnectSource.permissionsFor(false)
        assertTrue(w !in without && r !in without)
        // everything else, required and optional, is still asked for
        assertEquals(HealthConnectSource.PERMISSIONS - setOf(w, r), without)
        assertTrue(HealthConnectSource.REQUIRED.all { it in without })
        assertEquals(HealthConnectSource.OPTIONAL - setOf(w, r), HealthConnectSource.optionalFor(false))
    }
}
