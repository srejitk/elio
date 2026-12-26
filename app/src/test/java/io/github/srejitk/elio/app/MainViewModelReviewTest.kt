package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.state.MomentUi
import io.github.srejitk.elio.ui.state.ReviewState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class MainViewModelReviewTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 10, 22)
    private val clock = Clock.fixed(date.atTime(22, 0).atZone(zone).toInstant(), zone)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private fun at(h: Int, m: Int = 0) = date.atTime(h, m).atZone(zone).toInstant()
    private val moment = Moment(at(15), at(15, 20), MomentKind.STILL, 0, 110)
    private val key = at(15).epochSecond.toString()

    private class Health(val sleep: List<SleepRecord> = emptyList(), val hr: List<HrSample> = emptyList()) : HealthSource {
        var hrReads = 0
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant) = sleep
        override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> { hrReads++; return hr }
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant) = emptyList<ActivitySession>()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId) = emptyMap<LocalDate, Int>()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class MemStore : Store {
        var profile: Profile? = Profile(40, true, 75.0)
        val sessions = mutableMapOf<String, ActivitySession>()
        val labels = mutableMapOf<Instant, MomentLabelRecord>()
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p }
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = sessions.values.toList()
        override fun upsertSession(s: ActivitySession) { sessions[s.id] = s }
        override fun deleteSession(id: String) { sessions.remove(id) }
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
        override fun pastDays(from: LocalDate, to: LocalDate) = emptyMap<LocalDate, PastDay>()
        override fun savePastDays(days: Collection<PastDay>) {}
        override fun syncToken(): String? = null
        override fun momentLabels(from: Instant) = labels.values.toList()
        override fun saveMomentLabel(r: MomentLabelRecord) { labels[r.start] = r }
        override fun deleteMomentLabel(start: Instant) { labels.remove(start) }
    }

    private var busySeen: List<Pair<Instant, Instant>> = emptyList()

    private fun vm(store: MemStore, health: Health = Health()): MainViewModel {
        val c = AppContainer(store, health, clock, scope)
        val v = MainViewModel(c, {}, scope, null)
        v.momentsFn = { _, _, _, busy, _ -> busySeen = busy; listOf(moment) }
        v.reviewFn = { ms, ls, newest, _, _ ->
            ReviewState(null, ms.map { m ->
                MomentUi(m.start.epochSecond.toString(), "t", m.kind, "T", "d", ls.firstOrNull { it.start == m.start }?.label)
            }, 0, null)
        }
        v.refresh()
        v.loadReview()
        val end = System.currentTimeMillis() + 5000
        while (v.review.value == null && System.currentTimeMillis() < end) Thread.sleep(10)
        return v
    }

    @Test fun walk_label_upserts_session() {
        val store = MemStore(); val v = vm(store)
        v.labelMoment(key, MomentLabel.WALK)
        assertEquals(ActivitySession("moment-$key", Activity.WALK, moment.start, moment.end, Source.ELIO), store.sessions["moment-$key"])
        assertEquals(MomentLabel.WALK, v.review.value?.rows?.single()?.label)
    }

    @Test fun relabel_stressed_deletes_session() {
        val store = MemStore(); val v = vm(store)
        v.labelMoment(key, MomentLabel.WALK)
        v.labelMoment(key, MomentLabel.STRESSED)
        assertFalse(store.sessions.containsKey("moment-$key"))
        assertEquals(MomentLabel.STRESSED, store.labels[moment.start]?.label)
    }

    @Test fun clear_label_deletes_record_and_session() {
        val store = MemStore(); val v = vm(store)
        v.labelMoment(key, MomentLabel.WALK)
        v.labelMoment(key, null)
        assertTrue(store.labels.isEmpty())
        assertTrue(store.sessions.isEmpty())
    }

    @Test fun workout_is_other() {
        val store = MemStore(); val v = vm(store)
        v.labelMoment(key, MomentLabel.WORKOUT)
        assertEquals(Activity.OTHER, store.sessions["moment-$key"]?.activity)
    }

    @Test fun load_passes_sessions_and_sleep_as_busy() {
        val store = MemStore()
        val sess = ActivitySession("s1", Activity.RUN, at(8), at(9), Source.ELIO)
        store.sessions["s1"] = sess
        val sleep = SleepRecord(at(0).minusSeconds(3600), at(6), 300)
        vm(store, Health(sleep = listOf(sleep), hr = listOf(HrSample(at(21), 70))))
        assertTrue(busySeen.contains(at(8) to at(9)))
        assertTrue(busySeen.contains(sleep.start to sleep.end))
    }

    @Test fun label_refreshes_day() {
        val store = MemStore(); val h = Health(); val v = vm(store, h)
        val before = h.hrReads
        v.labelMoment(key, MomentLabel.WALK)
        assertTrue(h.hrReads > before)
    }

    @Test fun evening_review_saves_profile() {
        val store = MemStore(); val v = vm(store)
        v.setEveningReview(false)
        assertFalse(store.profile?.eveningReview ?: true)
    }

    @Test fun sleep_goal_saves_both_times_and_clears_together() {
        val store = MemStore(); val v = vm(store)
        v.setSleepGoal(java.time.LocalTime.of(23, 30), java.time.LocalTime.of(7, 30))
        assertEquals(java.time.LocalTime.of(23, 30), store.profile?.goalBed)
        assertEquals(java.time.LocalTime.of(7, 30), store.profile?.targetWake)
        v.setSleepGoal(java.time.LocalTime.of(22, 0), null) // one without the other changes nothing
        assertEquals(java.time.LocalTime.of(23, 30), store.profile?.goalBed)
        v.setSleepGoal(null, null)
        assertNull(store.profile?.goalBed); assertNull(store.profile?.targetWake)
    }

    @Test fun relabel_without_prior_review_row_still_removes_session() {
        val store = MemStore(); val v = vm(store)
        store.sessions["moment-$key"] = ActivitySession("moment-$key", Activity.WALK, moment.start, moment.end, Source.ELIO)
        v.labelMoment(key, MomentLabel.STRESSED)
        assertFalse(store.sessions.containsKey("moment-$key"))
    }

    @Test fun label_clear_without_session_leaves_other_sessions() {
        val store = MemStore(); val v = vm(store)
        store.sessions["x"] = ActivitySession("x", Activity.RUN, at(8), at(9), Source.ELIO)
        v.labelMoment(key, MomentLabel.STRESSED)
        assertTrue(store.sessions.containsKey("x"))
    }
}
