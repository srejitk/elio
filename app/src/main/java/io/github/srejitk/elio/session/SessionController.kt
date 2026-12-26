package io.github.srejitk.elio.session

import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.data.HealthSource
import io.github.srejitk.elio.data.LiveSnapshot
import io.github.srejitk.elio.data.Store
import io.github.srejitk.elio.data.ZoneRun
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.HrParams
import io.github.srejitk.elio.engine.HrSample
import io.github.srejitk.elio.engine.LoadEngine
import io.github.srejitk.elio.engine.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Schedules a one-shot block; returns a cancel function. Abstracted so tests can drive time manually. */
fun interface Scheduler {
    fun schedule(delayMs: Long, block: () -> Unit): () -> Unit
}

class SessionController(
    private val store: Store,
    private val health: HealthSource,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val scheduler: Scheduler = Scheduler { ms, block ->
        val job = scope.launch { delay(ms); block() }
        return@Scheduler { job.cancel() }
    },
) {
    private val _live = MutableStateFlow<LiveSnapshot?>(null)
    val live: StateFlow<LiveSnapshot?> = _live

    private val _strapRetries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Retry requests passed to [StrapHr.events] so a tap on Reconnecting scans right away. */
    val strapRetries: Flow<Unit> = _strapRetries

    /** Asks the strap flow to stop waiting for its reconnect delay and scan now. */
    fun retryStrap() { _strapRetries.tryEmit(Unit) }

    /**
     * Where a failure the user should hear about goes (the view model shows it as a snackbar). Failures here never
     * crash or stop the session; they are reported in plain words.
     */
    @Volatile var onProblem: ((String) -> Unit)? = null

    /** Tells the user [message] through [onProblem]. */
    fun report(message: String) { onProblem?.invoke(message) }

    private val lock = Any()
    private var session: ActivitySession? = null
    private var hr: HrParams = HrParams(60.0, 190.0, true)
    private var paused = false
    private var strap = false

    /** A strap has connected (or sent HR) at some point in this session. */
    private var strapSeen = false
    private var bpm: Int? = null
    private var accumMs = 0L
    private var runningSince: Instant? = null
    private var samples = mutableListOf<HrSample>()

    /** The strap's samples at their real times, for the summary: [samples] runs on an active-time axis. */
    private var timed = mutableListOf<HrSample>()
    private var recorded: Pair<String, List<HrSample>>? = null
    private val zoneMs = LongArray(5)
    private var runs = mutableListOf<ZoneRun>()
    private var lastSampleMs: Long? = null
    private var restoredPts = 0
    private var ended: ActivitySession? = null

    /** The last session that ended and was saved; the service turns it into a pointer to its summary. */
    @Volatile var lastSaved: ActivitySession? = null
        private set
    private var cancelFinalize: (() -> Unit)? = null

    private fun activeMs(): Long =
        accumMs + (runningSince?.let { Duration.between(it, clock.instant()).toMillis() } ?: 0L)

    private fun minutes(ms: Long): Int = ((ms + 30_000) / 60_000).toInt()

    private fun pts(ms: Long): Int {
        val s = session ?: return 0
        if (samples.isEmpty() && restoredPts > 0) return restoredPts
        return LoadEngine.sessionPts(samples, hr, s.activity, minutes(ms))
    }

    private fun publish() {
        val s = ended ?: session ?: run { _live.value = null; return }
        val ms = activeMs()
        _live.value = LiveSnapshot(
            session = s, paused = paused, strapConnected = strap, bpm = bpm,
            elapsedSec = ms / 1000, spentPts = pts(ms), zoneSeconds = zoneMs.map { (it / 1000).toInt() }, strapSeen = strapSeen || strap,
            runs = runs.toList(),
        )
    }

    /** Credits [deltaMs] ending at active time [ms] to [zone]: the last run grows while the zone holds, else a new one starts. */
    private fun addRun(zone: Int, bpm: Int, ms: Long, deltaMs: Long) {
        val sec = deltaMs / 1000.0
        val load = LoadEngine.load(bpm, hr) * sec / 60.0
        val last = runs.lastOrNull()
        if (last != null && last.zone == zone) runs[runs.size - 1] = last.copy(sec = last.sec + sec, load = last.load + load)
        else runs += ZoneRun(zone, (ms - deltaMs) / 1000.0, sec, load)
    }

    fun start(activity: Activity, hr: HrParams): ActivitySession = synchronized(lock) {
        val pending = ended
        cancelFinalize?.invoke(); cancelFinalize = null
        if (pending != null) finalizeEnd(pending) // never drop an ended session when a new one starts inside the undo window
        ended = null
        this.hr = hr
        val s = ActivitySession(UUID.randomUUID().toString(), activity, clock.instant(), null, Source.ELIO, 0)
        // Persist first: if the store refuses, nothing has changed and the caller hears the exception.
        store.upsertSession(s)
        session = s
        paused = false; bpm = null; strapSeen = false; accumMs = 0; runningSince = clock.instant()
        samples = mutableListOf(); timed = mutableListOf(); zoneMs.fill(0); runs = mutableListOf(); lastSampleMs = null; restoredPts = 0
        publish()
        s
    }

    fun pause(): Unit = synchronized(lock) {
        if (session == null || ended != null || paused) return
        accumMs = activeMs(); runningSince = null; paused = true; lastSampleMs = null
        publish()
    }

    fun resume(): Unit = synchronized(lock) {
        if (session == null || ended != null || !paused) return
        runningSince = clock.instant(); paused = false; lastSampleMs = null
        publish()
    }

    fun onBpm(bpm: Int): Unit = synchronized(lock) {
        if (session == null || ended != null || paused || bpm <= 0) return
        val ms = activeMs()
        val prev = lastSampleMs
        val delta = if (prev == null) 1000L else (ms - prev).coerceIn(0L, 5000L)
        lastSampleMs = ms
        val zone = LoadEngine.zone(bpm, hr)
        zoneMs[zone - 1] += delta
        addRun(zone, bpm, ms, delta)
        // synthetic active-time axis; a sample at t s falls in the whole minute ending at t
        samples += HrSample(Instant.ofEpochMilli((ms - 1).coerceAtLeast(0)), bpm)
        timed += HrSample(clock.instant(), bpm)
        this.bpm = bpm
        strapSeen = true
        publish()
    }

    fun onStrap(connected: Boolean) = synchronized(lock) {
        strap = connected
        if (connected) strapSeen = true
        if (!connected) bpm = null
        if (session != null) publish()
    }

    /** Refreshes elapsed time and pts; call about once a second while a session is open. */
    fun tick() = synchronized(lock) { if (session != null && ended == null) publish() }

    fun end(): ActivitySession? = synchronized(lock) {
        val s = session ?: return null
        if (ended != null) return ended
        val ms = activeMs()
        accumMs = ms; runningSince = null
        // no strap samples (never connected, or lost after a restart): the watch's HR re-scores it from Health Connect
        val done = s.copy(end = clock.instant(), pts = pts(ms), strapHr = samples.isNotEmpty())
        ended = done
        publish()
        cancelFinalize = scheduler.schedule(UNDO_MS) { finalizeEnd(done) }
        done
    }

    private fun finalizeEnd(done: ActivitySession) {
        var saved = true
        val strapSamples: List<HrSample>
        synchronized(lock) {
            if (ended !== done) return
            // The session is over either way; a store failure must not leave it open or crash the timer thread.
            try { store.upsertSession(done) } catch (e: Exception) { saved = false }
            if (saved) lastSaved = done
            strapSamples = timed.toList()
            recorded = done.id to strapSamples
            session = null; ended = null; cancelFinalize = null
            _live.value = null
        }
        if (!saved) report(NOT_SAVED)
        scope.launch {
            // An unhandled failure here (HC missing, permission revoked) would crash the app.
            try {
                health.writeSession(done)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                if (saved) report(NOT_IN_HEALTH_CONNECT) // else the user already heard the session was not saved
            }
            // The strap's HR outlasts the app's memory this way. Writing it needs an optional permission, so a failure
            // is normal and silent: the session itself is already saved.
            if (strapSamples.isEmpty()) return@launch
            try {
                health.writeHeartRate(done.id, strapSamples)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Diag.failed("strap HR write", e)
            }
        }
    }

    fun undoEnd(): Unit = synchronized(lock) {
        if (ended == null || session == null) return
        cancelFinalize?.invoke(); cancelFinalize = null
        ended = null
        if (!paused) runningSince = clock.instant()
        lastSampleMs = null
        publish()
    }

    /** Stops the open (or just-ended) session without saving it: it leaves the store and never reaches Health Connect. */
    fun discard(): Boolean = synchronized(lock) {
        val s = session ?: return false
        cancelFinalize?.invoke(); cancelFinalize = null
        // the session stops either way; a failed store delete is rethrown for the caller to report
        try { store.deleteSession(s.id) } finally { clearOpen() }
        true
    }

    /**
     * Deletes an Elio session by id. The open session is discarded; a finished one is removed from the store
     * and from Health Connect (best effort).
     */
    fun delete(id: String) {
        synchronized(lock) {
            if (session?.id == id) {
                cancelFinalize?.invoke(); cancelFinalize = null
                try { store.deleteSession(id) } finally { clearOpen() }
                return
            }
            store.deleteSession(id)
        }
        scope.launch {
            try { health.deleteSession(id) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Diag.failed("Health Connect session delete", e) }
        }
    }

    /**
     * The strap's heart rate for session [id] at real times: the open session's so far, or the last finished one's.
     * Kept in memory only, so it covers the summary right after a session; later it comes from Health Connect.
     */
    fun recordedHr(id: String): List<HrSample> = synchronized(lock) {
        if (session?.id == id) timed.toList() else recorded?.takeIf { it.first == id }?.second.orEmpty()
    }

    private fun clearOpen() {
        session = null; ended = null; paused = false; bpm = null; strapSeen = false; accumMs = 0; runningSince = null
        samples = mutableListOf(); timed = mutableListOf(); zoneMs.fill(0); runs = mutableListOf(); lastSampleMs = null; restoredPts = 0
        _live.value = null
    }

    fun restore(): Unit = synchronized(lock) {
        if (session != null) return
        val open = store.sessions(clock.instant().minus(Duration.ofHours(24))).firstOrNull { it.end == null } ?: return
        val p = store.profile()
        hr = if (p != null) LoadEngine.hrParams(emptyList(), null, p.age, p.male) else hr
        session = open; paused = false; strap = false; strapSeen = false; bpm = null
        accumMs = Duration.between(open.start, clock.instant()).toMillis().coerceAtLeast(0)
        runningSince = clock.instant()
        samples = mutableListOf(); timed = mutableListOf(); zoneMs.fill(0); runs = mutableListOf(); lastSampleMs = null; restoredPts = open.pts
        publish()
    }

    companion object {
        private const val UNDO_MS = 5_000L
        const val NOT_SAVED = "Couldn't save that session. It may be missing from your history."
        const val BACKGROUND_BLOCKED = "Android won't run Elio in the background. Keep it open during the session."
        const val NOT_IN_HEALTH_CONNECT = "Session saved here, but not added to Health Connect."
    }
}
