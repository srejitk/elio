package io.github.srejitk.elio.data

import android.os.Looper
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.engine.EnergyCheckIn
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitDay
import io.github.srejitk.elio.engine.HrSample
import io.github.srejitk.elio.engine.MomentLabelRecord
import io.github.srejitk.elio.engine.NightSignals
import io.github.srejitk.elio.engine.ZoneHistory
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The store the app runs on: Room underneath, but no caller waits on the disk.
 *
 * The small tables only Elio writes (profile, coffee, water, check-ins, sessions, daily points, moment labels,
 * missed nights, activity choices, sync markers) live in memory: reads come from there on any thread, and a write
 * updates memory at once, then goes to disk on one serial thread, in order. The large tables (strap heart-rate
 * minutes, past days, the night cache) and backups stay on disk; their calls run on that same thread, so they see
 * every write queued before them, and must not come from the main thread.
 *
 * Memory is filled once, on the disk thread, right after [startup] (the legacy import); a read that arrives first
 * waits for it. A write that fails on disk is logged ([Diag]) and memory keeps the change until the next start.
 *
 * [strict] (debug builds) refuses a disk call from the main thread, the way Room did before main-thread queries were
 * switched off; release builds log it and carry on.
 */
class MainSafeStore(
    val room: RoomStore,
    startup: () -> String? = { null },
    private val strict: Boolean = false,
) : Store {
    private val disk: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "elio-db").apply { isDaemon = true } }
    private val loaded = CountDownLatch(1)

    private var note: String? = null
    private var profile: Profile? = null
    private val doses = mutableListOf<CaffeineDose>()
    private val water = mutableListOf<WaterEntry>()
    private val checkIns = mutableListOf<EnergyCheckIn>()
    private val sessions = mutableListOf<ActivitySession>()
    private val dailyPts = sortedMapOf<LocalDate, Int>()
    private val momentLabels = mutableListOf<MomentLabelRecord>()
    private val missedNights = mutableListOf<MissedNight>()
    private var habitDays: List<HabitDay> = emptyList()
    private val overrides = mutableMapOf<String, Activity>()
    private val learned = mutableMapOf<String, Activity>()
    private var pastSyncedFrom: LocalDate? = null
    private var historyResume: LocalDate? = null
    private var lastWakeNotified: LocalDate? = null
    private var syncToken: String? = null
    private var syncedReads: Set<OptionalRead>? = null
    private var lastSync: LastSync? = null
    private var zones: ZoneHistory = ZoneHistory.NONE
    private var weekFocus: WeekFocus? = null
    private var plans: List<PlannedDay> = emptyList()

    init {
        disk.execute {
            try {
                note = startup()
                load()
            } catch (e: Exception) {
                Diag.failed("store start", e)
            } finally {
                loaded.countDown()
            }
        }
    }

    /** Fills memory from Room. Runs on the disk thread only. */
    private fun load() {
        val epoch = Instant.ofEpochMilli(Long.MIN_VALUE / 2)
        val all = LoadedState(
            room.habitDays(),
            room.profile(), room.doses(epoch), room.water(epoch), room.checkIns(epoch), room.sessions(epoch), room.dailyPts(),
            room.momentLabels(epoch), room.missedNights(LocalDate.MIN), room.activityOverrides(), room.learnedActivities(),
            room.pastSyncedFrom(), room.historyBackfillResumePoint(), room.lastWakeNotified(), room.syncToken(), room.syncedReads(), room.lastSync(), room.zones(), room.weekFocus(), room.plans(LocalDate.MIN),
        )
        synchronized(this) {
            profile = all.profile
            doses.replaceWith(all.doses); water.replaceWith(all.water); checkIns.replaceWith(all.checkIns)
            sessions.replaceWith(all.sessions); momentLabels.replaceWith(all.labels); missedNights.replaceWith(all.missed)
            dailyPts.clear(); dailyPts.putAll(all.dailyPts); habitDays = all.habitDays
            overrides.clear(); overrides.putAll(all.overrides); learned.clear(); learned.putAll(all.learned)
            pastSyncedFrom = all.pastSyncedFrom; historyResume = all.historyResume; lastWakeNotified = all.wake
            syncToken = all.token; syncedReads = all.syncedReads; lastSync = all.lastSync; zones = all.zones; weekFocus = all.weekFocus; plans = all.plans
        }
    }

    private class LoadedState(
        val habitDays: List<HabitDay>,
        val profile: Profile?, val doses: List<CaffeineDose>, val water: List<WaterEntry>, val checkIns: List<EnergyCheckIn>,
        val sessions: List<ActivitySession>, val dailyPts: Map<LocalDate, Int>, val labels: List<MomentLabelRecord>,
        val missed: List<MissedNight>, val overrides: Map<String, Activity>, val learned: Map<String, Activity>,
        val pastSyncedFrom: LocalDate?, val historyResume: LocalDate?, val wake: LocalDate?, val token: String?, val syncedReads: Set<OptionalRead>?, val lastSync: LastSync?,
        val zones: ZoneHistory,
        val weekFocus: WeekFocus?,
        val plans: List<PlannedDay>,
    )

    private fun <T> MutableList<T>.replaceWith(items: List<T>) { clear(); addAll(items) }

    /** Inserts [item] after every element whose key is not later, as Room's `ORDER BY` with insertion order would. */
    private fun <T, K : Comparable<K>> MutableList<T>.insertSorted(item: T, key: (T) -> K) {
        val i = indexOfFirst { key(it) > key(item) }
        if (i < 0) add(item) else add(i, item)
    }

    /** A read from memory, once memory is filled. */
    private fun <T> mem(read: () -> T): T {
        loaded.await()
        return synchronized(this) { read() }
    }

    /** Changes memory now and queues the same change for disk, under one lock so disk sees writes in memory's order. */
    private fun write(what: String, change: () -> Unit, onDisk: RoomStore.() -> Unit) {
        loaded.await()
        synchronized(this) {
            change()
            disk.execute {
                try { room.onDisk() } catch (e: Exception) { Diag.failed("saving $what", e) }
            }
        }
    }

    /** A call that needs the disk, run in order after every queued write. Never from the main thread. */
    private fun <T> onDisk(what: String, call: RoomStore.() -> T): T {
        if (Thread.currentThread().name == "elio-db") return room.call()
        if (isMainThread()) {
            if (strict) throw IllegalStateException("$what reads the database on the main thread")
            Diag.warn("$what read the database on the main thread")
        }
        return try {
            disk.submit(Callable { room.call() }).get()
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }

    private fun isMainThread(): Boolean = try { Looper.getMainLooper()?.isCurrentThread == true } catch (_: RuntimeException) { false }

    // ---- in memory ----

    override fun takeRecoveryNote(): String? {
        loaded.await() // never while holding the lock: the load takes it to fill memory
        return synchronized(this) { note.also { note = null } }
    }

    override fun profile(): Profile? = mem { profile }

    override fun saveProfile(p: Profile) {
        val stored = room.roundTrip(p)
        write("profile", { profile = stored }) { saveProfile(p) }
    }

    override fun doses(from: Instant): List<CaffeineDose> = mem { doses.filter { it.at >= from } }
    override fun addDose(d: CaffeineDose) = write("coffee", { doses.insertSorted(d) { it.at } }) { addDose(d) }
    override fun removeDose(d: CaffeineDose) =
        write("coffee", { doses.indexOfFirst { it.at == d.at && it.mg == d.mg }.takeIf { it >= 0 }?.let { doses.removeAt(it) } }) { removeDose(d) }

    override fun water(from: Instant): List<WaterEntry> = mem { water.filter { it.at >= from } }
    override fun addWater(e: WaterEntry) = write("water", { water.insertSorted(e) { it.at } }) { addWater(e) }
    override fun removeWater(e: WaterEntry) =
        write("water", { water.indexOfFirst { it.at == e.at && it.ml == e.ml }.takeIf { it >= 0 }?.let { water.removeAt(it) } }) { removeWater(e) }

    override fun checkIns(from: Instant): List<EnergyCheckIn> = mem { checkIns.filter { it.at >= from } }
    override fun addCheckIn(c: EnergyCheckIn) = write("check-in", { checkIns.insertSorted(c) { it.at } }) { addCheckIn(c) }
    override fun replaceCheckIn(c: EnergyCheckIn, replaceFrom: Instant) = write("check-in", {
        checkIns.removeAll { it.at >= replaceFrom }
        checkIns.insertSorted(c) { it.at }
    }) { replaceCheckIn(c, replaceFrom) }

    override fun sessions(from: Instant): List<ActivitySession> = mem { sessions.filter { it.start >= from } }

    /** Room keeps neither a session's title nor its notes; memory drops them the same way. */
    override fun upsertSession(s: ActivitySession) {
        val stored = s.copy(hcTitle = null, hcNotes = null)
        write("session", {
            sessions.removeAll { it.id == s.id }
            sessions.insertSorted(stored) { it.start }
        }) { upsertSession(s) }
    }

    override fun deleteSession(id: String) = write("session", { sessions.removeAll { it.id == id } }) { deleteSession(id) }

    override fun dailyPts(): Map<LocalDate, Int> = mem { LinkedHashMap(dailyPts) }
    override fun saveDailyPts(date: LocalDate, pts: Int) = write("daily points", { dailyPts[date] = pts }) { saveDailyPts(date, pts) }
    override fun saveDailyPts(all: Map<LocalDate, Int>) {
        if (all.isEmpty()) return
        val copy = all.toMap()
        write("daily points", { dailyPts.putAll(copy) }) { saveDailyPts(copy) }
    }

    override fun momentLabels(from: Instant): List<MomentLabelRecord> = mem { momentLabels.filter { it.start >= from } }
    override fun saveMomentLabel(r: MomentLabelRecord) = write("moment label", {
        momentLabels.removeAll { it.start == r.start }
        momentLabels.insertSorted(r) { it.start }
    }) { saveMomentLabel(r) }
    override fun deleteMomentLabel(start: Instant) = write("moment label", { momentLabels.removeAll { it.start == start } }) { deleteMomentLabel(start) }

    override fun missedNights(from: LocalDate): List<MissedNight> = mem { missedNights.filter { !it.date.isBefore(from) } }
    override fun saveMissedNight(n: MissedNight) = write("missed night", {
        missedNights.removeAll { it.date == n.date }
        missedNights.insertSorted(n) { it.date }
    }) { saveMissedNight(n) }

    override fun activityOverrides(): Map<String, Activity> = mem { overrides.toMap() }
    override fun saveActivityOverride(sessionId: String, a: Activity) =
        write("activity choice", { overrides[sessionId] = a }) { saveActivityOverride(sessionId, a) }

    override fun learnedActivities(): Map<String, Activity> = mem { learned.toMap() }
    override fun saveLearnedActivity(key: String, a: Activity?) =
        write("learned activity", { if (a == null) learned.remove(key) else learned[key] = a }) { saveLearnedActivity(key, a) }

    override fun pastSyncedFrom(): LocalDate? = mem { pastSyncedFrom }
    override fun savePastSyncedFrom(d: LocalDate) = write("sync marker", { pastSyncedFrom = d }) { savePastSyncedFrom(d) }

    override fun historyBackfillResumePoint(): LocalDate? = mem { historyResume }
    override fun saveHistoryBackfillResumePoint(d: LocalDate) =
        write("history import marker", { historyResume = d }) { saveHistoryBackfillResumePoint(d) }

    override fun lastWakeNotified(): LocalDate? = mem { lastWakeNotified }
    override fun saveLastWakeNotified(d: LocalDate) = write("wake notice", { lastWakeNotified = d }) { saveLastWakeNotified(d) }

    override fun syncToken(): String? = mem { syncToken }
    override fun saveSyncToken(token: String?) = write("sync token", { syncToken = token }) { saveSyncToken(token) }

    override fun syncedReads(): Set<OptionalRead>? = mem { syncedReads }
    override fun saveSyncedReads(reads: Set<OptionalRead>) = write("synced reads", { syncedReads = reads }) { saveSyncedReads(reads) }

    override fun habitDays(): List<HabitDay> = mem { habitDays }
    override fun saveHabits(date: LocalDate, habits: Set<Habit>?) =
        write("habits", { habitDays = HabitRows.with(habitDays, date, habits) }) { saveHabits(date, habits) }

    override fun weekFocus(): WeekFocus? = mem { weekFocus }
    override fun saveWeekFocus(f: WeekFocus?) = write("week focus", { weekFocus = f }) { saveWeekFocus(f) }

    override fun plans(from: LocalDate): List<PlannedDay> = mem { plans.filter { !it.date.isBefore(from) } }

    /** Room keeps a bedtime to the millisecond; memory does the same. */
    override fun savePlan(p: PlannedDay) {
        val stored = p.copy(bed = Instant.ofEpochMilli(p.bed.toEpochMilli()))
        write("plan", { plans = RoomStore.withPlan(plans, stored) }) { savePlan(stored) }
    }

    override fun lastSync(): LastSync? = mem { lastSync }
    override fun saveLastSync(s: LastSync) = write("sync outcome", { lastSync = s }) { saveLastSync(s) }

    override fun zones(): ZoneHistory = mem { zones }
    override fun saveZones(z: ZoneHistory) = write("time zones", { zones = z }) { saveZones(z) }

    // ---- on disk, in order ----

    override fun strapHr(from: Instant, to: Instant): List<HrSample> = onDisk("strapHr") { strapHr(from, to) }
    override fun nightCache(): NightCache? = onDisk("nightCache") { nightCache() }
    override fun saveNightCache(c: NightCache) = onDisk("saveNightCache") { saveNightCache(c) }
    override fun saveHistoricalNights(nights: List<NightSignals>) = onDisk("saveHistoricalNights") { saveHistoricalNights(nights) }
    override fun pastDays(from: LocalDate, to: LocalDate): Map<LocalDate, PastDay> = onDisk("pastDays") { pastDays(from, to) }
    override fun savePastDays(days: Collection<PastDay>) = onDisk("savePastDays") { savePastDays(days) }
    override fun exportBackup(nowMs: Long): String? = onDisk("exportBackup") { exportBackup(nowMs) }

    /** Merges on disk, then refills memory from it, in one step on the disk thread. */
    override fun importBackup(text: String): BackupResult = onDisk("importBackup") { importBackup(text).also { load() } }

    /** Waits until every queued write is on disk (tests). Only a wait, so it skips the main-thread check. */
    fun flush() { if (Thread.currentThread().name != "elio-db") disk.submit { }.get() }
}
