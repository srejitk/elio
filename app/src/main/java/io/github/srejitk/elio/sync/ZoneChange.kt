package io.github.srejitk.elio.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.srejitk.elio.app.ElioApp
import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.notify.NudgeScheduler
import kotlinx.coroutines.CancellationException

/**
 * The phone landed in another time zone. The reminders already set were timed for the old one, so they are dropped at
 * once and [ZoneChangeWorker] plans the day again, whether or not the app is opened.
 */
class ZoneChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIMEZONE_CHANGED) return
        NudgeScheduler.sync(context, emptyList())
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ZoneChangeWorker>().build(),
        )
    }

    companion object {
        const val WORK_NAME = "elio-zone-change"
    }
}

/** Notes the new zone, rebuilds Today (which redraws the widget) and sets its reminders. */
class ZoneChangeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as? ElioApp)?.container ?: return Result.retry()
        return replan(
            noteZone = { container.repository.zones() },
            publish = { container.publisher.publish() },
            schedule = { NudgeScheduler.replan(applicationContext, it, container.clock.instant()) },
        )
    }

    companion object {
        /** Without background access to Health Connect there is no plan to make: the next time the app opens, it makes one. */
        internal suspend fun replan(noteZone: () -> Unit, publish: suspend () -> DayModel?, schedule: (DayModel) -> Unit): Result = try {
            noteZone()
            publish()?.let(schedule)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Diag.failed("replan after a zone change", e)
            Result.success()
        } catch (e: Exception) {
            Diag.failed("replan after a zone change", e)
            Result.retry()
        }
    }
}
