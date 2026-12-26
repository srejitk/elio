package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.data.DayRepository
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.data.HealthSync
import io.github.srejitk.elio.data.LastSync
import io.github.srejitk.elio.data.Perf
import io.github.srejitk.elio.data.SyncOutcome
import io.github.srejitk.elio.data.SyncResult
import io.github.srejitk.elio.ui.state.TodayBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.util.Collections

/** Reads the day: the full refresh from Health Connect, the quick rebuild from the store, and the past days screens page back to. */
internal class DayLoader(private val state: DayState, private val healthSync: HealthSync?) {
    /** A note from the store that its file was unreadable; shown with the next refresh result. */
    // runRefresh writes these off the main thread (state.container.io); the UI reads them on it
    @Volatile private var recoveryNote: String? = state.container.store.takeRecoveryNote()

    /** True once Health Connect being down has been announced, so the notice comes once per outage. */
    @Volatile private var downAnnounced = false

    private val _syncing = MutableStateFlow(false)

    /** True while a refresh (which includes the Health Connect sync) is running; drives "Syncing\u2026" and the Sync now button. */
    val syncing: StateFlow<Boolean> = _syncing

    // added on the main thread, removed when the IO load finishes
    private val loadingWeeks: MutableSet<LocalDate> = Collections.synchronizedSet(mutableSetOf())

    private var refreshing = false

    private var rerun = false

    @Volatile private var lastFullRefreshMs: Long? = null

    private var skipNextThrottle = false

    /** Milliseconds on a clock that only moves forward; tests replace it. */
    internal var monotonicMs: () -> Long = { System.nanoTime() / 1_000_000 }

    /**
     * Reads everything again: Health Connect sync, today's snapshot, past days. One runs at a time; a call while one
     * is running asks for exactly one more run after it, so callers never wait and none is lost.
     */
    fun refresh() {
        if (refreshing) { rerun = true; return }
        refreshing = true
        _syncing.value = true
        if (state.model.value == null) state.loadFailed.value = false
        state.scope.launch {
            try {
                // Health Connect reads and the store's disk-only tables (strap heart rate, past days) stay off the main thread
                withContext(state.container.io) {
                    retryUnsyncedWater()
                    runRefresh()
                }
            } finally {
                refreshing = false
                if (!rerun) _syncing.value = false
                if (rerun) { rerun = false; refresh() }
            }
        }
    }

    private suspend fun retryUnsyncedWater() {
        for (e in state.unsyncedWater.value) {
            try {
                if (state.container.health.available()) { state.container.health.writeWater(e); state.unsyncedWater.value -= e }
            } catch (c: CancellationException) { throw c } catch (x: Exception) { Diag.failed("water retry", x) } // stays in unsyncedWater
        }
    }

    /**
     * [refresh] for coming back to the app: skipped when a full refresh finished under [RESUME_THROTTLE_MS] ago, unless
     * there is no model yet, the last load failed, or the user just left for Zepp or Health Connect ([leftForOtherApp]).
     */
    fun refreshOnResume() {
        val last = lastFullRefreshMs
        val fresh = last != null && monotonicMs() - last < RESUME_THROTTLE_MS
        val force = skipNextThrottle
        skipNextThrottle = false
        if (state.model.value == null || state.loadFailed.value || force || !fresh || zoneMoved()) refresh()
    }

    /** True when the phone has changed time zone since the model was built: bedtime and the rest are on the old clock. */
    private fun zoneMoved(): Boolean = state.model.value?.let { it.snapshot.zone != state.container.clock.zone } == true

    /** The user is going to another app to sync or grant access; the next resume reads again however recent the last read. */
    fun leftForOtherApp() { skipNextThrottle = true }

    /** Rebuilds the model from the store when it was built more than [STALE_MODEL_MIN] minutes ago, so Wind down's "Now" is current. */
    fun refreshIfStale() {
        val m = state.model.value ?: return
        if (zoneMoved() || Duration.between(m.snapshot.now, state.container.clock.instant()).toMinutes() > STALE_MODEL_MIN) refreshLocal()
    }

    /**
     * Rebuilds the model from what the store holds (doses, check-ins, Elio sessions, profile) on top of the last
     * Health Connect reads, with no Health Connect call. For changes that only touch the store. Falls back to
     * [refresh] when there is no model, the logical day has turned, the phone has changed time zone, a full refresh is running (it may have read the
     * store before this change), or the rebuild fails. Caches (Today file, daily points) are written only when the
     * model came from a Health Connect read.
     */
    fun refreshLocal() {
        val m = state.model.value
        val now = state.container.clock.instant()
        val zone = state.container.clock.zone
        // the logical day turns on a timer before the wake target, not only at midnight
        val day = m?.let { state.logicalDay(now.atZone(zone).toLocalDate(), it.snapshot.sleepRecords, true) }
        if (m == null || refreshing || day != m.snapshot.date || zoneMoved()) {
            refresh(); return
        }
        state.scope.launch {
            try {
                // the snapshot reads the strap's heart-rate minutes from disk: built off the main thread, published on it
                val next = withContext(state.container.io) { DayModelFactory.build(state.container.repository.localSnapshot(m.snapshot)) }
                // a full refresh that finished meanwhile is newer; leave its model alone
                if (state.model.value !== m && state.model.value?.snapshot?.date != m.snapshot.date) return@launch
                state.show(next)
                if (lastFullRefreshMs != null) {
                    state.container.todayCache.save(next.snapshot.date, state.today.value)
                    try { state.container.store.saveDailyPts(next.snapshot.date, next.spentPts) } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("saving daily points", e) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Diag.failed("local rebuild", e)
                refresh()
            }
        }
    }

    private suspend fun runRefresh() {
        run {
            val t0 = System.nanoTime()
            fun ms() = (System.nanoTime() - t0) / 1_000_000
            try {
                state.healthAvailable = state.container.health.available()
                // Say once per outage that Health Connect is down; the app keeps working on what is stored.
                if (state.healthAvailable) downAnnounced = false
                var failure: String? = if (!state.healthAvailable && !downAnnounced) HC_DOWN.also { downAnnounced = true } else null
                val today = state.container.clock.instant().atZone(state.container.clock.zone).toLocalDate()
                state.container.store.profile().let { p ->
                    state.needsFirstRun.value = p == null
                    if (p != null) state.publishProfile(p)
                }
                healthSync?.let { hs ->
                    try {
                        if (hs.sync(today, state.container.clock.zone) !is SyncOutcome.Skipped) clearFailedSync()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // keep the last model; with none yet, carry on with what the store holds
                        if (state.model.value != null) { state.error.value = state.failureText(e, "Could not sync"); return@run }
                        failure = failure ?: state.failureText(e, "Could not sync")
                    }
                }
                var day = today
                val snap = try {
                    // one sleep read covers today's and yesterday's windows: the logical day needs it before its snapshot
                    val window = state.container.repository.sleepWindow(today.minusDays(1))
                    if (window == null) null else {
                        day = state.logicalDay(today, state.container.repository.sleepFor(today, window), true)
                        state.container.repository.snapshot(day, window)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = state.failureText(e, "Could not refresh"); null
                }
                // Health Connect missing or denied: first load falls back to store-only data so the app stays usable.
                val read = snap ?: if (state.model.value == null) {
                    day = state.logicalDay(today, emptyList(), false)
                    state.container.repository.offlineSnapshot(day)
                } else null
                // a night Zepp recorded no sleep for, with the watch worn and synced past it, is counted as a night awake
                val use = if (snap != null && read != null) state.container.repository.withDetectedMissedNight(read) else read
                if (use == null) { (failure ?: recoveryNote.also { recoveryNote = null })?.let { state.error.value = it }; return@run }
                var m = DayModelFactory.build(use)
                // Today first: the past-day backfill below can take seconds and only refines the budget
                state.model.value = m
                state.loadFailed.value = false
                state.today.value = TodayBuilder.today(m, false)
                // Only ever set here: a refresh that finds nothing wrong must not wipe a message another action
                // (a refused discard, a blocked service) has just set and the snackbar has not shown yet.
                (failure ?: recoveryNote.also { recoveryNote = null })?.let { state.error.value = it }
                Perf.log("refresh: today published after ${ms()} ms")
                // the user is in the app after waking: the background "Last night is in" notice would only repeat what they see
                if (snap != null && m.wake != null && m.snapshot.date == today) {
                    try { state.container.store.saveLastWakeNotified(today) } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("saving wake notice", e) }
                }
                if (snap != null) {
                    state.container.todayCache.save(day, state.today.value)
                    // a cache for the Week chart and budget baseline: a full disk must not hide today
                    try {
                        state.container.store.saveDailyPts(day, m.spentPts)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // nothing to tell the user; saving a coffee or profile will say so if the disk is really full
                        Diag.failed("saving daily points", e)
                    }
                    val backfilled = try {
                        syncPast(day, m, snap)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        state.error.value = state.failureText(e, "Could not read past days"); false
                    }
                    // the budget baseline just gained days: rebuild so today's budget uses them
                    if (backfilled) {
                        m = DayModelFactory.build(state.container.repository.withPastPts(use))
                        state.model.value = m
                        state.today.value = TodayBuilder.today(m, false)
                        state.container.todayCache.save(day, state.today.value)
                    }
                    state.container.repository.keepPlan(m)
                }
                // an offline first load (Health Connect denied or down) must not hold off the read when the user returns
                if (snap != null) lastFullRefreshMs = monotonicMs()
                Perf.log("refresh: total ${ms()} ms")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.error.value = state.failureText(e, "Could not refresh")
                if (state.model.value == null) state.loadFailed.value = true
            }
        }
    }

    /**
     * This read made up for a background sync that stopped partway, so Now stops saying so. One that Health Connect
     * refused stays: reading with the app open says nothing about reading in the background.
     */
    private fun clearFailedSync() {
        try {
            val store = state.container.store
            if (store.lastSync()?.result == SyncResult.FAILED) store.saveLastSync(LastSync(SyncResult.OK, state.container.clock.instant()))
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("clearing the sync outcome", e) }
    }

    /**
     * Reads from Health Connect the baseline window (28 days) for days neither loaded nor already stored, plus
     * yesterday every time (Zepp often syncs it late), and persists their daily points. True when the stored baseline
     * changed. Days stored by an earlier run are not re-read; screens that chart sessions load them on demand.
     */
    private suspend fun syncPast(today: LocalDate, m: DayModel, snap: DaySnapshot): Boolean {
        val yesterday = today.minusDays(1)
        // days the store persists are a free read: show them without waiting on Health Connect
        val fromStore = state.container.store.pastDays(today.minusDays(DayRepository.BASELINE_DAYS.toLong()), yesterday)
        if (fromStore.isNotEmpty()) state.past.value = fromStore + state.past.value
        val have = state.past.value
        val stored = state.container.store.dailyPts()
        val synced = state.container.store.pastSyncedFrom()
        // a day is covered when stored, or read by an earlier sync (days backfill skips as empty have no stored points)
        val first = (DayRepository.BASELINE_DAYS downTo 1).map { today.minusDays(it.toLong()) }
            .firstOrNull { it == yesterday || (it !in have && it !in stored && (synced == null || it.isBefore(synced))) }
            ?: return false
        // a store that keeps no past days (fakes, or nothing synced yet) is read live, reusing the snapshot's sleep
        val days = if (fromStore.isEmpty()) state.container.repository.pastDays(first, yesterday, m.hr, snap.sleepRecords)
        else state.container.repository.pastDaysStored(first, yesterday, state.container.clock.zone).associateBy { it.date }
        state.past.value = state.past.value + days
        if (first != yesterday && (synced == null || first.isBefore(synced))) state.container.store.savePastSyncedFrom(first)
        return state.container.repository.backfill(today, days)
    }

    /** Loads the week holding [weekOf] from Health Connect when any of its past days is not loaded yet. */
    fun loadWeek(weekOf: LocalDate) {
        val m = state.model.value ?: return
        val today = m.snapshot.date
        val monday = weekOf.with(DayOfWeek.MONDAY)
        val sunday = monday.plusDays(6)
        val last = if (sunday.isBefore(today)) sunday else today.minusDays(1)
        if (last.isBefore(monday)) return
        loadPast(m, monday, last, "Could not read that week")
    }

    /** Loads the last [days] days before today when not loaded yet, for screens that chart recent sessions (body, HRV). */
    fun loadRecent(days: Int = RECENT_DAYS) {
        val m = state.model.value ?: return
        val today = m.snapshot.date
        loadPast(m, today.minusDays(days.toLong()), today.minusDays(1), "Could not read recent days")
    }

    private fun loadPast(m: DayModel, from: LocalDate, to: LocalDate, errorText: String) {
        val have = state.past.value
        if (generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.all { it in have }) return
        if (!loadingWeeks.add(from)) return
        state.scope.launch(state.container.io) {
            try {
                val stored = state.container.store.pastDays(from, to)
                if (stored.isNotEmpty()) state.past.value = stored + state.past.value
                val covered = state.past.value
                if (generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.all { it in covered }) return@launch
                if (!state.container.health.available()) return@launch
                val days = state.container.repository.pastDaysStored(from, to, state.container.clock.zone).associateBy { it.date }
                state.past.value = state.past.value + days
                state.container.repository.backfill(m.snapshot.date, days)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.error.value = state.failureText(e, errorText)
            } finally {
                loadingWeeks.remove(from)
            }
        }
    }
}

/** Days of sessions the body and HRV screens chart. */
internal const val RECENT_DAYS = 14

private const val RESUME_THROTTLE_MS = 60_000L
private const val STALE_MODEL_MIN = 15L
private const val HC_DOWN = "Health Connect isn't available, so Elio is using what's on this phone."
