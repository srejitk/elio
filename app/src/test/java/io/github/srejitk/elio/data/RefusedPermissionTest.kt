package io.github.srejitk.elio.data

import android.content.Context
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*
import kotlin.reflect.KClass

/** The real Health Connect source, sync and store against a Health Connect where the user refused something. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RefusedPermissionTest {
    private val zone: ZoneId = ZoneId.systemDefault()
    private val clock = Clock.fixed(LocalDate.now(zone).atTime(12, 0).atZone(zone).toInstant(), zone)
    private val today = LocalDate.now(clock)
    private val hc = FakeHealthConnect(HealthConnectSource.PERMISSIONS)
    private lateinit var db: ElioDatabase
    private lateinit var store: RoomStore
    private lateinit var source: HealthSource
    private lateinit var repo: DayRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = ElioDatabase.inMemory(context)
        store = RoomStore(db).also { it.saveProfile(Profile(40, true, 75.0)) }
        val real = HealthConnectSource(context) { hc.client }
        // Robolectric has no Health Connect app; everything past this check is the real source
        source = object : HealthSource by real { override suspend fun available() = true }
        repo = DayRepository(source, store, clock)
        hc.records = (1L..5L).flatMap { ago ->
            val d = today.minusDays(ago)
            val bed = at(d, 0, 0)
            listOf(
                SleepSessionRecord(bed, null, bed.plusSeconds(7 * 3600), null, meta("s$ago")),
                HeartRateVariabilityRmssdRecord(bed.plusSeconds(3600), null, 50.0, meta("v$ago")),
                RestingHeartRateRecord(at(d, 7, 0), null, 52, meta("r$ago")),
                ExerciseSessionRecord(at(d, 9, 0), null, at(d, 9, 30), null, meta("e$ago"), ExerciseSessionRecord.EXERCISE_TYPE_RUNNING),
                HeartRateRecord(at(d, 9, 0), null, at(d, 9, 30), null, (0L until 30L).map { HeartRateRecord.Sample(at(d, 9, 0).plusSeconds(60 * it), 140) }, meta("h$ago")),
            )
        }
    }

    @After fun tearDown() { db.close() }

    private fun at(d: LocalDate, h: Int, m: Int): Instant = d.atTime(h, m).atZone(zone).toInstant()

    /** Written by Zepp: only the platform sets a record's origin, so it is set through the library's own constructor. */
    private fun meta(id: String): Metadata = Metadata.manualEntry(clientRecordId = id).also { m ->
        Metadata::class.java.getDeclaredField("dataOrigin").apply { isAccessible = true }.set(m, DataOrigin(HcMappers.ZEPP_PACKAGE))
        Metadata::class.java.getDeclaredField("id").apply { isAccessible = true }.set(m, id)
    }

    private fun read(k: KClass<out Record>) = HealthPermission.getReadPermission(k)
    private fun refuse(vararg p: String) { hc.granted = HealthConnectSource.PERMISSIONS - p.toSet() }
    private fun sync() = runBlocking { HealthSync(source, store, repo).sync(today, zone) }
    private fun snap() = runBlocking { repo.snapshot(today) }!!
    private fun stored(ago: Long) = store.pastDays(today.minusDays(ago), today.minusDays(ago)).values.single()

    @Test fun refusingAnyOneMinorPermissionStillSyncsAndReadsToday() {
        val minor = HealthConnectSource.PERMISSIONS - read(SleepSessionRecord::class) - read(HeartRateRecord::class)
        val broken = minor.filter { p ->
            refuse(p)
            store.saveSyncToken(null)
            runCatching { check(sync() == SyncOutcome.Full); snap(); check(stored(2).sleep != null) }.isFailure
        }
        assertEquals(emptyList<String>(), broken)
    }

    @Test fun withoutSleepOrHeartRateNothingSyncs() {
        for (k in listOf(SleepSessionRecord::class, HeartRateRecord::class)) {
            refuse(read(k))
            assertEquals(SyncOutcome.Skipped, sync())
        }
    }

    @Test fun onlySleepAndHeartRateIsEnough() {
        hc.granted = setOf(read(SleepSessionRecord::class), read(HeartRateRecord::class))
        assertEquals(SyncOutcome.Full, sync())
        assertEquals("the next sync goes by its token", SyncOutcome.Incremental(0), sync())
        val s = snap()
        assertTrue(s.nights.isNotEmpty() && s.nights.all { it.hrvMs == null && it.rhrBpm == null })
        assertNull(s.stepsToday)
        DayModelFactory.build(s)
    }

    @Test fun olderHistoryRefusedReadsTheLastThirtyDaysInstead() {
        hc.strictHistory = true
        refuse(HealthConnectSource.HISTORY)
        assertEquals(SyncOutcome.Full, sync())
        assertEquals(5, snap().sleepRecords.size)
    }

    @Test fun aRefusedBackgroundReadStillFailsRatherThanReadingAsEmpty() {
        // every permission by type is there, yet the read itself is refused: that is not "no data"
        val real = source
        source = object : HealthSource by real {
            override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> = throw SecurityException("background")
        }
        repo = DayRepository(source, store, clock)
        assertThrows(SecurityException::class.java) { sync() }
        assertNull(store.syncToken())
    }

    @Test fun allowingAPermissionLaterFillsInThePast() {
        refuse(read(ExerciseSessionRecord::class), read(HeartRateVariabilityRmssdRecord::class))
        sync(); snap()
        assertTrue(stored(3).zepp.isEmpty())
        assertNull(store.nightCache()!!.nights.last().hrvMs)

        refuse()
        assertEquals("a token that does not cover exercise is not trusted", SyncOutcome.Full, sync())
        assertEquals(1, stored(3).zepp.size)
        assertEquals(stored(3).sessions.sumOf { it.pts }, store.dailyPts()[today.minusDays(3)])
        assertTrue(store.nightCache()!!.nights.all { it.hrvMs == 50.0 && it.rhrBpm == 52.0 })
        assertEquals(SyncOutcome.Incremental(0), sync())
    }

    @Test fun allowingAPermissionAfterAFlightFillsTheRightNights() {
        hc.records = hc.records.filter { it !is HeartRateVariabilityRmssdRecord } + (1L..5L).map { ago ->
            HeartRateVariabilityRmssdRecord(at(today.minusDays(ago), 1, 0), null, 40.0 + ago, meta("w$ago"))
        }
        refuse(read(HeartRateVariabilityRmssdRecord::class))
        sync(); snap()
        val cached = store.nightCache()!!.nights.map { it.date }
        assertTrue(cached.isNotEmpty())

        // nine hours west, a 07:00 wake at home reads as the evening before
        val west = ZoneOffset.ofTotalSeconds(zone.rules.getOffset(clock.instant()).totalSeconds - 9 * 3600)
        repo = DayRepository(source, store, Clock.fixed(clock.instant().plusSeconds(3600), west))
        refuse()
        runBlocking { HealthSync(source, store, repo).sync(today, west) }
        assertEquals(cached.associateWith { 40.0 + (today.toEpochDay() - it.toEpochDay()) },
            store.nightCache()!!.nights.associate { it.date to it.hrvMs })
    }

    @Test fun takingAPermissionAwayKeepsWhatWasRead() {
        sync(); snap()
        val before = stored(3)
        val pts = store.dailyPts()
        assertEquals(1, before.zepp.size)

        refuse(read(ExerciseSessionRecord::class), read(HeartRateVariabilityRmssdRecord::class))
        assertEquals(SyncOutcome.Full, sync())
        assertEquals(before.zepp, stored(3).zepp)
        assertEquals(pts, store.dailyPts())
        assertTrue(store.nightCache()!!.nights.all { it.hrvMs == 50.0 })
    }

    @Test fun historyImportNeedsTheHistoryPermissionAndStartsOverAfterMoreIsAllowed() {
        refuse(HealthConnectSource.HISTORY)
        assertEquals(HistoryBackfillResult.Unavailable, runBlocking { HistoryBackfill(source, store, repo, clock).run() })
        refuse(read(ExerciseSessionRecord::class))
        sync()
        store.saveHistoryBackfillResumePoint(today.minusDays(400))
        refuse()
        sync()
        assertEquals(today.minusDays(DayRepository.BASELINE_DAYS.toLong()), store.historyBackfillResumePoint())
    }
}
