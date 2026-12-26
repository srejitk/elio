package io.github.srejitk.elio.data

import io.github.srejitk.elio.data.db.*
import io.github.srejitk.elio.engine.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Serializable internal data class DrinkJson(val name: String, val mg: Int)

@Serializable internal data class ProfileJson(
    val age: Int, val male: Boolean, val weightKg: Double, val caffeineHalfLifeH: Double,
    val windDownReminder: Boolean, val theme: String, val targetWake: String? = null,
    val heightCm: Double? = null, val waistCm: Double? = null, val nudgesOff: List<String> = emptyList(),
    val waterGoalMl: Int? = null, val caffeineThresholdMg: Int = CaffeineEngine.DEFAULT_THRESHOLD_MG.toInt(),
    val windDownLeadMin: Int = WindDownCue.DEFAULT_LEAD_MIN, val windDownAction: String? = null,
    /** Null (a row from before drinks) reads as [ORIGINAL_DRINKS]; an empty list stays empty. */
    val drinks: List<DrinkJson>? = null,
    /** Null (a row from before sounds) reads as on. */
    val sounds: Boolean? = null,
    /** Null (a row from before the review) reads as on. */
    val eveningReview: Boolean? = null,
    /** Null (no sleep goal, or a row from before it) reads as no goal bedtime. */
    val goalBed: String? = null,
    /** Null (a row from before there was more than one set) reads as [Defaults.ORIGINAL], so an update moves nothing. */
    val defaults: String? = null,
    /** Null (a row from before habits) reads as on. */
    val habitLog: Boolean? = null,
)

@Serializable internal data class SessionJson(
    val id: String, val activity: String, val start: Long, val end: Long? = null, val source: String, val pts: Int = 0,
    val hcType: Int? = null, val hcTitle: String? = null, val hcNotes: String? = null, val origin: String? = null,
    val activeSec: Int? = null,
)

@Serializable internal data class SpanJson(val start: Long, val end: Long, val stage: String)

@Serializable internal data class RecordJson(val start: Long, val end: Long, val asleepMin: Int, val stages: List<SpanJson> = emptyList(),
    /** Null (a night saved before zones were) takes its zone from the history. */
    val zone: String? = null)

@Serializable internal data class SleepJson(
    val date: String, val main: RecordJson? = null, val naps: List<RecordJson> = emptyList(),
    val tstMin: Int, val midsleepHour: Double,
)

/** [Store] over the Room database. Rows that no longer parse (an unknown enum name, a bad date) are skipped. */
class RoomStore(private val db: ElioDatabase) : Store {
    private val dao get() = db.dao()
    private val json = Json { ignoreUnknownKeys = true }

    /** Heart rate the strap reported live, one row per minute. */
    fun putHrMinutes(rows: List<HrMinuteRow>) = dao.putHrMinutes(rows)

    /** Each minute's average stands at the middle of its minute. */
    @Synchronized override fun strapHr(from: Instant, to: Instant): List<HrSample> =
        dao.hrMinutesSince(from.toEpochMilli() - 60_000).map { HrSample(Instant.ofEpochMilli(it.minuteMs + 30_000), it.bpm) }
            .filter { !it.at.isBefore(from) && it.at.isBefore(to) }

    // a session with no end time is stored with this end
    private val noEnd = Long.MIN_VALUE

    private fun <T> tx(f: () -> T): T = db.runInTransaction<T>(f)

    @Synchronized override fun exportBackup(nowMs: Long): String = tx { Backup.export(dao, nowMs) }

    @Synchronized override fun importBackup(text: String): BackupResult {
        val file = Backup.parse(text)
        return tx { Backup.merge(dao, file) }
    }

    @Synchronized override fun profile(): Profile? = dao.profile()?.let { row -> parseProfile(row.json) }

    @Synchronized override fun saveProfile(p: Profile) = dao.putProfile(ProfileRow(1, profileJson(p)))

    /** [p] as the profile row stores it. */
    internal fun profileJson(p: Profile): String = json.encodeToString(
        ProfileJson.serializer(),
        ProfileJson(p.age, p.male, p.weightKg, p.caffeineHalfLifeH, p.windDownReminder, p.theme.name,
            p.targetWake?.format(DateTimeFormatter.ofPattern("HH:mm")), p.heightCm, p.waistCm, p.nudgesOff.sorted(), p.waterGoalMl, p.caffeineThresholdMg, p.windDownLeadMin, p.windDownAction,
            p.drinks.map { DrinkJson(it.name, it.mg) }, p.sounds, p.eveningReview,
            p.goalBed?.format(DateTimeFormatter.ofPattern("HH:mm")), p.defaults.name, p.habitLog),
    )

    /** A stored profile row read back; null when it no longer parses. */
    internal fun parseProfile(text: String): Profile? =
        runCatching {
            val it = json.decodeFromString(ProfileJson.serializer(), text)
            Profile(
                it.age, it.male, it.weightKg, it.caffeineHalfLifeH, it.windDownReminder,
                runCatching { ThemePref.valueOf(it.theme) }.getOrDefault(ThemePref.SYSTEM),
                it.targetWake?.let { t -> runCatching { LocalTime.parse(t) }.getOrNull() },
                it.heightCm, it.waistCm, it.nudgesOff.toSet(), it.waterGoalMl, it.caffeineThresholdMg,
                it.windDownLeadMin, it.windDownAction,
                it.drinks?.map { d -> Drink(d.name, d.mg) } ?: ORIGINAL_DRINKS,
                it.sounds ?: true, it.eveningReview ?: true,
                it.goalBed?.let { t -> runCatching { LocalTime.parse(t) }.getOrNull() },
                it.defaults?.let { d -> runCatching { Defaults.valueOf(d) }.getOrDefault(Defaults.GENERAL) } ?: Defaults.ORIGINAL,
                it.habitLog ?: true,
            )
        }.getOrNull()

    /** [p] exactly as saving and reading it back would return it (times keep minutes only, and so on). */
    internal fun roundTrip(p: Profile): Profile = parseProfile(profileJson(p)) ?: p

    @Synchronized override fun momentLabels(from: Instant): List<MomentLabelRecord> =
        dao.momentLabelsFrom(from.toEpochMilli()).mapNotNull { r ->
            runCatching {
                MomentLabelRecord(Instant.ofEpochMilli(r.startMs), Instant.ofEpochMilli(r.endMs), MomentKind.valueOf(r.kind), MomentLabel.valueOf(r.label))
            }.getOrNull()
        }

    @Synchronized override fun saveMomentLabel(r: MomentLabelRecord) =
        dao.putMomentLabel(MomentLabelRow(r.start.toEpochMilli(), r.end.toEpochMilli(), r.kind.name, r.label.name))

    @Synchronized override fun deleteMomentLabel(start: Instant) = dao.deleteMomentLabel(start.toEpochMilli())

    @Synchronized override fun doses(from: Instant): List<CaffeineDose> =
        dao.dosesSince(from.toEpochMilli()).map { CaffeineDose(Instant.ofEpochMilli(it.at), it.mg) }

    @Synchronized override fun addDose(d: CaffeineDose) = dao.putDose(DoseRow(d.at.toEpochMilli(), d.mg))

    @Synchronized override fun removeDose(d: CaffeineDose) = dao.deleteOneDose(d.at.toEpochMilli(), d.mg)

    @Synchronized override fun water(from: Instant): List<WaterEntry> =
        dao.waterSince(from.toEpochMilli()).map { WaterEntry(Instant.ofEpochMilli(it.at), it.ml) }

    @Synchronized override fun addWater(e: WaterEntry) = dao.putWater(WaterRow(e.at.toEpochMilli(), e.ml))

    @Synchronized override fun removeWater(e: WaterEntry) = dao.deleteOneWater(e.at.toEpochMilli(), e.ml)

    @Synchronized override fun checkIns(from: Instant): List<EnergyCheckIn> =
        dao.checkInsSince(from.toEpochMilli()).map { EnergyCheckIn(Instant.ofEpochMilli(it.at), it.rating) }

    @Synchronized override fun addCheckIn(c: EnergyCheckIn) = dao.putCheckIn(CheckInRow(c.at.toEpochMilli(), c.rating))

    @Synchronized override fun replaceCheckIn(c: EnergyCheckIn, replaceFrom: Instant) = tx {
        dao.deleteCheckInsFrom(replaceFrom.toEpochMilli())
        dao.putCheckIn(CheckInRow(c.at.toEpochMilli(), c.rating))
    }

    @Synchronized override fun sessions(from: Instant): List<ActivitySession> =
        dao.sessions().filter { it.start >= from.toEpochMilli() }.mapNotNull {
            runCatching {
                ActivitySession(
                    it.id, Activity.valueOf(it.activity), Instant.ofEpochMilli(it.start),
                    if (it.end == noEnd) null else Instant.ofEpochMilli(it.end), Source.valueOf(it.source), it.pts.toInt(),
                    it.hcType, null, null, it.origin, it.activeSec?.toInt(), it.strapHr?.let { v -> v != 0 },
                )
            }.getOrNull()
        }

    @Synchronized override fun upsertSession(s: ActivitySession) = dao.putSession(SessionRow(
        s.id, s.activity.name, s.start.toEpochMilli(), s.end?.toEpochMilli() ?: noEnd, s.source.name, s.pts.toDouble(),
        s.hcType, s.origin, s.activeSec?.toLong(), s.strapHr?.let { if (it) 1 else 0 },
    ))

    @Synchronized override fun deleteSession(id: String) = dao.deleteSession(id)

    @Synchronized override fun dailyPts(): Map<LocalDate, Int> =
        dao.daysBetween("0000-01-01", "9999-12-31").mapNotNull { r ->
            val pts = r.pts ?: return@mapNotNull null
            runCatching { LocalDate.parse(r.date) }.getOrNull()?.let { it to pts.toInt() }
        }.toMap()

    private fun withPts(date: String, pts: Int): DayRow =
        (dao.day(date) ?: DayRow(date, null, null, null)).copy(pts = pts.toDouble())

    @Synchronized override fun saveDailyPts(date: LocalDate, pts: Int) = tx { dao.putDay(withPts(date.toString(), pts)) }

    @Synchronized override fun saveDailyPts(all: Map<LocalDate, Int>) {
        if (all.isEmpty()) return
        tx { dao.putDays(all.map { (d, p) -> withPts(d.toString(), p) }) }
    }

    @Synchronized override fun pastSyncedFrom(): LocalDate? =
        dao.syncValue(PAST_FROM)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    @Synchronized override fun savePastSyncedFrom(d: LocalDate) = dao.putSyncState(SyncStateRow(PAST_FROM, d.toString()))

    @Synchronized override fun nightCache(): NightCache? {
        val from = dao.syncValue(NIGHT_FROM)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val to = dao.syncValue(NIGHT_TO)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val nights = dao.nightsBetween(from.toString(), to.toString()).filter { it.final }.mapNotNull { n ->
            runCatching { NightSignals(LocalDate.parse(n.date), n.hrvMs, n.rhrBpm, n.respRate, n.spo2, n.asleepMin) }.getOrNull()
        }
        return NightCache(from, to, nights)
    }

    @Synchronized override fun saveNightCache(c: NightCache) = tx {
        // every date in the range was read: one with no entry had no sleep, so drop any older row for it
        var d = c.from
        while (!d.isAfter(c.to)) { dao.deleteNight(d.toString()); d = d.plusDays(1) }
        dao.putNights(c.nights.map { NightRow(it.date.toString(), it.hrvMs, it.rhrBpm, it.respRate, it.spo2, it.asleepMin, true) })
        dao.putSyncState(SyncStateRow(NIGHT_FROM, c.from.toString()))
        dao.putSyncState(SyncStateRow(NIGHT_TO, c.to.toString()))
    }

    // never deletes: historical rows must outlive the rolling night cache window and never be pruned
    @Synchronized override fun saveHistoricalNights(nights: List<NightSignals>) = dao.putNights(
        nights.map { NightRow(it.date.toString(), it.hrvMs, it.rhrBpm, it.respRate, it.spo2, it.asleepMin, true) }
    )

    @Synchronized override fun historyBackfillResumePoint(): LocalDate? =
        dao.syncValue(HISTORY_RESUME)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    @Synchronized override fun saveHistoryBackfillResumePoint(d: LocalDate) =
        dao.putSyncState(SyncStateRow(HISTORY_RESUME, d.toString()))

    @Synchronized override fun activityOverrides(): Map<String, Activity> =
        dao.overrides().mapNotNull { r -> runCatching { r.sessionId to Activity.valueOf(r.activity) }.getOrNull() }.toMap()

    @Synchronized override fun saveActivityOverride(sessionId: String, a: Activity) =
        dao.putOverride(ActivityOverrideRow(sessionId, a.name))

    @Synchronized override fun learnedActivities(): Map<String, Activity> =
        dao.learnedOrigins().mapNotNull { r -> runCatching { r.key to Activity.valueOf(r.activity) }.getOrNull() }.toMap()

    @Synchronized override fun saveLearnedActivity(key: String, a: Activity?) =
        if (a == null) dao.deleteLearnedOrigin(key) else dao.putLearnedOrigin(LearnedOriginRow(key, a.name))

    // ---- past days (sync) ----

    @Synchronized override fun pastDays(from: LocalDate, to: LocalDate): Map<LocalDate, PastDay> {
        val out = LinkedHashMap<LocalDate, PastDay>()
        val zones = zones()
        for (r in dao.daysBetween(from.toString(), to.toString())) {
            val date = runCatching { LocalDate.parse(r.date) }.getOrNull() ?: continue
            val rows = dao.pastSessions(r.date)
            val sleep = rows.firstOrNull { it.id == SLEEP_ID + r.date }?.let {
                runCatching { json.decodeFromString(SleepJson.serializer(), it.json).toSleepDay().withZones(zones) }.getOrNull()
            }
            val zepp = rows.filter { !it.id.startsWith(SLEEP_ID) }.mapNotNull {
                runCatching { json.decodeFromString(SessionJson.serializer(), it.json).toSession() }.getOrNull()
            }.sortedBy { it.start }
            val everyday = r.everydayJson?.let {
                runCatching { json.decodeFromString(SessionJson.serializer(), it).toSession() }.getOrNull()
            }
            out[date] = PastDay(date, zepp, sleep, r.steps?.toInt(), everyday)
        }
        return out
    }

    /** Keeps the day's stored points: past days add their sessions, steps and sleep beside them. */
    @Synchronized override fun savePastDays(days: Collection<PastDay>) {
        if (days.isEmpty()) return
        tx {
            for (d in days) {
                val date = d.date.toString()
                val prev = dao.day(date)
                dao.putDay(DayRow(date, prev?.pts, d.steps?.toLong(),
                    d.everyday?.let { json.encodeToString(SessionJson.serializer(), it.toJson()) }))
                dao.deletePastSessions(date)
                val rows = d.zepp.map { PastSessionRow(it.id, date, json.encodeToString(SessionJson.serializer(), it.toJson())) } +
                    listOfNotNull(d.sleep?.let { PastSessionRow(SLEEP_ID + date, date, json.encodeToString(SleepJson.serializer(), it.toJson())) })
                dao.putPastSessions(rows)
            }
        }
    }

    @Synchronized override fun missedNights(from: LocalDate): List<MissedNight> =
        dao.missedNightsFrom(from.toString()).mapNotNull { r ->
            runCatching { MissedNight(LocalDate.parse(r.date), r.asleepMin, r.confirmed) }.getOrNull()
        }

    @Synchronized override fun saveMissedNight(n: MissedNight) =
        dao.putMissedNight(MissedNightRow(n.date.toString(), n.asleepMin, n.confirmed))

    @Synchronized override fun lastWakeNotified(): LocalDate? =
        dao.syncValue(WAKE_NOTIFIED)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    @Synchronized override fun saveLastWakeNotified(d: LocalDate) = dao.putSyncState(SyncStateRow(WAKE_NOTIFIED, d.toString()))

    @Synchronized override fun syncToken(): String? = dao.syncValue(TOKEN)

    @Synchronized override fun saveSyncToken(token: String?) =
        if (token == null) dao.deleteSyncState(TOKEN) else dao.putSyncState(SyncStateRow(TOKEN, token))

    @Synchronized override fun syncedReads(): Set<OptionalRead>? = dao.syncValue(SYNCED_READS)?.let { v ->
        OptionalRead.entries.filter { it.name in v.split(',') }.toSet()
    }

    @Synchronized override fun saveSyncedReads(reads: Set<OptionalRead>) =
        dao.putSyncState(SyncStateRow(SYNCED_READS, reads.joinToString(",") { it.name }))

    @Synchronized override fun habitDays(): List<HabitDay> = HabitRows.parse(dao.syncValue(HabitRows.KEY))

    @Synchronized override fun saveHabits(date: LocalDate, habits: Set<Habit>?) = tx {
        dao.putSyncState(SyncStateRow(HabitRows.KEY, HabitRows.text(HabitRows.with(habitDays(), date, habits))))
    }

    @Synchronized override fun weekFocus(): WeekFocus? = dao.syncValue(WEEK_FOCUS)?.let { v ->
        runCatching { v.split('@', limit = 2).let { (topic, monday) -> WeekFocus(FocusTopic.valueOf(topic), LocalDate.parse(monday)) } }.getOrNull()
    }

    @Synchronized override fun saveWeekFocus(f: WeekFocus?) =
        if (f == null) dao.deleteSyncState(WEEK_FOCUS) else dao.putSyncState(SyncStateRow(WEEK_FOCUS, "${f.topic.name}@${f.monday}"))

    @Synchronized override fun plans(from: LocalDate): List<PlannedDay> = parsePlans(dao.syncValue(PLANS)).filter { !it.date.isBefore(from) }

    @Synchronized override fun savePlan(p: PlannedDay) = tx {
        dao.putSyncState(SyncStateRow(PLANS, planText(withPlan(parsePlans(dao.syncValue(PLANS)), p))))
    }

    @Synchronized override fun lastSync(): LastSync? = dao.syncValue(LAST_SYNC)?.let { v ->
        runCatching {
            val (result, at) = v.split('@', limit = 2)
            LastSync(SyncResult.valueOf(result), Instant.ofEpochMilli(at.toLong()))
        }.getOrNull()
    }

    @Synchronized override fun saveLastSync(s: LastSync) =
        dao.putSyncState(SyncStateRow(LAST_SYNC, "${s.result.name}@${s.at.toEpochMilli()}"))

    @Synchronized override fun zones(): ZoneHistory = ZoneHistory(
        dao.syncValue(ZONES).orEmpty().split('\n').mapNotNull { line ->
            runCatching {
                val (at, id) = line.split('@', limit = 2)
                ZoneSpan(Instant.ofEpochMilli(at.toLong()), ZoneId.of(id))
            }.getOrNull()
        },
    )

    @Synchronized override fun saveZones(z: ZoneHistory) =
        dao.putSyncState(SyncStateRow(ZONES, z.spans.joinToString("\n") { "${it.from.toEpochMilli()}@${it.zone.id}" }))

    private fun ActivitySession.toJson() = SessionJson(id, activity.name, start.toEpochMilli(), end?.toEpochMilli(), source.name,
        pts, hcType, hcTitle, hcNotes, origin, activeSec)

    private fun SessionJson.toSession() = ActivitySession(id, Activity.valueOf(activity), Instant.ofEpochMilli(start),
        end?.let(Instant::ofEpochMilli), Source.valueOf(source), pts, hcType, hcTitle, hcNotes, origin, activeSec)

    private fun SleepRecord.toJson() = RecordJson(start.toEpochMilli(), end.toEpochMilli(), asleepMin,
        stages.map { SpanJson(it.start.toEpochMilli(), it.end.toEpochMilli(), it.stage.name) }, zone?.id)

    private fun RecordJson.toRecord() = SleepRecord(Instant.ofEpochMilli(start), Instant.ofEpochMilli(end), asleepMin,
        stages.map { StageSpan(Instant.ofEpochMilli(it.start), Instant.ofEpochMilli(it.end), Stage.valueOf(it.stage)) },
        zone?.let { runCatching { ZoneId.of(it) }.getOrNull() })

    private fun SleepDay.toJson() = SleepJson(date.toString(), main?.toJson(), naps.map { it.toJson() }, tstMin, midsleepHour)

    /** Nights saved before zones were get theirs from the history, so they too keep their clock after a flight. */
    private fun SleepDay.withZones(z: ZoneHistory): SleepDay {
        if (z.spans.isEmpty()) return this
        fun of(r: SleepRecord) = if (r.zone != null) r else r.copy(zone = z.zoneAt(r.end, z.spans.first().zone))
        return copy(main = main?.let(::of), naps = naps.map(::of))
    }

    private fun SleepJson.toSleepDay() = SleepDay(LocalDate.parse(date), main?.toRecord(), naps.map { it.toRecord() }, tstMin, midsleepHour)

    internal companion object {
        const val PLANS = "plans"
        const val PAST_FROM = "pastSyncedFrom"
        const val NIGHT_FROM = "nightCacheFrom"
        const val NIGHT_TO = "nightCacheTo"
        const val TOKEN = "syncToken"
        const val WAKE_NOTIFIED = "wakeNotified"
        const val HISTORY_RESUME = "historyBackfillResume"
        const val SYNCED_READS = "syncedReads"
        const val LAST_SYNC = "lastSync"
        const val ZONES = "zones"
        const val WEEK_FOCUS = "weekFocus"
        const val SLEEP_ID = "sleep:"

        /** [plans] with [p] in place of the one for its date, oldest first, without those too old to matter. */
        fun withPlan(plans: List<PlannedDay>, p: PlannedDay): List<PlannedDay> =
            (plans.filter { it.date != p.date && !it.date.isBefore(p.date.minusDays(Store.PLAN_DAYS)) } + p).sortedBy { it.date }

        /** One plan a line, as date@bed@points: a small list that is always read and written whole. */
        fun planText(plans: List<PlannedDay>): String = plans.joinToString("\n") { "${it.date}@${it.bed.toEpochMilli()}@${it.budgetPts}" }

        fun parsePlans(text: String?): List<PlannedDay> = text.orEmpty().lines().mapNotNull { line ->
            runCatching { line.split('@').let { (d, bed, pts) -> PlannedDay(LocalDate.parse(d), Instant.ofEpochMilli(bed.toLong()), pts.toInt()) } }.getOrNull()
        }
    }
}
