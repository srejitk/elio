package io.github.srejitk.elio.sync

import android.content.Context
import androidx.work.*
import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.data.LastSync
import io.github.srejitk.elio.data.SyncOutcome
import io.github.srejitk.elio.data.SyncResult
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Background incremental Health Connect sync. The app wires [syncRunner] to its HealthSync and [recordOutcome] to its
 * store at startup, so Today and Settings can say when background sync has stopped.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        io.github.srejitk.elio.debug.FreshnessProbe.record(applicationContext, "worker")
        val run = syncRunner ?: return Result.retry() // app container not up yet
        return try {
            // Skipped (no profile yet, or Health Connect not set up) records nothing: the app itself says so
            if (run(LocalDate.now(), ZoneId.systemDefault()) !is SyncOutcome.Skipped) record(SyncResult.OK)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            // background read permission revoked: no retry loop, but Today and Settings say sync has stopped
            record(SyncResult.DENIED)
            Result.success()
        } catch (e: Exception) {
            Diag.failed("background sync", e)
            record(SyncResult.FAILED)
            Result.retry()
        }
    }

    private fun record(result: SyncResult) {
        try {
            recordOutcome?.invoke(LastSync(result, Instant.now()))
        } catch (e: Exception) {
            Diag.failed("recording the sync outcome", e) // the sync itself is unaffected
        }
    }

    companion object {
        const val WORK_NAME = "elio-health-sync"

        /** Set by the application (ElioApp) to `{ today, zone -> container.healthSync.sync(today, zone) }`. */
        @Volatile var syncRunner: (suspend (LocalDate, ZoneId) -> SyncOutcome)? = null

        /** Set by the application to save each run's outcome (`container.store.saveLastSync`). */
        @Volatile var recordOutcome: ((LastSync) -> Unit)? = null

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
