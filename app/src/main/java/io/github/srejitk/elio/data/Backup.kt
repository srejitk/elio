package io.github.srejitk.elio.data

import io.github.srejitk.elio.data.db.ActivityOverrideRow
import io.github.srejitk.elio.data.db.CheckInRow
import io.github.srejitk.elio.data.db.DoseRow
import io.github.srejitk.elio.data.db.ElioDao
import io.github.srejitk.elio.data.db.LearnedOriginRow
import io.github.srejitk.elio.data.db.MissedNightRow
import io.github.srejitk.elio.data.db.MomentLabelRow
import io.github.srejitk.elio.data.db.ProfileRow
import io.github.srejitk.elio.data.db.SessionRow
import io.github.srejitk.elio.data.db.SyncStateRow
import io.github.srejitk.elio.data.db.WaterRow
import io.github.srejitk.elio.engine.Source
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate

/**
 * Everything only Elio holds: the profile, coffee, water, check-ins, sessions, activity choices, missed nights and past plans.
 * Day and night caches, past sessions and sync state are left out: they re-read from Health Connect.
 * The habit log is in, though it shares the sync state's table.
 */
@Serializable
data class BackupFile(
    val app: String = APP,
    val format: Int = FORMAT,
    val exportedAtMs: Long,
    /** The profile row's own JSON, so settings added later travel without a new format. */
    val profile: String? = null,
    val doses: List<Dose> = emptyList(),
    val water: List<Water> = emptyList(),
    val checkIns: List<CheckIn> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val overrides: Map<String, String> = emptyMap(),
    val learned: Map<String, String> = emptyMap(),
    /** Habit names by date; an empty list is a day with none. Absent in backups made before habits. */
    val habits: Map<String, List<String>> = emptyMap(),
    val missedNights: List<Missed> = emptyList(),
    /** Absent in backups made before the evening review. */
    val momentLabels: List<MomentLabel> = emptyList(),
    /** Absent in backups made before plans were kept. */
    val plans: List<Plan> = emptyList(),
) {
    @Serializable data class Dose(val at: Long, val mg: Double)

    @Serializable data class Water(val at: Long, val ml: Int)

    @Serializable data class CheckIn(val at: Long, val rating: Int)

    @Serializable data class Session(
        val id: String, val activity: String, val start: Long, val end: Long, val source: String, val pts: Double,
        val hcType: Int? = null, val origin: String? = null, val activeSec: Long? = null, val strapHr: Int? = null,
    )

    @Serializable data class Missed(val date: String, val asleepMin: Int, val confirmed: Boolean)

    @Serializable data class MomentLabel(val startMs: Long, val endMs: Long, val kind: String, val label: String)

    @Serializable data class Plan(val date: String, val bedMs: Long, val budgetPts: Int)

    companion object {
        const val APP = "elio"

        /** The app's earlier name, and the source its own sessions carry: backups made then still import. */
        const val EARLIER_APP = "helio"
        const val EARLIER_SOURCE = "HELIO"
        const val FORMAT = 1
    }
}

/** What an import added; things already on the phone are counted as [skipped], never changed. */
data class BackupResult(
    val doses: Int, val water: Int, val checkIns: Int, val sessions: Int, val other: Int, val skipped: Int, val profile: Boolean,
) {
    /** "Restored 30 sessions, 12 drinks and 4 water entries. 3 were already here." */
    val summary: String get() {
        val parts = listOfNotNull(
            plural(sessions, "session").takeIf { sessions > 0 },
            plural(doses, "drink").takeIf { doses > 0 },
            plural(water, "water entry", "water entries").takeIf { water > 0 },
            plural(checkIns, "check-in").takeIf { checkIns > 0 },
        )
        val head = when {
            parts.isEmpty() -> if (profile) "Restored your settings." else "Nothing new to restore."
            else -> "Restored " + parts.dropLast(1).joinToString(", ").let { if (it.isEmpty()) parts.last() else "$it and ${parts.last()}" } +
                (if (profile) ", and your settings." else ".")
        }
        return if (skipped > 0) "$head $skipped ${if (skipped == 1) "was" else "were"} already here." else head
    }

    private fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"
}

/** The file could not be read as an Elio backup; [message] says so in plain words. */
class BackupException(message: String) : Exception(message)

object Backup {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private const val NOT_A_BACKUP = "That file isn't an Elio backup."

    fun export(dao: ElioDao, nowMs: Long): String = json.encodeToString(
        BackupFile.serializer(),
        BackupFile(
            exportedAtMs = nowMs,
            profile = dao.profile()?.json,
            doses = dao.dosesSince(Long.MIN_VALUE).map { BackupFile.Dose(it.at, it.mg) },
            water = dao.waterSince(Long.MIN_VALUE).map { BackupFile.Water(it.at, it.ml) },
            checkIns = dao.checkInsSince(Long.MIN_VALUE).map { BackupFile.CheckIn(it.at, it.rating) },
            sessions = dao.sessions().map {
                BackupFile.Session(it.id, it.activity, it.start, it.end, it.source, it.pts, it.hcType, it.origin, it.activeSec, it.strapHr)
            },
            overrides = dao.overrides().associate { it.sessionId to it.activity },
            learned = dao.learnedOrigins().associate { it.key to it.activity },
            habits = HabitRows.parse(dao.syncValue(HabitRows.KEY)).associate { d -> d.date.toString() to d.habits.map { it.name } },
            missedNights = dao.missedNightsFrom("").map { BackupFile.Missed(it.date, it.asleepMin, it.confirmed) },
            momentLabels = dao.momentLabelsFrom(Long.MIN_VALUE).map { BackupFile.MomentLabel(it.startMs, it.endMs, it.kind, it.label) },
            plans = RoomStore.parsePlans(dao.syncValue(RoomStore.PLANS)).map { BackupFile.Plan(it.date.toString(), it.bed.toEpochMilli(), it.budgetPts) },
        ),
    )

    /**
     * The entries of [file] the phone does not hold yet. Two glasses at the same minute are two glasses, so this counts:
     * each matching record already [here] accounts for one copy in the file, and only the rest are new.
     */
    internal fun <T, K> notYetHere(file: List<T>, here: List<K>, key: (T) -> K): List<T> {
        val left = here.groupingBy { it }.eachCount().toMutableMap()
        return file.filter { e ->
            val k = key(e)
            val n = left[k] ?: 0
            if (n > 0) { left[k] = n - 1; false } else true
        }
    }

    fun parse(text: String): BackupFile {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            throw BackupException(NOT_A_BACKUP)
        } catch (e: IllegalArgumentException) {
            throw BackupException(NOT_A_BACKUP)
        }
        if (file.app != BackupFile.APP && file.app != BackupFile.EARLIER_APP) throw BackupException(NOT_A_BACKUP)
        if (file.format > BackupFile.FORMAT) throw BackupException("This backup is from a newer Elio. Update the app, then import it.")
        return file
    }

    private fun sourceName(source: String) = if (source == BackupFile.EARLIER_SOURCE) Source.ELIO.name else source

    /**
     * Adds what the phone does not have yet and never deletes. A record already here (same time and amount, the same
     * session id, the same date) stays as it is, so importing twice changes nothing. The profile is the one exception:
     * the backup's settings replace the ones first run just made. Run inside a transaction.
     */
    fun merge(dao: ElioDao, file: BackupFile): BackupResult {
        var skipped = 0
        val doses = notYetHere(file.doses, dao.dosesSince(Long.MIN_VALUE).map { it.at to it.mg }) { it.at to it.mg }
        skipped += file.doses.size - doses.size
        dao.putDoses(doses.map { DoseRow(it.at, it.mg) })

        val water = notYetHere(file.water, dao.waterSince(Long.MIN_VALUE).map { it.at to it.ml }) { it.at to it.ml }
        skipped += file.water.size - water.size
        water.forEach { dao.putWater(WaterRow(it.at, it.ml)) }

        val checkIns = notYetHere(file.checkIns, dao.checkInsSince(Long.MIN_VALUE).map { it.at to it.rating }) { it.at to it.rating }
        skipped += file.checkIns.size - checkIns.size
        dao.putCheckIns(checkIns.map { CheckInRow(it.at, it.rating) })

        val haveSessions = dao.sessions().map { it.id }.toMutableSet()
        val sessions = file.sessions.filter { haveSessions.add(it.id) }
        skipped += file.sessions.size - sessions.size
        dao.putSessions(sessions.map { SessionRow(it.id, it.activity, it.start, it.end, sourceName(it.source), it.pts, it.hcType, it.origin, it.activeSec, it.strapHr) })

        var other = 0
        val haveOverrides = dao.overrides().map { it.sessionId }.toSet()
        file.overrides.filterKeys { it !in haveOverrides }.also { other += it.size; skipped += file.overrides.size - it.size }
            .let { dao.putOverrides(it.map { (k, v) -> ActivityOverrideRow(k, v) }) }
        val haveLearned = dao.learnedOrigins().map { it.key }.toSet()
        file.learned.filterKeys { it !in haveLearned }.also { other += it.size; skipped += file.learned.size - it.size }
            .let { dao.putLearnedOrigins(it.map { (k, v) -> LearnedOriginRow(k, v) }) }
        val hereHabits = HabitRows.parse(dao.syncValue(HabitRows.KEY))
        val haveHabits = hereHabits.map { it.date }.toSet()
        val habits = file.habits.mapNotNull { (date, names) -> HabitRows.day(date, names) }.filter { it.date !in haveHabits }
        other += habits.size; skipped += file.habits.size - habits.size
        if (habits.isNotEmpty()) dao.putSyncState(SyncStateRow(HabitRows.KEY, HabitRows.text((hereHabits + habits).sortedBy { it.date })))

        val haveMissed = dao.missedNightsFrom("").map { it.date }.toSet()
        file.missedNights.filter { it.date !in haveMissed }.also { other += it.size; skipped += file.missedNights.size - it.size }
            .forEach { dao.putMissedNight(MissedNightRow(it.date, it.asleepMin, it.confirmed)) }

        val haveLabels = dao.momentLabelsFrom(Long.MIN_VALUE).map { it.startMs }.toSet()
        file.momentLabels.filter { it.startMs !in haveLabels }.also { other += it.size; skipped += file.momentLabels.size - it.size }
            .forEach { dao.putMomentLabel(MomentLabelRow(it.startMs, it.endMs, it.kind, it.label)) }

        val herePlans = RoomStore.parsePlans(dao.syncValue(RoomStore.PLANS))
        val havePlans = herePlans.map { it.date }.toSet()
        val plans = file.plans.mapNotNull { p -> runCatching { PlannedDay(LocalDate.parse(p.date), Instant.ofEpochMilli(p.bedMs), p.budgetPts) }.getOrNull() }
            .filter { it.date !in havePlans }.distinctBy { it.date }
        other += plans.size; skipped += file.plans.size - plans.size
        if (plans.isNotEmpty()) dao.putSyncState(SyncStateRow(RoomStore.PLANS, RoomStore.planText((herePlans + plans).sortedBy { it.date })))

        // only a profile this version can read replaces the current one; anything else would send the app back to first run
        val readable = file.profile?.takeIf { runCatching { json.decodeFromString(ProfileJson.serializer(), it) }.isSuccess }
        readable?.let { dao.putProfile(ProfileRow(json = it)) }
        val profile = readable != null
        return BackupResult(doses.size, water.size, checkIns.size, sessions.size, other, skipped, profile)
    }
}
