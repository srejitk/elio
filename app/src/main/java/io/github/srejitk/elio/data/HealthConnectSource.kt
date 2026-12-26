package io.github.srejitk.elio.data

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.reflect.KClass

class HealthConnectSource(
    private val context: Context, connect: () -> HealthConnectClient = { HealthConnectClient.getOrCreate(context) },
) : HealthSource {

    private val client: HealthConnectClient by lazy(connect)
    private val zepp = setOf(DataOrigin(HcMappers.ZEPP_PACKAGE))

    /** No origin filter: every app's records (Elio's own are dropped by [notOwn]). */
    private val anyApp = emptySet<DataOrigin>()

    private val Record.origin: String get() = metadata.dataOrigin.packageName
    private fun <T : Record> List<T>.notOwn(): List<T> = filter { !HcMappers.isOwn(it.origin, context.packageName) }

    /** Zepp's records when it has any, else the other apps'. */
    private fun <T : Record> List<T>.zeppFirst(): List<T> =
        filter { it.origin == HcMappers.ZEPP_PACKAGE }.ifEmpty { this }

    override suspend fun available(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    // a failure here is a failed read, not a refusal, so it is left to reach the caller
    private suspend fun grantedNow(): Set<String> = client.permissionController.getGrantedPermissions()

    private suspend fun canRead(kClass: KClass<out Record>): Boolean = HealthPermission.getReadPermission(kClass) in grantedNow()

    override suspend fun hasAllPermissions(): Boolean = grantedNow().containsAll(REQUIRED)

    override suspend fun allowedReads(): Set<OptionalRead> {
        val granted = grantedNow()
        return OptionalRead.entries.filter { permissionOf(it) in granted }.toSet()
    }

    /**
     * Runs [read] from [from]. Without the history permission Health Connect may refuse a span that reaches back more
     * than 30 days, so a refused one is read again from there. Any other refusal (no background access) still fails.
     */
    private suspend fun <T> reaching(from: Instant, read: suspend (Instant) -> T): T = try {
        read(from)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) { // which exception it is depends on the Health Connect version
        // a minute inside the limit, which is measured when the read arrives
        val limit = Instant.now().minus(Duration.ofDays(DEFAULT_HISTORY_DAYS)).plusSeconds(60)
        if (!from.isBefore(limit) || HISTORY in grantedNow()) throw e
        read(limit)
    }

    /** Pages through every record; on a malformed record retries per day and skips bad days. */
    private suspend fun <T : Record> readAll(
        kClass: KClass<T>, from: Instant, to: Instant, origins: Set<DataOrigin> = zepp,
    ): List<T> = reaching(from) { start -> if (start.isBefore(to)) readSpan(kClass, start, to, origins) else emptyList() }

    /** [readAll] for a type the user may have refused: then there is simply nothing. */
    private suspend fun <T : Record> readOptional(
        kClass: KClass<T>, from: Instant, to: Instant, origins: Set<DataOrigin> = zepp,
    ): List<T> = if (canRead(kClass)) readAll(kClass, from, to, origins) else emptyList()

    private suspend fun <T : Record> readSpan(
        kClass: KClass<T>, from: Instant, to: Instant, origins: Set<DataOrigin>,
    ): List<T> = Perf.timed("read ${kClass.simpleName} days=${Duration.between(from, to).toDays()}", { it.size }) { try {
        page(kClass, TimeRangeFilter.between(from, to), origins)
    } catch (e: IllegalArgumentException) {
        val out = mutableListOf<T>()
        var s = from
        while (s < to) {
            val e2 = minOf(s.plus(Duration.ofDays(1)), to)
            try { out += page(kClass, TimeRangeFilter.between(s, e2), origins) } catch (x: IllegalArgumentException) { Diag.failed("read ${kClass.simpleName} day", x) }
            s = e2
        }
        out
    } }

    private suspend fun <T : Record> page(
        kClass: KClass<T>, range: TimeRangeFilter, origins: Set<DataOrigin>,
    ): List<T> {
        val all = mutableListOf<T>()
        var token: String? = null
        var pages = 0
        do {
            val resp = client.readRecords(
                ReadRecordsRequest(kClass, range, origins, pageSize = 1000, pageToken = token)
            )
            all += resp.records
            token = resp.pageToken?.takeIf { it.isNotEmpty() }
        } while (token != null && ++pages < 500)
        return all
    }

    private fun sleepOf(r: SleepSessionRecord): SleepRecord {
        val spans = r.stages.map { StageSpan(it.startTime, it.endTime, HcMappers.stageOf(it.stage)) }
        return SleepRecord(r.startTime, r.endTime, HcMappers.asleepMin(r.startTime, r.endTime, spans), spans,
            HcMappers.recordZone(r.endZoneOffset))
    }

    /** Sleep from every app, each night (by wake date) from Zepp when it has it, else from one other app. */
    private suspend fun sleepRecords(from: Instant, to: Instant): List<SleepSessionRecord> {
        val zone = ZoneId.systemDefault()
        return HcMappers.preferZepp(
            readAll(SleepSessionRecord::class, from, to, anyApp).notOwn(),
            key = { it.endTime.atZone(zone).toLocalDate() }, origin = { it.origin },
            duration = { Duration.between(it.startTime, it.endTime).seconds },
        )
    }

    override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> =
        sleepRecords(from, to).map(::sleepOf).sortedBy { it.start }

    /**
     * One read for the whole range. Elio's own strap samples come first (the most accurate, and only there during
     * sessions), then Zepp's, then other apps' (most samples first), each only where the layers before have nothing.
     */
    override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> {
        val (own, theirs) = readAll(HeartRateRecord::class, from, to, anyApp)
            .partition { HcMappers.isOwn(it.origin, context.packageName) }
        fun samples(rs: List<HeartRateRecord>) = rs.flatMap { r -> r.samples.map { HrSample(it.time, it.beatsPerMinute.toInt()) } }
        val byOrigin = theirs.groupBy { it.origin }.mapValues { (_, rs) -> samples(rs) }
        val others = byOrigin.filterKeys { it != HcMappers.ZEPP_PACKAGE }.values.sortedByDescending { it.size }
        return HcMappers.mergeHr(listOf(samples(own), byOrigin[HcMappers.ZEPP_PACKAGE].orEmpty()) + others)
    }

    override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals> {
        val start = from.minusDays(1).atStartOfDay(zone).toInstant()
        val end = to.plusDays(1).atStartOfDay(zone).toInstant()
        // every app, Zepp first: per night the sleep ([sleep], already read) and each signal come from Zepp when it has them
        val (hrv, resp, spo2, rhr) = coroutineScope {
            val hrv = async { readOptional(HeartRateVariabilityRmssdRecord::class, start, end, anyApp).notOwn() }
            val resp = async { readOptional(RespiratoryRateRecord::class, start, end, anyApp).notOwn() }
            val spo2 = async { readOptional(OxygenSaturationRecord::class, start, end, anyApp).notOwn() }
            val rhr = async { readOptional(RestingHeartRateRecord::class, start, end, anyApp).notOwn() }
            Signals(hrv.await(), resp.await(), spo2.await(), rhr.await())
        }
        val out = mutableListOf<NightSignals>()
        var d = from
        while (!d.isAfter(to)) {
            val date = d
            val main = sleep.filter { it.endIn(zone).toLocalDate() == date }
                .maxByOrNull { Duration.between(it.start, it.end) }
            if (main != null) {
                fun inSleep(t: Instant) = !t.isBefore(main.start) && t.isBefore(main.end)
                out += NightSignals(
                    date = date,
                    hrvMs = hrv.filter { inSleep(it.time) }.zeppFirst().map { it.heartRateVariabilityMillis }.averageOrNull(),
                    rhrBpm = rhr.filter { it.time.atZone(main.zone ?: zone).toLocalDate() == date }.zeppFirst()
                        .maxByOrNull { it.time }?.beatsPerMinute?.toDouble(),
                    respRate = resp.filter { inSleep(it.time) }.zeppFirst().map { it.rate }.averageOrNull(),
                    spo2 = spo2.filter { inSleep(it.time) }.zeppFirst().map { it.percentage.value }.averageOrNull(),
                    asleepMin = main.asleepMin,
                )
            }
            d = d.plusDays(1)
        }
        return out
    }

    private data class Signals(
        val hrv: List<HeartRateVariabilityRmssdRecord>, val resp: List<RespiratoryRateRecord>,
        val spo2: List<OxygenSaturationRecord>, val rhr: List<RestingHeartRateRecord>,
    )

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()

    /** Exercise from every app except Elio (its own sessions come from the store); overlaps are deduped later. */
    override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> =
        readOptional(ExerciseSessionRecord::class, from, to, anyApp).notOwn()
            .map {
                val activity = HcMappers.activityOf(it.exerciseType, it.title, it.notes)
                if (HcMappers.activityOf(it.exerciseType) == Activity.OTHER) {
                    // never the title or notes: they are another app's free text and can hold anything
                    Log.d("Elio", "Exercise ${it.metadata.id} from ${it.origin}: exerciseType=${it.exerciseType} -> $activity")
                }
                ActivitySession(
                    id = HcMappers.sessionId(it.origin, it.metadata.id), activity = activity,
                    start = it.startTime, end = it.endTime, source = HcMappers.sourceOf(it.origin), pts = 0,
                    hcType = it.exerciseType, hcTitle = it.title, hcNotes = it.notes, origin = it.origin,
                )
            }.sortedBy { it.start }

    /** Elio's own sessions in Health Connect: what a reinstall or a new phone has lost from the store. */
    override suspend fun ownExercise(from: Instant, to: Instant): List<ActivitySession> {
        val own = setOf(DataOrigin(context.packageName))
        val exercise = readAll(ExerciseSessionRecord::class, from, to, own)
            .mapNotNull { r ->
                val id = HcMappers.sessionIdOfClient(r.metadata.clientRecordId) ?: return@mapNotNull null
                ActivitySession(id, HcMappers.activityOf(r.exerciseType, r.title), r.startTime, r.endTime, Source.ELIO, 0,
                    hcType = r.exerciseType, origin = r.origin)
            }
        return (exercise + ownMindfulness(from, to, own)).distinctBy { it.id }.sortedBy { it.start }
    }

    /** Elio's own mindfulness records; empty, never an error, when the provider or the read permission is missing. */
    @OptIn(ExperimentalMindfulnessSessionApi::class)
    private suspend fun ownMindfulness(from: Instant, to: Instant, own: Set<DataOrigin>): List<ActivitySession> {
        if (!mindfulnessAvailable() || !granted(MINDFULNESS_READ)) return emptyList()
        return bestEffort(emptyList()) {
            readAll(MindfulnessSessionRecord::class, from, to, own).mapNotNull { r ->
                HcMappers.ownMindfulnessSession(r.metadata.clientRecordId, r.startTime, r.endTime, r.origin)
            }
        }
    }

    /** Whether this Health Connect provider supports mindfulness sessions; false when it cannot say (older providers). */
    @OptIn(ExperimentalMindfulnessSessionApi::class)
    private fun mindfulnessAvailable(): Boolean = try { mindfulnessOn(client) } catch (_: Exception) { false }

    private suspend fun granted(permission: String): Boolean =
        bestEffort(false) { client.permissionController.getGrantedPermissions().contains(permission) }

    private suspend fun <T> bestEffort(default: T, block: suspend () -> T): T =
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { Diag.failed("best-effort read", e); default }

    /** Zepp's latest VO2 max, else the latest any other app wrote. */
    override suspend fun vo2(): Double? =
        (latest(Vo2MaxRecord::class, 90) ?: readOptional(Vo2MaxRecord::class, Instant.now().minus(Duration.ofDays(90)), Instant.now(), anyApp)
            .notOwn().maxByOrNull { it.time })?.vo2MillilitersPerMinuteKilogram

    override suspend fun weightKg(): Double? =
        latest(WeightRecord::class, 365, emptySet())?.weight?.inKilograms

    override suspend fun heightCm(): Double? =
        latest(HeightRecord::class, 365 * 5, emptySet())?.height?.inMeters?.times(100)

    private suspend fun <T : Record> latest(kClass: KClass<T>, days: Long, origins: Set<DataOrigin> = zepp): T? {
        if (!canRead(kClass)) return null
        val now = Instant.now()
        return Perf.timed("latest ${kClass.simpleName} days=$days", { if (it == null) 0 else 1 }) {
            reaching(now.minus(Duration.ofDays(days))) { from ->
                client.readRecords(
                    ReadRecordsRequest(
                        kClass, TimeRangeFilter.between(from, now), origins,
                        ascendingOrder = false, pageSize = 1,
                    )
                ).records.firstOrNull()
            }
        }
    }

    override suspend fun steps(date: LocalDate, zone: ZoneId): Int? {
        if (!canRead(StepsRecord::class)) return null
        // Aggregate API: readRecords chokes on zero-length StepsRecords. Every app: Health Connect dedupes overlapping
        // step counts by the user's data-source priority.
        val s = date.atStartOfDay(zone).toInstant()
        val e = date.plusDays(1).atStartOfDay(zone).toInstant()
        val r = Perf.timed("aggregate steps days=1") {
            client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(s, e), anyApp))
        }
        return r[StepsRecord.COUNT_TOTAL]?.toInt()
    }

    override suspend fun stepBuckets(from: Instant, to: Instant): List<StepBucket> {
        val recs = readOptional(StepsRecord::class, from, to, zepp)
        return HcMappers.zeppBuckets(recs.map { Triple(it.origin, it.startTime, it.endTime) }, recs.map { it.count })
    }

    override suspend fun stepsBetween(from: Instant, to: Instant): Int? {
        if (!to.isAfter(from) || !canRead(StepsRecord::class)) return null
        val r = client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(from, to), anyApp))
        return r[StepsRecord.COUNT_TOTAL]?.toInt()?.takeIf { it > 0 }
    }

    /** Elio's own caffeine entries in Health Connect: what a reinstall or a new phone has lost from the store. */
    override suspend fun ownCaffeine(from: Instant, to: Instant): List<CaffeineDose> =
        readAll(NutritionRecord::class, from, to, setOf(DataOrigin(context.packageName)))
            .filter { it.metadata.clientRecordId?.startsWith(HcMappers.CAFFEINE_CLIENT_PREFIX) == true }
            .mapNotNull { r -> r.caffeine?.let { CaffeineDose(r.startTime, it.inMilligrams) } }
            .sortedBy { it.at }

    /** One grouped aggregate for the span instead of one per day; the period form takes local date-times. */
    override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> {
        if (!canRead(StepsRecord::class)) return emptyMap()
        val groups = Perf.timed("aggregate steps grouped days=${to.toEpochDay() - from.toEpochDay() + 1}", { it.size }) {
            client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(
                setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay()),
                Period.ofDays(1), anyApp,
            ))
        }
        return groups.mapNotNull { g -> g.result[StepsRecord.COUNT_TOTAL]?.let { g.startTime.toLocalDate() to it.toInt() } }.toMap()
    }

    /** Covers the types the user allows: one refused type would fail the whole request. */
    override suspend fun changeToken(): String? {
        val granted = grantedNow()
        val types = CHANGE_TYPES.filter { HealthPermission.getReadPermission(it) in granted }.toSet()
        return if (types.isEmpty()) null else client.getChangesToken(ChangesTokenRequest(types))
    }

    /** Local dates of records upserted since [token], following hasMore pages. Deletions carry no date and are not tracked. */
    override suspend fun changedDates(token: String, zone: ZoneId): ChangeSet {
        val dates = mutableSetOf<LocalDate>()
        var current = token
        var pages = 0
        try {
            do {
                val resp = client.getChanges(current)
                if (resp.changesTokenExpired) return ChangeSet(emptySet(), null, true)
                for (c in resp.changes) {
                    val r = (c as? UpsertionChange)?.record ?: continue
                    val (start, end) = when (r) {
                        is SleepSessionRecord -> r.startTime to r.endTime
                        is ExerciseSessionRecord -> r.startTime to r.endTime
                        is StepsRecord -> r.startTime to r.endTime
                        is HeartRateRecord -> r.startTime to r.endTime
                        is Vo2MaxRecord -> r.time to r.time
                        else -> continue
                    }
                    dates += start.atZone(zone).toLocalDate()
                    dates += end.atZone(zone).toLocalDate()
                }
                current = resp.nextChangesToken
                if (!resp.hasMore) return ChangeSet(dates, current, false)
            } while (++pages < 500)
        } catch (_: IllegalArgumentException) { // invalid or unknown token
            return ChangeSet(emptySet(), null, true)
        } catch (_: IllegalStateException) {
            return ChangeSet(emptySet(), null, true)
        }
        return ChangeSet(dates, current, false)
    }

    override suspend fun lastZeppRecordAt(): Instant? {
        val now = Instant.now()
        return Perf.timed("latest HeartRateRecord days=30", { if (it == null) 0 else 1 }) {
            reaching(now.minus(Duration.ofDays(30))) { from ->
                client.readRecords(
                    ReadRecordsRequest(
                        HeartRateRecord::class, TimeRangeFilter.between(from, now), zepp,
                        ascendingOrder = false, pageSize = 1,
                    )
                ).records.firstOrNull()
            }
        }?.let { r ->
            r.samples.maxOfOrNull { it.time } ?: r.endTime
        }
    }

    /** The start of the earliest sleep session on this phone, from a ~10 year scan; cheap (one record, oldest first). */
    override suspend fun earliestRecordAt(): Instant? {
        val now = Instant.now()
        return Perf.timed("earliest SleepSessionRecord", { if (it == null) 0 else 1 }) {
            client.readRecords(
                ReadRecordsRequest(
                    SleepSessionRecord::class, TimeRangeFilter.between(now.minus(Duration.ofDays(3650)), now), anyApp,
                    ascendingOrder = true, pageSize = 1,
                )
            ).records.firstOrNull()
        }?.startTime
    }

    @OptIn(ExperimentalMindfulnessSessionApi::class)
    override suspend fun writeSession(s: ActivitySession) {
        if (s.activity == Activity.EVERYDAY || s.source != Source.ELIO) return // derived or another app's: never written
        val end = s.end ?: return
        val stop = if (end > s.start) end else s.start.plusSeconds(60)
        val meta = Metadata.manualEntry(clientRecordId = HcMappers.sessionClientId(s.id))
        if (s.activity == Activity.MEDITATION) {
            val available = mindfulnessAvailable()
            val target = HcMappers.meditationTarget(available, available && granted(MINDFULNESS_WRITE))
            // a refused insert writes nothing, so falling through to the exercise below never doubles the session
            if (target == HcMappers.MeditationTarget.MINDFULNESS && bestEffort(false) {
                    client.insertRecords(listOf(
                        MindfulnessSessionRecord(
                            startTime = s.start, startZoneOffset = null, endTime = stop, endZoneOffset = null,
                            metadata = meta,
                            mindfulnessSessionType = MindfulnessSessionRecord.MINDFULNESS_SESSION_TYPE_MEDITATION,
                            title = HcMappers.titleOf(s.activity),
                        )
                    )); true
                }) return
        }
        client.insertRecords(listOf(
            ExerciseSessionRecord(
                startTime = s.start, startZoneOffset = null, endTime = stop, endZoneOffset = null,
                metadata = meta,
                exerciseType = HcMappers.exerciseTypeOf(s.activity),
                title = HcMappers.titleOf(s.activity),
            )
        ))
    }

    /** The strap's HR for session [sessionId] as one record spanning its samples (sorted, one per instant). Needs the optional write permission. */
    override suspend fun writeHeartRate(sessionId: String, samples: List<HrSample>) {
        val sorted = samples.sortedBy { it.at }.distinctBy { it.at }
        if (sorted.isEmpty()) return
        val start = sorted.first().at
        val last = sorted.last().at
        val stop = if (last > start) last else start.plusSeconds(1)
        client.insertRecords(listOf(
            HeartRateRecord(
                startTime = start, startZoneOffset = null, endTime = stop, endZoneOffset = null,
                samples = sorted.map { HeartRateRecord.Sample(it.at, it.bpm.coerceIn(1, 300).toLong()) },
                metadata = Metadata.activelyRecorded(
                    device = Device(type = Device.TYPE_CHEST_STRAP), clientRecordId = HcMappers.hrClientId(sessionId),
                ),
            )
        ))
    }

    @OptIn(ExperimentalMindfulnessSessionApi::class)
    override suspend fun deleteSession(id: String) {
        if (mindfulnessAvailable()) bestEffort(Unit) {
            client.deleteRecords(
                MindfulnessSessionRecord::class,
                recordIdsList = emptyList(),
                clientRecordIdsList = listOf(HcMappers.sessionClientId(id)),
            )
        }
        try {
            client.deleteRecords(
                ExerciseSessionRecord::class,
                recordIdsList = emptyList(),
                clientRecordIdsList = listOf(HcMappers.sessionClientId(id)),
            )
        } finally {
            // best effort and separate: the strap HR may never have been written (optional permission)
            try {
                client.deleteRecords(
                    HeartRateRecord::class,
                    recordIdsList = emptyList(),
                    clientRecordIdsList = listOf(HcMappers.hrClientId(id)),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Diag.failed("strap HR delete", e)
            }
        }
    }

    override suspend fun writeCaffeine(d: CaffeineDose) {
        client.insertRecords(listOf(
            NutritionRecord(
                startTime = d.at, startZoneOffset = null, endTime = d.at.plusSeconds(60), endZoneOffset = null,
                metadata = Metadata.manualEntry(clientRecordId = HcMappers.caffeineClientId(d.at)),
                caffeine = Mass.milligrams(d.mg),
            )
        ))
    }

    override suspend fun deleteCaffeine(d: CaffeineDose) {
        client.deleteRecords(
            NutritionRecord::class,
            recordIdsList = emptyList(),
            clientRecordIdsList = listOf(HcMappers.caffeineClientId(d.at)),
        )
    }

    override suspend fun writeWater(e: WaterEntry) {
        client.insertRecords(listOf(
            HydrationRecord(
                startTime = e.at, startZoneOffset = null, endTime = e.at.plusSeconds(60), endZoneOffset = null,
                volume = Volume.milliliters(e.ml.toDouble()),
                metadata = Metadata.manualEntry(clientRecordId = HcMappers.waterClientId(e)),
            )
        ))
    }

    override suspend fun deleteWater(e: WaterEntry) {
        client.deleteRecords(
            HydrationRecord::class,
            recordIdsList = emptyList(),
            clientRecordIdsList = listOf(HcMappers.waterClientId(e)),
        )
    }

    companion object {
        private val CHANGE_TYPES: Set<KClass<out Record>> = setOf(
            SleepSessionRecord::class, ExerciseSessionRecord::class, StepsRecord::class,
            HeartRateRecord::class, Vo2MaxRecord::class,
        )

        /** How far back Health Connect lets an app read, from when it was first allowed in, without the history permission. */
        private const val DEFAULT_HISTORY_DAYS = 30L

        private fun permissionOf(r: OptionalRead): String = when (r) {
            OptionalRead.EXERCISE -> HealthPermission.getReadPermission(ExerciseSessionRecord::class)
            OptionalRead.STEPS -> HealthPermission.getReadPermission(StepsRecord::class)
            OptionalRead.VO2_MAX -> HealthPermission.getReadPermission(Vo2MaxRecord::class)
            OptionalRead.HRV -> HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class)
            OptionalRead.RESTING_HEART_RATE -> HealthPermission.getReadPermission(RestingHeartRateRecord::class)
            OptionalRead.BREATHING_RATE -> HealthPermission.getReadPermission(RespiratoryRateRecord::class)
            OptionalRead.BLOOD_OXYGEN -> HealthPermission.getReadPermission(OxygenSaturationRecord::class)
            OptionalRead.OLDER_HISTORY -> HISTORY
        }

        @OptIn(ExperimentalMindfulnessSessionApi::class)
        val MINDFULNESS_WRITE: String = HealthPermission.getWritePermission(MindfulnessSessionRecord::class)

        @OptIn(ExperimentalMindfulnessSessionApi::class)
        val MINDFULNESS_READ: String = HealthPermission.getReadPermission(MindfulnessSessionRecord::class)
        const val HISTORY: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

        /** Asked for but not needed to run: refusing one leaves out only what it covers. */
        val OPTIONAL: Set<String> = OptionalRead.entries.map(::permissionOf).toSet() + setOf(
            MINDFULNESS_WRITE, MINDFULNESS_READ,
            HealthPermission.getReadPermission(WeightRecord::class),
            HealthPermission.getWritePermission(ExerciseSessionRecord::class),
            HealthPermission.getWritePermission(NutritionRecord::class),
            HealthPermission.getReadPermission(HeightRecord::class),
            HealthPermission.getWritePermission(HydrationRecord::class),
            HealthPermission.getWritePermission(HeartRateRecord::class),
            HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND,
        )

        /** What Elio cannot work without: the day line, the budget and the bedtime all start from these two. */
        val REQUIRED: Set<String> = setOf(
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
        )
        val PERMISSIONS: Set<String> = REQUIRED + OPTIONAL
        private val MINDFULNESS: Set<String> = setOf(MINDFULNESS_WRITE, MINDFULNESS_READ)

        /** [OPTIONAL], without the mindfulness permissions on a Health Connect that cannot grant them. */
        fun optionalFor(mindfulnessAvailable: Boolean, backgroundAvailable: Boolean = true): Set<String> =
            (if (mindfulnessAvailable) OPTIONAL else OPTIONAL - MINDFULNESS)
                .let { if (backgroundAvailable) it else it - BACKGROUND }

        /** What to ask Health Connect for: [PERMISSIONS], minus the ones this provider does not know. */
        fun permissionsFor(mindfulnessAvailable: Boolean, backgroundAvailable: Boolean = true): Set<String> =
            REQUIRED + optionalFor(mindfulnessAvailable, backgroundAvailable)

        const val BACKGROUND: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

        /** Whether this Health Connect can grant reading in the background; false when it is missing or cannot say. */
        fun backgroundSupported(context: Context): Boolean = try {
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE &&
                HealthConnectClient.getOrCreate(context).features.getFeatureStatus(
                    HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND,
                ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        } catch (_: Exception) { false }

        @OptIn(ExperimentalMindfulnessSessionApi::class)
        private fun mindfulnessOn(client: HealthConnectClient): Boolean =
            client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_MINDFULNESS_SESSION) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

        /** Whether this phone's Health Connect supports mindfulness sessions; false when it is missing or cannot say. */
        fun mindfulnessSupported(context: Context): Boolean = try {
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE &&
                mindfulnessOn(HealthConnectClient.getOrCreate(context))
        } catch (_: Exception) { false }
    }
}
