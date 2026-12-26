package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.*

class DayRepository(private val health: HealthSource, private val store: Store, private val clock: Clock) {

    /**
     * The zones the phone has been in, up to now. A zone not seen before is saved from this moment on, so every read
     * keeps the history current even if the phone never told the app it had moved.
     */
    @Synchronized fun zones(): ZoneHistory {
        val saved = store.zones()
        val next = saved.moved(clock.instant(), clock.zone)
        if (next != saved) softly { store.saveZones(next) }
        return next
    }

    /** Sleep from Health Connect, each night on the clock it was slept on. */
    suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> {
        val zones = zones()
        return health.sleep(from, to).map { zones.stamp(it, clock.zone) }
    }

    /**
     * Sleep read once for a snapshot of [date] or of the day before it: from a day before the nights window of
     * [date] minus one day, through now. Null when there is no profile or Health Connect is unavailable.
     */
    suspend fun sleepWindow(date: LocalDate): List<SleepRecord>? {
        store.profile() ?: return null
        if (!health.available()) return null
        return sleep(date.minusDays(SLEEP_DAYS + 1).atStartOfDay(clock.zone).toInstant(), clock.instant())
    }

    /** The sleep a snapshot of [date] shows: [window] trimmed to the [SLEEP_DAYS] days before it. */
    fun sleepFor(date: LocalDate, window: List<SleepRecord>): List<SleepRecord> {
        val from = date.minusDays(SLEEP_DAYS).atStartOfDay(clock.zone).toInstant()
        return window.filter { it.end.isAfter(from) }
    }

    /** [window] is sleep already read ([sleepWindow] of [date] or a later day); null reads it here. */
    suspend fun snapshot(date: LocalDate, window: List<SleepRecord>? = null): DaySnapshot? {
        val profile = store.profile() ?: return null
        if (!health.available()) return null
        val zone = clock.zone
        val now = clock.instant()
        val midnight = date.atStartOfDay(zone).toInstant()
        val all = window ?: sleepWindow(date) ?: return null
        val reads = coroutineScope {
            val nights = async { nights(date, zone, all) }
            // all day since midnight: sessions are scored from it and everyday activity is found in it
            // the strap's own minutes first (they are live), then Health Connect fills what the strap missed
            val hr = async { HcMappers.mergeHr(listOf(store.strapHr(midnight, now), health.heartRate(midnight, now))) }
            val exercise = async { health.exercise(midnight, now) }
            val vo2 = async { health.vo2() }
            val steps = async { health.steps(date, zone) }
            // the newest reading, from Zepp or heard live from the strap, so Today does not call a live day stale
            val zepp = async { listOfNotNull(health.lastZeppRecordAt(), store.strapHr(midnight, now).lastOrNull()?.at).maxOrNull() }
            val weight = async { softly { health.weightKg() } }
            val height = async { softly { health.heightCm() } }
            Reads(
                nights.await(), hr.await(), exercise.await(), vo2.await(), steps.await(), zepp.await(),
                weight.await(), height.await(),
            )
        }
        restoreOwnSessions(midnight.minus(Duration.ofDays(RESTORE_DAYS)), now)
        restoreOwnDoses(midnight.minus(Duration.ofHours(24)), now)
        val hcExercise = relabel(reads.exercise)
        // before the snapshot is built, so the stored points and the daily totals backfilled from them agree with what is shown
        val own = rescoreStrapless(store.sessions(midnight), reads.hr, DayModelFactory.hrParams(reads.nights, reads.hr, profile))
        val sessions = HcMappers.dedupe(own + hcExercise, now)
        val pts = store.dailyPts()
        val since = midnight.minus(Duration.ofHours(24))
        return DaySnapshot(
            date, zone, now, profile, sleepFor(date, all), reads.nights, reads.hr, sessions, baselinePts(date, pts),
            store.doses(since), store.checkIns(Instant.EPOCH), reads.vo2, reads.steps, reads.zepp,
            hcWeightKg = reads.weight,
            hcHeightCm = reads.height,
            ptsByDay = pts,
            hcExercise = hcExercise,
            water = store.water(midnight),
            missedNights = missedNights(date),
            recentActivities = recentActivities(midnight),
            lastSync = softly { store.lastSync() },
            zones = zones(),
            strapReminder = strapReminder(date),
        )
    }

    /** Activities of Elio's own sessions in the [RECENT_DAYS] before [midnight] and since, one per session. Empty on a failed read. */
    private fun recentActivities(midnight: Instant): List<Activity> =
        softly { store.sessions(midnight.minus(Duration.ofDays(RECENT_DAYS))).filter { !it.isEveryday }.map { it.activity } }.orEmpty()

    private fun strapReminder(date: LocalDate): Boolean =
        softly { store.weekFocus() } == WeekFocus(FocusTopic.STRAP, date.with(DayOfWeek.MONDAY))

    private fun missedNights(date: LocalDate): List<MissedNight> = store.missedNights(date.minusDays(SLEEP_DAYS))

    /**
     * [snap] with last night counted as a night awake when it looks like one ([SleepProcessor.isSleepless]) and the store
     * holds no answer for that date yet: the guess is saved (unconfirmed) so it is made once, and a night the user
     * confirmed is never replaced. [snap] comes back as it is when nothing is found; a failed save is skipped, softly.
     */
    fun withDetectedMissedNight(snap: DaySnapshot): DaySnapshot {
        if (snap.missedNights.any { it.date == snap.date }) return snap
        val days = SleepProcessor.days(snap.sleepRecords, snap.zone)
        val wakeTarget = snap.profile.targetWake ?: SleepProcessor.wakeTarget(days, snap.zone, snap.profile.defaults.wake)
        if (!SleepProcessor.isSleepless(snap.date, snap.zone, snap.hrToday, days, wakeTarget, snap.lastSyncAt, snap.now)) return snap
        val night = MissedNight(snap.date, 0, confirmed = false)
        softly { store.saveMissedNight(night) } ?: return snap
        return snap.copy(missedNights = snap.missedNights + night)
    }

    /**
     * [sessions] with each Elio session that ran without a strap scored from the watch HR in [hr] ([DayModelFactory.rescoreStrapless]).
     * A session whose points changed is saved again, softly: the right points are shown either way, and the next read tries again.
     */
    private fun rescoreStrapless(sessions: List<ActivitySession>, hr: List<HrSample>, p: HrParams): List<ActivitySession> =
        sessions.map { s ->
            val next = DayModelFactory.rescoreStrapless(s, hr, p)
            if (next.pts != s.pts) softly { store.upsertSession(next) }
            next
        }

    /**
     * [snap] with everything the store holds read again (profile, Elio sessions, doses, check-ins) and the Health
     * Connect reads it already has kept as they are. Sessions are deduped again from the raw Health Connect exercise,
     * so deleting an Elio session brings back the other-app session it was hiding.
     */
    fun localSnapshot(snap: DaySnapshot): DaySnapshot {
        val now = clock.instant()
        val midnight = snap.date.atStartOfDay(snap.zone).toInstant()
        return snap.copy(
            now = now,
            // minutes the strap has filed since the last full read, so strain and the plan follow the live heart rate
            hrToday = HcMappers.mergeHr(listOf(store.strapHr(midnight, now), snap.hrToday)),
            profile = store.profile() ?: snap.profile,
            sessions = HcMappers.dedupe(store.sessions(midnight) + relabel(snap.hcExercise), now),
            doses = store.doses(midnight.minus(Duration.ofHours(24))),
            checkIns = store.checkIns(Instant.EPOCH),
            water = store.water(midnight),
            missedNights = missedNights(snap.date),
            recentActivities = recentActivities(midnight),
            lastSync = softly { store.lastSync() },
            zones = zones(),
            strapReminder = strapReminder(snap.date),
        )
    }

    /**
     * Puts back the sessions Elio wrote to Health Connect that the store no longer has (after a reinstall or a new
     * phone). Deleting a session removes its record too, so a session the user deleted does not return.
     */
    internal suspend fun restoreOwnSessions(from: Instant, to: Instant) {
        val own = softly { health.ownExercise(from, to) }.orEmpty()
        if (own.isEmpty()) return
        val have = store.sessions(from).map { it.id }.toSet()
        own.filter { it.id !in have }.forEach { softly { store.upsertSession(it) } }
    }

    /** Same for caffeine: doses Health Connect holds that the store lacks (matched by time and amount) are added back. */
    internal suspend fun restoreOwnDoses(from: Instant, to: Instant) {
        val own = softly { health.ownCaffeine(from, to) }.orEmpty()
        if (own.isEmpty()) return
        val have = store.doses(from).map { it.at.toEpochMilli() to Math.round(it.mg) }.toMutableList()
        own.forEach { d ->
            val key = d.at.toEpochMilli() to Math.round(d.mg)
            if (!have.remove(key)) softly { store.addDose(d) }
        }
    }

    /**
     * The nights of the 60-day window ending at [date]. A night more than two days old is final, so the ones in the
     * store's night cache are not read again: only the days after the cached coverage come from Health Connect.
     * Reads the whole window when the cache does not reach back to its start, then seeds the cache.
     */
    private suspend fun nights(date: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals> {
        val first = date.minusDays(SLEEP_DAYS)
        val finalTo = date.minusDays(FINAL_AFTER_DAYS)
        val keepFrom = first.minusDays(CACHE_SLACK_DAYS)
        val cache = store.nightCache()
        val covered = cache?.takeIf { !it.from.isAfter(first) && !it.to.isBefore(first) }
        // the last day the cache answers for; the day before the window when it answers for none
        val reach = covered?.let { if (it.to.isBefore(date)) it.to else date } ?: first.minusDays(1)
        val have = covered?.nights.orEmpty().map { it.date }.toSet()
        // a night whose sleep landed after it was cached as empty (late watch sync) is read again from its date on
        val late = sleep.map { it.endIn(zone).toLocalDate() }
            .filter { !it.isBefore(first) && !it.isAfter(reach) && it !in have }.minOfOrNull { it.toEpochDay() }
        val readFrom = late?.let(LocalDate::ofEpochDay) ?: reach.plusDays(1)
        val fresh = if (readFrom.isAfter(date)) emptyList() else health.nights(readFrom, date, zone, sleep)
        val stale = { d: LocalDate -> !d.isBefore(readFrom) && !d.isAfter(date) }
        val next = NightCache(
            if (covered == null) first else if (covered.from.isBefore(keepFrom)) keepFrom else covered.from,
            if (covered == null || covered.to.isBefore(finalTo)) finalTo else covered.to,
            covered?.nights.orEmpty().filter { !it.date.isBefore(keepFrom) && !stale(it.date) } + fresh.filter { !it.date.isAfter(finalTo) },
        )
        if (next != cache) store.saveNightCache(next)
        return covered?.nights.orEmpty().filter { !it.date.isBefore(first) && !it.date.isAfter(reach) && !stale(it.date) } + fresh
    }

    /**
     * Reads the cached nights' signals again and adds what they lack, for when the user has just allowed one of them.
     * A value already kept stays when Health Connect no longer gives it.
     */
    internal suspend fun fillNights() {
        val cache = store.nightCache() ?: return
        if (cache.nights.isEmpty()) return
        val zone = clock.zone
        val sleep = sleep(cache.from.minusDays(1).atStartOfDay(zone).toInstant(),
            minOf(cache.to.plusDays(1).atStartOfDay(zone).toInstant(), clock.instant()))
        val fresh = health.nights(cache.from, cache.to, zone, sleep).associateBy { it.date }
        store.saveNightCache(cache.copy(nights = cache.nights.map { n ->
            val f = fresh[n.date] ?: return@map n
            n.copy(hrvMs = f.hrvMs ?: n.hrvMs, rhrBpm = f.rhrBpm ?: n.rhrBpm, respRate = f.respRate ?: n.respRate, spo2 = f.spo2 ?: n.spo2)
        }))
    }

    private class Reads(
        val nights: List<NightSignals>, val hr: List<HrSample>, val exercise: List<ActivitySession>,
        val vo2: Double?, val steps: Int?, val zepp: Instant?, val weight: Double?, val height: Double?,
    )

    /** Store-only snapshot for when Health Connect is unavailable or unreadable, so Today and sessions still work. */
    suspend fun offlineSnapshot(date: LocalDate): DaySnapshot? {
        val profile = store.profile() ?: return null
        val zone = clock.zone
        val now = clock.instant()
        val midnight = date.atStartOfDay(zone).toInstant()
        val since = midnight.minus(Duration.ofHours(24))
        val pts = store.dailyPts()
        return DaySnapshot(
            date, zone, now, profile, emptyList(), emptyList(), emptyList(), store.sessions(midnight).sortedBy { it.start },
            baselinePts(date, pts),
            store.doses(since), store.checkIns(Instant.EPOCH), null, null, null,
            ptsByDay = pts,
            water = store.water(midnight),
            missedNights = missedNights(date),
            lastSync = softly { store.lastSync() },
            zones = zones(),
            strapReminder = strapReminder(date),
        )
    }

    /**
     * Baseline daily points: the 28 stored days before [date], oldest first, skipping days with no record.
     * Pass [pts] when calling for several dates so the store is read once.
     */
    fun baselinePts(date: LocalDate, pts: Map<LocalDate, Int> = store.dailyPts()): List<Int> {
        return LoadEngine.baseline(date, pts)
    }

    /**
     * Keeps [m]'s plan for its day, so the day can later be judged by it. The plan follows the day until its bedtime; from
     * then on it is settled, and a goal changed late at night does not rewrite what the evening was asked for.
     */
    fun keepPlan(m: DayModel) {
        val date = m.snapshot.date
        val plan = PlannedDay(date, m.lightsOut, m.budgetPts)
        softly {
            val kept = store.plans(date).firstOrNull { it.date == date }
            if (kept != plan && (kept == null || m.snapshot.now.isBefore(kept.bed))) store.savePlan(plan)
        }
    }

    /** [snap] with its past points read again, for when a backfill has just changed them. */
    fun withPastPts(snap: DaySnapshot): DaySnapshot {
        val pts = store.dailyPts()
        return snap.copy(dailyPts = baselinePts(snap.date, pts), ptsByDay = pts)
    }

    /**
     * Reads [from]..[to] (inclusive, ends no later than now) from Health Connect in one pass per record type:
     * exercise from Zepp and other apps scored against the HR inside each session, the night into each day, each day's steps, and
     * each day's everyday activity from that day's HR outside every session (Elio's from the store included).
     * HR is one range read for the whole span, shared by sessions and everyday activity.
     * [sleepRecords] reuses sleep already read (e.g. the snapshot's 60 days) instead of reading it again.
     * Every date in the range gets an entry, so callers can tell a loaded empty day from an unloaded one.
     * Exercise and steps the store already holds are kept when the user has since refused them.
     */
    suspend fun pastDays(
        from: LocalDate, to: LocalDate, hr: HrParams, sleepRecords: List<SleepRecord>? = null,
    ): Map<LocalDate, PastDay> {
        if (to.isBefore(from)) return emptyMap()
        val zone = clock.zone
        val now = clock.instant()
        // each record belongs to the date on the clock it happened on, so a workout from before a flight keeps its day
        val zones = zones()
        val (start, stop) = zones.range(from, to, zone)
        val end = minOf(stop, now)
        if (!end.isAfter(start)) return emptyMap()
        val allowed = health.allowedReads()
        val noExercise = OptionalRead.EXERCISE !in allowed
        val noSteps = OptionalRead.STEPS !in allowed
        val kept = if (noExercise || noSteps) store.pastDays(from, to) else emptyMap()
        val samples = health.heartRate(start, end)
        val byDayHr = samples.groupBy { zones.dateOf(it.at, zone) }
        val zepp = relabel(health.exercise(start, end)).map { s ->
            DayModelFactory.score(s, samples, hr, now)
        }.groupBy { zones.dateOf(it.start, zone) }
        val elio = rescoreStrapless(store.sessions(start).filter { it.start.isBefore(end) }, samples, hr)
            .groupBy { zones.dateOf(it.start, zone) }
        val records = sleepRecords ?: sleep(from.minusDays(1).atStartOfDay(zone).toInstant(), end)
        val nights = SleepProcessor.days(records, zone).associateBy { it.date }
        val steps = stepsByDay(from, to, zone)
        return dates(from, to).associateWith { d ->
            val hc = (if (noExercise) kept[d]?.zepp else zepp[d]).orEmpty().sortedBy { it.start }
            val everyday = EverydayEngine.session(d, byDayHr[d].orEmpty(), hr, hc + elio[d].orEmpty(), now)
            PastDay(d, hc, nights[d], if (noSteps) kept[d]?.steps else steps[d], everyday)
        }
    }

    /**
     * Past days [from]..[to], store first. Days the store holds are returned with no Health Connect call; absent days
     * are read once ([pastDays]), saved, and then served from the store. Today and yesterday are always read live
     * (and not saved: they are still changing; the sync saves them once final).
     * Sessions of newly read days are scored with night-derived [HrParams] (the nights in the store's cache, the same
     * resting HR [DayModelFactory] uses), not the profile default. Days saved earlier by [HealthSync] keep the pts
     * they were saved with (its default resting HR of 63); re-scoring them would need their HR samples, which is
     * the very read this avoids. [relabelPast] re-scores a session with current params when the user relabels it.
     * Empty when there is no profile.
     */
    suspend fun pastDaysStored(from: LocalDate, to: LocalDate, zone: ZoneId): List<PastDay> {
        if (to.isBefore(from)) return emptyList()
        val profile = store.profile() ?: return emptyList()
        val yesterday = LocalDate.now(clock.withZone(zone)).minusDays(1)
        val all = dates(from, to)
        val settled = all.filter { it.isBefore(yesterday) }
        val live = all.filter { !it.isBefore(yesterday) }
        val stored = if (settled.isEmpty()) emptyMap() else store.pastDays(settled.first(), settled.last())
        val missing = settled.filter { it !in stored }
        val hr = LoadEngine.hrParams(
            store.nightCache()?.nights.orEmpty().sortedBy { it.date.toEpochDay() }.mapNotNull { it.rhrBpm },
            null, profile.age, profile.male,
        )
        val read = mutableMapOf<LocalDate, PastDay>()
        if (missing.isNotEmpty()) {
            val fresh = pastDays(missing.first(), missing.last(), hr).filterKeys { it in missing }
            store.savePastDays(fresh.values)
            read += store.pastDays(missing.first(), missing.last()).filterKeys { it in missing }.ifEmpty { fresh }
        }
        if (live.isNotEmpty()) read += pastDays(live.first(), live.last(), hr)
        return all.mapNotNull { stored[it] ?: read[it] }
    }

    /** One grouped read for the span; steps are optional context, so a missing permission or a failed read leaves every day null. */
    private suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> = try {
        health.stepsByDay(from, to, zone)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Diag.failed("steps by day read", e)
        emptyMap()
    }

    /**
     * [list] with each other app's session's activity resolved against the user's corrections ([HcMappers.resolve]):
     * a session whose activity changes loses its pts so it is scored again for the new activity.
     */
    fun relabel(list: List<ActivitySession>): List<ActivitySession> {
        if (list.none { it.source != Source.ELIO }) return list
        val overrides = store.activityOverrides()
        val learned = store.learnedActivities()
        return list.map { s ->
            val a = HcMappers.resolve(s, overrides, learned)
            if (a == s.activity) s else s.copy(activity = a, pts = 0)
        }
    }

    /**
     * Applies [relabel] to loaded past days and re-scores the sessions whose activity changed, from [cachedHr]
     * (by session id) or else the HR inside the session read from Health Connect. Returns only the days that changed.
     */
    suspend fun relabelPast(
        days: Map<LocalDate, PastDay>, hr: HrParams, cachedHr: Map<String, List<HrSample>> = emptyMap(),
    ): Map<LocalDate, PastDay> {
        val now = clock.instant()
        val out = mutableMapOf<LocalDate, PastDay>()
        for ((d, day) in days) {
            val next = relabel(day.zepp)
            if (next == day.zepp) continue
            out[d] = day.copy(zepp = next.zip(day.zepp) { n, old ->
                if (n.activity == old.activity) return@zip n
                val sEnd = minOf(n.end ?: now, now)
                val samples = cachedHr[n.id] ?: if (sEnd.isAfter(n.start)) health.heartRate(n.start, sEnd) else emptyList()
                DayModelFactory.score(n, samples, hr, now)
            })
        }
        return out
    }

    /**
     * Sessions per day for [from]..[to]: Elio sessions from the store (read live, so edits and deletes show at once)
     * plus the sessions from [zepp] (other apps' and everyday activity), deduped by [HcMappers.dedupe].
     */
    fun sessionsByDay(
        from: LocalDate, to: LocalDate, zepp: (LocalDate) -> List<ActivitySession>,
    ): Map<LocalDate, List<ActivitySession>> {
        if (to.isBefore(from)) return emptyMap()
        val zone = clock.zone
        val now = clock.instant()
        val zones = zones()
        val (start, end) = zones.range(from, to, zone)
        val elio = store.sessions(start).filter { it.start.isBefore(end) }.groupBy { zones.dateOf(it.start, zone) }
        return dates(from, to).associateWith { d ->
            val h = elio[d].orEmpty()
            HcMappers.dedupe(h + zepp(d), now)
        }
    }

    /**
     * Persists daily points for loaded past days so the 28-day baseline has history from before the app was installed.
     * Fills days with no stored value, and always rewrites yesterday (it may have been saved mid-day, or Zepp synced late).
     * Days with neither sleep, sessions nor steps are skipped: the strap was likely not worn, and a 0 would drag the
     * baseline down. A worn day without workouts stores an explicit 0, so charts show a real rest day, not a gap.
     * Days in [force] are rewritten too (e.g. after the user relabels a session on them).
     * Returns true when any stored value changed.
     */
    fun backfill(today: LocalDate, days: Map<LocalDate, PastDay>, force: Set<LocalDate> = emptySet()): Boolean {
        val past = days.keys.filter { it.isBefore(today) }
        if (past.isEmpty()) return false
        val stored = store.dailyPts()
        val yesterday = today.minusDays(1)
        val todo = past.filter { it !in stored || it == yesterday || it in force }
        if (todo.isEmpty()) return false
        // LocalDate is Comparable<ChronoLocalDate>, so order by epoch day to keep the LocalDate type
        val sessions = sessionsByDay(todo.minBy { it.toEpochDay() }, todo.maxBy { it.toEpochDay() }) { days[it]?.sessions.orEmpty() }
        val changed = mutableMapOf<LocalDate, Int>()
        for (d in todo.sortedBy { it.toEpochDay() }) {
            val list = sessions[d].orEmpty()
            val worn = days[d]?.sleep?.main != null || (days[d]?.steps ?: 0) > 0
            if (list.isEmpty() && !worn) continue
            val pts = list.sumOf { it.pts }
            if (stored[d] != pts) changed[d] = pts
        }
        if (changed.isEmpty()) return false
        store.saveDailyPts(changed)
        return true
    }

    private fun dates(from: LocalDate, to: LocalDate): List<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()

    companion object {
        /** Days the budget baseline looks back over, and so the minimum history to backfill. */
        const val BASELINE_DAYS = LoadEngine.BASELINE_DAYS

        /** Days of sleep and nights a snapshot reads before its date. */
        const val SLEEP_DAYS = 60L

        /** How far back a snapshot looks for Elio sessions the store lost. */
        const val RESTORE_DAYS = 7L

        /** How far back the sessions the plan learns favourite activities from reach. */
        const val RECENT_DAYS = 14L

        /** A night is final (no record will land in it any more) once its date is this many days before the snapshot's. */
        private const val FINAL_AFTER_DAYS = 2L

        /** Days of nights kept before the window, so the cache still reaches back to its start tomorrow. */
        private const val CACHE_SLACK_DAYS = 7L
    }
}

/** Optional reads fall back to null on failure but never swallow cancellation. */
private inline fun <T> softly(block: () -> T?): T? =
    try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("optional read", e); null }
