package io.github.srejitk.elio.app

import android.content.Context
import io.github.srejitk.elio.data.DayRepository
import io.github.srejitk.elio.data.HealthConnectSource
import io.github.srejitk.elio.data.HealthSource
import io.github.srejitk.elio.data.HealthSync
import io.github.srejitk.elio.data.HistoryBackfill
import io.github.srejitk.elio.data.LegacyImporter
import io.github.srejitk.elio.data.MainSafeStore
import io.github.srejitk.elio.data.RoomStore
import io.github.srejitk.elio.data.Store
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.session.SessionController
import io.github.srejitk.elio.session.SessionService
import io.github.srejitk.elio.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.time.Clock

class AppContainer(
    val store: Store,
    val health: HealthSource,
    val clock: Clock,
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    val startService: (Activity) -> Unit = {},
    val todayCache: TodayCache = NoTodayCache,
    /** Where the view model reads Health Connect and the store's disk-only tables. Tests leave it empty: inline. */
    val io: kotlin.coroutines.CoroutineContext = kotlin.coroutines.EmptyCoroutineContext,
) {
    val repository = DayRepository(health, store, clock)
    val session = SessionController(store, health, clock, scope)
    val healthSync = HealthSync(health, store, repository)
    val historyBackfill = HistoryBackfill(health, store, repository, clock)
    val publisher = TodayPublisher(repository, store, clock, todayCache)

    companion object {
        /** The Room-backed store underneath [AppContainer.store] (which also carries the one-time import recovery note). */
        fun roomOf(c: AppContainer): RoomStore? = (c.store as? MainSafeStore)?.room

        fun from(context: Context): AppContainer {
            val app = context.applicationContext
            val room = RoomStore(ElioDatabase.create(app))
            val debuggable = (app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            // the legacy import runs first on the disk thread, before memory fills; nothing reads the disk on main
            val store = MainSafeStore(room, startup = { LegacyImporter(File(app.filesDir, "elio.json"), room).run() }, strict = debuggable)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            return AppContainer(
                store,
                HealthConnectSource(app),
                PhoneClock,
                scope,
                startService = { SessionService.start(app, it) },
                io = Dispatchers.IO,
                // every saved Today redraws the home-screen widgets
                todayCache = NotifyingTodayCache(FileTodayCache(File(app.filesDir, "today.json"))) {
                    scope.launch { runCatching { Widgets.updateAll(app) } }
                },
            )
        }
    }
}
