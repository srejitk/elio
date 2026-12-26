package io.github.srejitk.elio.app

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import io.github.srejitk.elio.ble.StrapLog
import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.data.SyncOutcome
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.notify.NudgeScheduler
import io.github.srejitk.elio.notify.WakeNotifier
import io.github.srejitk.elio.notify.post
import io.github.srejitk.elio.session.SessionService
import io.github.srejitk.elio.sync.SyncWorker
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.ZoneId

class ElioApp : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // debug builds: log every disk read or write on the main thread, so a new one shows up in logcat at once
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().penaltyLog().build(),
            )
        }
        container = AppContainer.from(this)
        SessionService.controllerProvider = { container.session }
        container.session.restore()
        SyncWorker.syncRunner = backgroundRun(this, container)
        SyncWorker.recordOutcome = { container.store.saveLastSync(it) }
        SyncWorker.schedule(this)
        StrapLog.start(this)
    }
}

/**
 * What each background sync does: Health Connect into the store, then Today for the widget, the day's nudges and
 * the "Last night is in" notice, with the app closed.
 */
internal fun backgroundRun(context: Context, container: AppContainer): suspend (LocalDate, ZoneId) -> SyncOutcome {
    val notifier = WakeNotifier(
        publish = { container.publisher.publish() },
        now = { container.clock.instant() },
        notified = { container.store.lastWakeNotified() },
        saveNotified = { container.store.saveLastWakeNotified(it) },
        nudgesOff = { container.store.profile()?.nudgesOff.orEmpty() },
        plan = { NudgeScheduler.replan(context, it, container.clock.instant()) },
        post = { NudgeScheduler.post(context, NudgeKind.LAST_NIGHT_IN, it.title, it.text) },
    )
    return { today, zone ->
        val outcome = container.healthSync.sync(today, zone)
        // a failure here must not fail the sync that already succeeded
        if (outcome !is SyncOutcome.Skipped) {
            try { notifier.run() } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("nudges and wake notice", e) }
        }
        outcome
    }
}
