package io.github.srejitk.elio.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.srejitk.elio.app.ElioApp
import io.github.srejitk.elio.data.Diag
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Redraws the three widgets, then books the next redraw for the minute their words change (from the rules, not a
 * fixed timer): 11:00, last call, the session, wind-down. Between readings the cached Today is enough to draw them.
 */
object Widgets {
    private const val WORK = "elio-widgets-next"

    /** Never sooner than this: a run of changes a minute apart (a session's start) is not worth a wake-up each. */
    private const val MIN_DELAY_MS = 60_000L

    suspend fun updateAll(context: Context) {
        ElioWidget().updateAll(context)
        TonightWidget().updateAll(context)
        CoffeeWidget().updateAll(context)
        scheduleNext(context)
    }

    private fun scheduleNext(context: Context) {
        val container = (context.applicationContext as? ElioApp)?.container ?: return
        val now = System.currentTimeMillis()
        val next = WidgetModel.nextChangeMs(container.todayCache.load(), ZoneId.systemDefault(), now) ?: return
        val req = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInitialDelay((next - now).coerceAtLeast(MIN_DELAY_MS), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, req)
    }
}

/** Redraws the widgets at the moment their words change, and books the one after. */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            Widgets.updateAll(applicationContext)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Diag.failed("widget refresh", e)
        }
        return Result.success()
    }
}
