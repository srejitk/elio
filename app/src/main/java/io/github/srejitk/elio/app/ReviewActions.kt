package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.HrParams
import io.github.srejitk.elio.engine.HrSample
import io.github.srejitk.elio.engine.Moment
import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.engine.MomentLabelRecord
import io.github.srejitk.elio.engine.MomentsEngine
import io.github.srejitk.elio.engine.Source
import io.github.srejitk.elio.engine.StepBucket
import io.github.srejitk.elio.engine.StressEngine
import io.github.srejitk.elio.engine.isEveryday
import io.github.srejitk.elio.ui.state.ReviewBuilder
import io.github.srejitk.elio.ui.state.ReviewState
import io.github.srejitk.elio.ui.state.StressUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** Today's moments: the review rows and their labels, and the stress score found from the same readings. */
internal class ReviewActions(private val state: DayState, private val loader: DayLoader) {
    private val _review = MutableStateFlow<ReviewState?>(null)

    /** Today's moments for the review screen; null until loaded. */
    val review: StateFlow<ReviewState?> = _review

    private val _stress = MutableStateFlow<StressUi?>(null)

    /** Today's stress score, found from the same moments as the review; null until the first read. */
    val stress: StateFlow<StressUi?> = _stress

    private var reviewMoments: List<Moment> = emptyList()

    private var reviewNewest: Instant? = null

    init {
        // the stress score follows every rebuilt model, so it moves with the live strap like strain does
        state.scope.launch { state.model.collect { if (it != null) loadStress(it) } }
    }

    /** Test seams for the two pure steps; the real objects by default. */
    internal var momentsFn: (List<HrSample>, List<StepBucket>, HrParams, List<Pair<Instant, Instant>>, Instant) -> List<Moment> =
        MomentsEngine::moments

    internal var reviewFn: (List<Moment>, List<MomentLabelRecord>, Instant?, Instant, ZoneId) -> ReviewState =
        ReviewBuilder::review

    /** Finds today's moments and publishes the review rows; the work runs off the main thread. */
    private var reviewJob: Job? = null

    fun loadReview() {
        val m = state.model.value ?: return
        reviewJob?.cancel() // a newer load replaces an older one, so a slow stale read can't overwrite it
        reviewJob = state.scope.launch {
            try {
                val snap = m.snapshot
                val dayStart = snap.date.atStartOfDay(snap.zone).toInstant()
                val newest = snap.hrToday.maxOfOrNull { it.at }
                val until = newest ?: snap.now
                val busy = snap.sessions.filter { !it.isEveryday }.map { it.start to (it.end ?: snap.now) } +
                    snap.sleepRecords.filter { it.end.isAfter(dayStart) }.map { it.start to it.end }
                val found = withContext(Dispatchers.Default) {
                    val buckets = try {
                        state.container.health.stepBuckets(dayStart, until)
                    } catch (c: CancellationException) { throw c } catch (_: Exception) { emptyList() }
                    momentsFn(snap.hrToday, buckets, m.hr, busy, until)
                }
                reviewMoments = found
                reviewNewest = newest
                publishReview(snap.now, snap.zone, dayStart)
            } catch (c: CancellationException) { throw c } catch (e: Exception) { Diag.failed("Moments review", e) }
        }
    }

    private var stressJob: Job? = null

    /** Finds today's still-with-heart-up time for the stress score. Separate from the review, so opening the review never waits on it. */
    private fun loadStress(m: DayModel) {
        stressJob?.cancel()
        stressJob = state.scope.launch {
            try {
                val snap = m.snapshot
                val dayStart = snap.date.atStartOfDay(snap.zone).toInstant()
                val until = snap.hrToday.maxOfOrNull { it.at } ?: snap.now
                val busy = snap.sessions.filter { !it.isEveryday }.map { it.start to (it.end ?: snap.now) } +
                    snap.sleepRecords.filter { it.end.isAfter(dayStart) }.map { it.start to it.end }
                val found = withContext(Dispatchers.Default) {
                    val buckets = try {
                        state.container.health.stepBuckets(dayStart, until)
                    } catch (c: CancellationException) { throw c } catch (_: Exception) { emptyList() }
                    MomentsEngine.moments(snap.hrToday, buckets, m.hr, busy, until)
                }
                val min = StressEngine.minutes(found, state.container.store.momentLabels(dayStart))
                _stress.value = StressUi(StressEngine.score(min), min)
            } catch (c: CancellationException) { throw c } catch (e: Exception) { Diag.failed("Stress score", e) }
        }
    }

    private fun publishReview(now: Instant, zone: ZoneId, dayStart: Instant) {
        _review.value = reviewFn(reviewMoments, state.container.store.momentLabels(dayStart), reviewNewest, now, zone)
    }

    /** Saves [label] for the moment [key] (null clears it). Walk and Workout also write an Elio session over the moment. */
    fun labelMoment(key: String, label: MomentLabel?) {
        val moment = reviewMoments.firstOrNull { it.start.epochSecond.toString() == key } ?: return
        val m = state.model.value
        val id = "moment-$key"
        val store = state.container.store
        var changed = false
        try {
            if (label == null) store.deleteMomentLabel(moment.start)
            else store.saveMomentLabel(MomentLabelRecord(moment.start, moment.end, moment.kind, label))
            val activity = when (label) {
                MomentLabel.WALK -> Activity.WALK
                MomentLabel.WORKOUT -> Activity.OTHER
                else -> null
            }
            if (activity != null) store.upsertSession(ActivitySession(id, activity, moment.start, moment.end, Source.ELIO))
            else if (store.sessions(Instant.EPOCH).any { it.id == id }) { store.deleteSession(id); changed = true }
            if (activity != null) changed = true
            if (m != null) publishReview(m.snapshot.now, m.snapshot.zone, m.snapshot.date.atStartOfDay(m.snapshot.zone).toInstant())
        } catch (c: CancellationException) { throw c } catch (_: Exception) { state.error.value = SESSION_NOT_REMOVED }
        if (changed) loader.refresh()
    }
}
