package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Serializable private data class ProfileDto(
    val age: Int, val male: Boolean, val weightKg: Double, val caffeineHalfLifeH: Double,
    val windDownReminder: Boolean, val theme: String, val targetWake: String? = null,
    val heightCm: Double? = null, val waistCm: Double? = null, val nudgesOff: List<String> = emptyList(),
    val waterGoalMl: Int? = null, val caffeineThresholdMg: Int = CaffeineEngine.DEFAULT_THRESHOLD_MG.toInt(),
    val windDownLeadMin: Int = WindDownCue.DEFAULT_LEAD_MIN, val windDownAction: String? = null,
)

@Serializable private data class DoseDto(val at: Long, val mg: Double)

@Serializable private data class WaterDto(val at: Long, val ml: Int)

@Serializable private data class CheckInDto(val at: Long, val rating: Int)

@Serializable private data class SessionDto(
    val id: String, val activity: String, val start: Long, val end: Long? = null, val source: String, val pts: Int = 0,
    val strapHr: Boolean? = null,
)

@Serializable private data class NightDto(
    val date: String, val hrvMs: Double? = null, val rhrBpm: Double? = null, val respRate: Double? = null,
    val spo2: Double? = null, val asleepMin: Int? = null,
)

@Serializable private data class NightCacheDto(val from: String, val to: String, val nights: List<NightDto> = emptyList())

@Serializable private data class StoreDto(
    val profile: ProfileDto? = null,
    val doses: List<DoseDto> = emptyList(),
    val checkIns: List<CheckInDto> = emptyList(),
    val water: List<WaterDto> = emptyList(),
    val sessions: List<SessionDto> = emptyList(),
    val dailyPts: Map<String, Int> = emptyMap(),
    val activityOverrides: Map<String, String> = emptyMap(),
    /** Old type-only keys, all learned from Zepp; read as Zepp's and dropped from here as they are rewritten. */
    val learnedActivities: Map<Int, String> = emptyMap(),
    /** Learned activities by [HcMappers.learnKey] (app package and raw type). */
    val learnedByOrigin: Map<String, String> = emptyMap(),
    /** Earliest day the baseline sync has read; absent in older files, meaning nothing synced. */
    val pastSyncedFrom: String? = null,
    /** Final night signals and the range they cover; absent in older files, meaning none read. */
    val nightCache: NightCacheDto? = null,
)

/** Single-file JSON store: lazy in-memory cache, atomic temp-file + rename writes. */
class JsonStore(private val file: File) : Store {
    private val json = Json { ignoreUnknownKeys = true }
    private var cache: StoreDto? = null
    private var recovery: String? = null

    private fun data(): StoreDto = cache ?: load().also { cache = it }

    private fun load(): StoreDto = try {
        if (file.exists()) json.decodeFromString(StoreDto.serializer(), file.readText()) else StoreDto()
    } catch (e: Exception) {
        // keep the unreadable file so a later write does not destroy it
        val aside = File(file.absoluteFile.parentFile, file.name + ".corrupt")
        val kept = try {
            file.renameTo(aside) || run { Files.move(file.toPath(), aside.toPath(), StandardCopyOption.REPLACE_EXISTING); true }
        } catch (_: Exception) { false }
        recovery = if (kept) "Saved data was unreadable, so Elio started fresh. The old copy is kept." else
            "Saved data was unreadable, so Elio started fresh."
        StoreDto()
    }

    @Synchronized override fun takeRecoveryNote(): String? {
        data()
        return recovery.also { recovery = null }
    }

    private fun update(f: (StoreDto) -> StoreDto) {
        val next = f(data())
        file.absoluteFile.parentFile?.mkdirs()
        val tmp = File(file.absoluteFile.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(StoreDto.serializer(), next))
        if (!tmp.renameTo(file)) {
            Files.move(
                tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
            )
        }
        cache = next
    }

    @Synchronized override fun profile(): Profile? = data().profile?.let {
        Profile(
            it.age, it.male, it.weightKg, it.caffeineHalfLifeH, it.windDownReminder,
            runCatching { ThemePref.valueOf(it.theme) }.getOrDefault(ThemePref.SYSTEM),
            it.targetWake?.let { t -> runCatching { LocalTime.parse(t) }.getOrNull() },
            it.heightCm, it.waistCm, it.nudgesOff.toSet(), it.waterGoalMl, it.caffeineThresholdMg,
            it.windDownLeadMin, it.windDownAction,
            // this file is from before Room, so whoever has one started on the original values
            drinks = ORIGINAL_DRINKS, defaults = Defaults.ORIGINAL,
        )
    }

    @Synchronized override fun saveProfile(p: Profile) = update {
        it.copy(profile = ProfileDto(p.age, p.male, p.weightKg, p.caffeineHalfLifeH, p.windDownReminder, p.theme.name,
            p.targetWake?.format(DateTimeFormatter.ofPattern("HH:mm")),
            p.heightCm, p.waistCm, p.nudgesOff.sorted(), p.waterGoalMl, p.caffeineThresholdMg, p.windDownLeadMin, p.windDownAction))
    }

    @Synchronized override fun doses(from: Instant): List<CaffeineDose> =
        data().doses.filter { it.at >= from.toEpochMilli() }.map { CaffeineDose(Instant.ofEpochMilli(it.at), it.mg) }

    @Synchronized override fun addDose(d: CaffeineDose) = update {
        it.copy(doses = it.doses + DoseDto(d.at.toEpochMilli(), d.mg))
    }

    @Synchronized override fun removeDose(d: CaffeineDose) = update {
        val i = it.doses.indexOfFirst { x -> x.at == d.at.toEpochMilli() && x.mg == d.mg }
        if (i < 0) it else it.copy(doses = it.doses.filterIndexed { j, _ -> j != i })
    }

    @Synchronized override fun water(from: Instant): List<WaterEntry> =
        data().water.filter { it.at >= from.toEpochMilli() }.sortedBy { it.at }.map { WaterEntry(Instant.ofEpochMilli(it.at), it.ml) }

    @Synchronized override fun addWater(e: WaterEntry) = update {
        it.copy(water = it.water + WaterDto(e.at.toEpochMilli(), e.ml))
    }

    @Synchronized override fun removeWater(e: WaterEntry) = update {
        val i = it.water.indexOfFirst { x -> x.at == e.at.toEpochMilli() && x.ml == e.ml }
        if (i < 0) it else it.copy(water = it.water.filterIndexed { j, _ -> j != i })
    }

    @Synchronized override fun checkIns(from: Instant): List<EnergyCheckIn> =
        data().checkIns.filter { it.at >= from.toEpochMilli() }.map { EnergyCheckIn(Instant.ofEpochMilli(it.at), it.rating) }

    @Synchronized override fun addCheckIn(c: EnergyCheckIn) = update {
        it.copy(checkIns = it.checkIns + CheckInDto(c.at.toEpochMilli(), c.rating))
    }

    @Synchronized override fun replaceCheckIn(c: EnergyCheckIn, replaceFrom: Instant) = update {
        val from = replaceFrom.toEpochMilli()
        it.copy(checkIns = it.checkIns.filter { d -> d.at < from } + CheckInDto(c.at.toEpochMilli(), c.rating))
    }

    @Synchronized override fun sessions(from: Instant): List<ActivitySession> =
        data().sessions.filter { it.start >= from.toEpochMilli() }.mapNotNull {
            runCatching {
                ActivitySession(
                    it.id, Activity.valueOf(it.activity), Instant.ofEpochMilli(it.start),
                    it.end?.let(Instant::ofEpochMilli), Source.valueOf(it.source), it.pts,
                    strapHr = it.strapHr,
                )
            }.getOrNull()
        }

    @Synchronized override fun upsertSession(s: ActivitySession) = update {
        val dto = SessionDto(s.id, s.activity.name, s.start.toEpochMilli(), s.end?.toEpochMilli(), s.source.name, s.pts, s.strapHr)
        val i = it.sessions.indexOfFirst { x -> x.id == s.id }
        it.copy(sessions = if (i >= 0) it.sessions.toMutableList().also { l -> l[i] = dto } else it.sessions + dto)
    }

    @Synchronized override fun deleteSession(id: String) = update {
        it.copy(sessions = it.sessions.filter { s -> s.id != id })
    }

    /** A key that is not a date (a hand-edited or damaged file) is skipped rather than failing every screen. */
    @Synchronized override fun dailyPts(): Map<LocalDate, Int> =
        data().dailyPts.mapNotNull { (k, v) -> runCatching { LocalDate.parse(k) }.getOrNull()?.let { it to v } }.toMap()

    @Synchronized override fun saveDailyPts(date: LocalDate, pts: Int) = update {
        it.copy(dailyPts = it.dailyPts + (date.toString() to pts))
    }

    /** One file write for a whole backfill instead of one per day. */
    @Synchronized override fun saveDailyPts(all: Map<LocalDate, Int>) {
        if (all.isEmpty()) return
        update { it.copy(dailyPts = it.dailyPts + all.mapKeys { e -> e.key.toString() }) }
    }

    @Synchronized override fun pastSyncedFrom(): LocalDate? =
        data().pastSyncedFrom?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    @Synchronized override fun savePastSyncedFrom(d: LocalDate) = update { it.copy(pastSyncedFrom = d.toString()) }

    @Synchronized override fun nightCache(): NightCache? = data().nightCache?.let { c ->
        runCatching {
            NightCache(LocalDate.parse(c.from), LocalDate.parse(c.to), c.nights.map {
                NightSignals(LocalDate.parse(it.date), it.hrvMs, it.rhrBpm, it.respRate, it.spo2, it.asleepMin)
            })
        }.getOrNull()
    }

    @Synchronized override fun saveNightCache(c: NightCache) = update {
        it.copy(nightCache = NightCacheDto(c.from.toString(), c.to.toString(), c.nights.map { n ->
            NightDto(n.date.toString(), n.hrvMs, n.rhrBpm, n.respRate, n.spo2, n.asleepMin)
        }))
    }

    @Synchronized override fun activityOverrides(): Map<String, Activity> =
        data().activityOverrides.mapNotNull { (k, v) -> runCatching { k to Activity.valueOf(v) }.getOrNull() }.toMap()

    @Synchronized override fun saveActivityOverride(sessionId: String, a: Activity) = update {
        it.copy(activityOverrides = it.activityOverrides + (sessionId to a.name))
    }

    @Synchronized override fun learnedActivities(): Map<String, Activity> {
        val d = data()
        val old = d.learnedActivities.mapKeys { HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, it.key) }
        return (old + d.learnedByOrigin).mapNotNull { (k, v) -> runCatching { k to Activity.valueOf(v) }.getOrNull() }.toMap()
    }

    @Synchronized override fun saveLearnedActivity(key: String, a: Activity?) = update {
        // a Zepp key also clears its old type-only entry, so forgetting it sticks
        val zeppPrefix = HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 0).removeSuffix("0")
        val oldType = key.takeIf { k -> k.startsWith(zeppPrefix) }?.removePrefix(zeppPrefix)?.toIntOrNull()
        it.copy(
            learnedActivities = if (oldType == null) it.learnedActivities else it.learnedActivities - oldType,
            learnedByOrigin = if (a == null) it.learnedByOrigin - key else it.learnedByOrigin + (key to a.name),
        )
    }
}
