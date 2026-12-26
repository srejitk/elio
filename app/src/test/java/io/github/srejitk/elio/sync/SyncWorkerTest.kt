package io.github.srejitk.elio.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker.Result
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.state.TodayBuilder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncWorkerTest {
    private lateinit var context: Context

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
    }

    @After fun tearDown() { SyncWorker.syncRunner = null; SyncWorker.recordOutcome = null }

    private fun run(): Result = runBlocking { TestListenableWorkerBuilder<SyncWorker>(context).build().doWork() }

    @Test fun test_worker_success_on_sync() {
        SyncWorker.syncRunner = { _, _ -> SyncOutcome.Incremental(2) }
        assertEquals(Result.success(), run())
    }

    @Test fun test_worker_retry_on_failure() {
        SyncWorker.syncRunner = { _, _ -> throw IllegalStateException("boom") }
        assertEquals(Result.retry(), run())
    }

    @Test fun test_worker_noop_without_background_permission() {
        SyncWorker.syncRunner = { _, _ -> SyncOutcome.Skipped }
        assertEquals(Result.success(), run())
    }

    @Test fun test_worker_security_exception_is_skipped_not_retry() {
        SyncWorker.syncRunner = { _, _ -> throw SecurityException("no background permission") }
        assertEquals(Result.success(), run())
    }

    /** Health Connect with the background read permission revoked: every read in a worker throws SecurityException. */
    private class NoBackgroundRead : HealthSource {
        private fun denied(): Nothing = throw SecurityException("android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND")
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true // the foreground set is still granted
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> = denied()
        override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> = denied()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals> = denied()
        override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> = denied()
        override suspend fun vo2(): Double? = denied()
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = denied()
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> = denied()
        override suspend fun weightKg(): Double? = denied()
        override suspend fun lastZeppRecordAt(): Instant? = denied()
        override suspend fun writeSession(s: ActivitySession) = denied()
        override suspend fun writeCaffeine(d: CaffeineDose) = denied()
        override suspend fun changeToken(): String? = denied()
    }

    @Test fun test_revoked_background_read_shows_on_today() {
        val db = ElioDatabase.inMemory(context)
        try {
            val store = RoomStore(db).apply { saveProfile(Profile(40, true, 75.0)) }
            val health = NoBackgroundRead()
            val zone = ZoneId.systemDefault()
            val repo = DayRepository(health, store, Clock.system(zone))
            SyncWorker.syncRunner = { today, z -> HealthSync(health, store, repo).sync(today, z) }
            SyncWorker.recordOutcome = { store.saveLastSync(it) }

            assertEquals(Result.success(), run()) // no retry loop on a refusal
            assertEquals(SyncResult.DENIED, store.lastSync()?.result)

            val snap = runBlocking { repo.offlineSnapshot(LocalDate.now(zone)) }!!
            val note = TodayBuilder.today(DayModelFactory.build(snap), false).syncNote
            assertNotNull(note)
            assertEquals("Background sync is paused", note!!.title)
            assertTrue(note.body.contains("Health Connect"))
        } finally { db.close() }
    }

    @Test fun test_outcomes_are_recorded() {
        val seen = mutableListOf<SyncResult>()
        SyncWorker.recordOutcome = { seen += it.result }
        SyncWorker.syncRunner = { _, _ -> SyncOutcome.Full }; run()
        SyncWorker.syncRunner = { _, _ -> throw IllegalStateException("boom") }; run()
        SyncWorker.syncRunner = { _, _ -> SyncOutcome.Skipped }; run()
        assertEquals(listOf(SyncResult.OK, SyncResult.FAILED), seen)
    }

    @Test fun test_failed_record_does_not_fail_the_sync() {
        SyncWorker.recordOutcome = { throw IllegalStateException("disk full") }
        SyncWorker.syncRunner = { _, _ -> SyncOutcome.Incremental(1) }
        assertEquals(Result.success(), run())
    }

    @Test fun test_ok_sync_clears_the_today_note() {
        val db = ElioDatabase.inMemory(context)
        try {
            val store = RoomStore(db).apply { saveProfile(Profile(40, true, 75.0)) }
            store.saveLastSync(LastSync(SyncResult.DENIED, Instant.now()))
            SyncWorker.recordOutcome = { store.saveLastSync(it) }
            SyncWorker.syncRunner = { _, _ -> SyncOutcome.Incremental(0) }
            run()
            assertEquals(SyncResult.OK, store.lastSync()?.result)
            val snap = runBlocking { DayRepository(NoBackgroundRead(), store, Clock.systemDefaultZone()).offlineSnapshot(LocalDate.now()) }!!
            assertNull(TodayBuilder.today(DayModelFactory.build(snap), false).syncNote)
        } finally { db.close() }
    }

    @Test fun test_schedule_is_unique_periodic() {
        SyncWorker.schedule(context)
        SyncWorker.schedule(context)
        val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork(SyncWorker.WORK_NAME).get()
        assertEquals(1, infos.size)
    }
}
