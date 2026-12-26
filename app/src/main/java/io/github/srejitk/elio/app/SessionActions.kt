package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.data.DayRepository
import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.data.HcMappers
import io.github.srejitk.elio.data.LiveSnapshot
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.EverydayEngine
import io.github.srejitk.elio.engine.HrSample
import io.github.srejitk.elio.engine.LoadEngine
import io.github.srejitk.elio.engine.Source
import io.github.srejitk.elio.engine.isEveryday
import io.github.srejitk.elio.session.SessionController
import io.github.srejitk.elio.ui.state.AfterState
import io.github.srejitk.elio.ui.state.LiveSessionState
import io.github.srejitk.elio.ui.state.WeekBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Sessions: the live one, and what the after screen reads about finished ones. */
internal class SessionActions(
    private val state: DayState, private val loader: DayLoader, private val startService: (Activity) -> Unit,
) {
    val live: StateFlow<LiveSnapshot?> = state.container.session.live

    /** The live session's heart rate, kept here (not in a screen) so it survives minimising; cleared when a new session starts. */
    val hrBuffer = HrBuffer()

    init { state.scope.launch { live.collect { hrBuffer.accept(it) } } }

    private val _sessionHr = MutableStateFlow<Map<String, List<HrSample>>>(emptyMap())

    /** HR read per session id for sessions before today; collect it to recompose the after screen. */
    val sessionHr: StateFlow<Map<String, List<HrSample>>> = _sessionHr

    private val loadingHr = mutableSetOf<String>()

    private val _sessionSteps = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Steps counted during a session, by session id; collect it to recompose the live and after screens. */
    val sessionSteps: StateFlow<Map<String, Int>> = _sessionSteps

    private val loadingSteps = mutableSetOf<String>()

    /**
     * Starts a session. False, with [error] set in plain words, when it did not start (data still loading, or the
     * store refused it), so the caller does not open a live screen for nothing. A background service that Android
     * refuses does not stop the session: it runs in the app and the user is told to keep Elio open.
     */
    fun startSession(a: Activity): Boolean {
        // Starts at once even before the day model has loaded, scoring with HR params from the profile alone.
        val hr = state.model.value?.hr
            ?: state.container.store.profile()?.let { LoadEngine.hrParams(emptyList(), null, it.age, it.male) }
        if (hr == null) { state.error.value = STILL_LOADING; return false }
        try {
            state.container.session.start(a, hr)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = SESSION_NOT_STARTED
            return false
        }
        try {
            startService(a)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = SessionController.BACKGROUND_BLOCKED
        }
        loader.refreshLocal()
        return true
    }

    /** Stops the live session without saving it. The session stops even when the store cannot forget it; [error] says so. */
    fun discardSession() {
        try { state.container.session.discard() } catch (e: CancellationException) { throw e } catch (e: Exception) { state.error.value = SESSION_NOT_REMOVED }
        loader.refreshLocal()
    }

    /** Deletes an Elio-recorded session from the store and Health Connect. */
    fun deleteSession(id: String) {
        try { state.container.session.delete(id) } catch (e: CancellationException) { throw e } catch (e: Exception) { state.error.value = SESSION_NOT_REMOVED }
        loader.refreshLocal()
    }

    /** Only sessions Elio recorded (kept in the store) can be deleted; Zepp sessions belong to Zepp. */
    fun canDeleteSession(id: String): Boolean =
        state.container.store.sessions(Instant.EPOCH)
            .any { it.id == id && it.source == Source.ELIO }

    fun endSession() { state.container.session.end(); loader.refresh() }

    fun undoEnd() { state.container.session.undoEnd(); loader.refresh() }

    /**
     * The user says session [id], from Zepp or another app, was [a]: remembered for that session and, when its raw
     * Health Connect type is one Elio maps to OTHER, for every session of that type from the same app (choosing
     * Other forgets it). Elio's own sessions and everyday activity cannot be changed; everyday activity is never
     * offered as a pick. Today updates at once; loaded past days are re-scored and their stored daily points rewritten.
     */
    fun changeActivity(id: String, a: Activity) {
        if (a == Activity.EVERYDAY) return
        val m = state.model.value ?: return
        val s = state.findSession(m, id)?.takeIf { it.source != Source.ELIO && !it.isEveryday } ?: return
        val t = s.hcType
        val learnsType = t != null && HcMappers.activityOf(t) == Activity.OTHER
        try {
            state.container.store.saveActivityOverride(id, a)
            if (t != null && learnsType) {
                state.container.store.saveLearnedActivity(HcMappers.learnKey(HcMappers.originOf(s), t), a.takeIf { it != Activity.OTHER })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = CHANGE_NOT_SAVED
            return
        }
        val next = DayModelFactory.build(m.snapshot.copy(sessions = state.container.repository.relabel(m.snapshot.sessions)))
        state.show(next)
        state.scope.launch(state.container.io) {
            try {
                val days = state.container.repository.relabelPast(state.past.value, m.hr, _sessionHr.value)
                if (days.isNotEmpty()) {
                    state.past.value = state.past.value + days
                    state.container.repository.backfill(m.snapshot.date, days, days.keys)
                }
                // a learned rule relabels every session of that type: re-score the baseline days not loaded yet too
                if (learnsType) rescoreUnloadedBaseline(m)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.error.value = state.failureText(e, "Could not re-score past days")
            }
            loader.refresh()
        }
    }

    /** Reads the baseline days not in [state.past], relabelled on read, and rewrites their stored points. */
    private suspend fun rescoreUnloadedBaseline(m: DayModel) {
        val today = m.snapshot.date
        val have = state.past.value
        val missing = (DayRepository.BASELINE_DAYS downTo 1).map { today.minusDays(it.toLong()) }.filter { it !in have }
        if (missing.isEmpty() || !state.container.health.available()) return
        val days = state.container.repository.pastDays(missing.first(), today.minusDays(1), m.hr)
            .filterKeys { it in missing }
        state.past.value = state.past.value + days
        state.container.repository.backfill(today, days, days.keys)
    }

    fun liveState(): LiveSessionState? {
        val m = state.model.value ?: return null
        val l = live.value ?: return null
        val b = hrBuffer.forSession(l.session.id)
        return WeekBuilder.live(m, l, _sessionSteps.value[l.session.id])
            .copy(hrBars = b?.bars().orEmpty(), avgBpm = b?.avg(), peakBpm = b?.peak())
    }

    /** "Started 20:00" from the live session's real start, or null with no session. */
    fun liveStartedLabel(): String? = live.value?.let {
        val t = it.session.start.atZone(ZoneId.systemDefault())
        "Started %02d:%02d".format(t.hour, t.minute)
    }

    /** The sit's heart rate, one bar per 20 s, and the resting rate it is drawn against. */
    fun meditationHr(): Pair<List<Int>, Int?> {
        val l = live.value ?: return emptyList<Int>() to null
        val b = hrBuffer.forSession(l.session.id)
        val bars = b?.let { x -> WeekBuilder.meditationBars(x.timedSamples(l.session.start), l.session.start, l.elapsedSec.toInt()) }.orEmpty()
        val rest = state.model.value?.let { m -> (m.snapshot.nights.lastOrNull { it.rhrBpm != null }?.rhrBpm ?: m.hr.rest).let { Math.round(it).toInt() } }
        return bars to rest
    }

    /** Reads the steps in a session's span from Health Connect; call again while it runs to follow along. Quiet on failure. */
    fun loadSessionSteps(sessionId: String) {
        val m = state.model.value ?: return
        val s = state.findSession(m, sessionId) ?: return
        if (!loadingSteps.add(sessionId)) return
        val end = s.end ?: state.container.clock.instant()
        state.scope.launch {
            try {
                if (!state.container.health.available()) return@launch
                state.container.health.stepsBetween(s.start, end)?.let { _sessionSteps.value = _sessionSteps.value + (sessionId to it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Diag.failed("session steps read", e) // optional context: the row just shows no steps
            } finally {
                loadingSteps.remove(sessionId)
            }
        }
    }

    /** HR for [s]: today's snapshot HR for sessions since midnight, else what [loadSessionHr] read (null until then). */
    private fun hrFor(m: DayModel, s: ActivitySession): List<HrSample>? {
        val midnight = m.snapshot.date.atStartOfDay(m.snapshot.zone).toInstant()
        return if (!s.start.isBefore(midnight)) m.snapshot.hrToday else _sessionHr.value[s.id]
    }

    /** Reads HR for a session before today from Health Connect so [after] can show its zones. */
    fun loadSessionHr(sessionId: String) {
        val m = state.model.value ?: return
        val s = state.findSession(m, sessionId) ?: return
        if (hrFor(m, s) != null || !loadingHr.add(sessionId)) return
        val end = s.end ?: state.container.clock.instant()
        state.scope.launch {
            try {
                if (!state.container.health.available()) return@launch
                val hr = state.container.health.heartRate(s.start, end)
                _sessionHr.value = _sessionHr.value + (sessionId to hr)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.error.value = state.failureText(e, "Could not read heart rate")
            } finally {
                loadingHr.remove(sessionId)
            }
        }
    }

    /**
     * Zones come from the live session while it is the one shown and a strap fed it, else from Health Connect HR inside
     * the session (today's from the snapshot, older ones once [loadSessionHr] has read them), with the same HR params
     * as pts. A session without a strap has no live zones, so a watch's HR is what scores it.
     */
    fun after(sessionId: String): AfterState? {
        val m = state.model.value ?: return null
        val found = state.findSession(m, sessionId) ?: return null
        // the strap's own samples while the app still holds them, else what Health Connect has
        val strapHr = state.container.session.recordedHr(sessionId)
        val hr = strapHr.ifEmpty { hrFor(m, found).orEmpty() }
        if (found.isEveryday) return everydayAfter(m, found, hr)
        val end = found.end ?: m.snapshot.now
        // a correction made since the past days were loaded shows at once, scored from the same HR
        val relabelled = DayModelFactory.score(state.container.repository.relabel(listOf(found)).first(), hr, m.hr, end)
        val s = DayModelFactory.rescoreStrapless(relabelled, hr, m.hr)
        val zs = live.value?.takeIf { it.session.id == sessionId && strapHr.isNotEmpty() }?.zoneSeconds
            ?: LoadEngine.zoneSeconds(hr, m.hr, s.start, end)
        return WeekBuilder.after(m, s, zs, hr, _sessionSteps.value[sessionId])
    }

    /** Everyday activity's summary: zones and HR from its bouts only, found again in the HR around it. */
    private fun everydayAfter(m: DayModel, s: ActivitySession, hr: List<HrSample>): AfterState {
        val date = s.start.atZone(m.snapshot.zone).toLocalDate()
        val busy = state.history(m, date, date)[date].orEmpty().filter { !it.isEveryday }.map { it.start to (it.end ?: m.snapshot.now) }
        val bouts = EverydayEngine.bouts(hr, m.hr, busy)
        val zs = (0 until 5).map { z -> bouts.sumOf { it.zoneSeconds[z] } }
        val inBouts = hr.filter { h -> bouts.any { !h.at.isBefore(it.start) && h.at.isBefore(it.end) } }
        return WeekBuilder.after(m, s, zs, inBouts)
    }
}

private const val SESSION_NOT_STARTED = "Couldn't start the session. Try again."
private const val STILL_LOADING = "Still loading your data. Try again in a moment."
