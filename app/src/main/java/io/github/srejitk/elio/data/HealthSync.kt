package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import java.time.*

sealed interface SyncOutcome {
    data object Full : SyncOutcome
    data class Incremental(val days: Int) : SyncOutcome
    data object Skipped : SyncOutcome
}

/**
 * Keeps the store's past days current from Health Connect. With a stored changes token only the changed days are
 * read again; with none, or an expired one, the whole window is. The stored token advances only after every read
 * and write succeeded, so a failed sync is simply retried from the old token.
 *
 * Refusing an optional permission ([OptionalRead]) only leaves that data out. When what is allowed changes, the token
 * no longer matches it, so the window is read again; data that has just been allowed is filled in for the past too.
 */
class HealthSync(private val health: HealthSource, private val store: Store, private val repo: DayRepository) {

    suspend fun sync(today: LocalDate, zone: ZoneId): SyncOutcome {
        val profile = store.profile() ?: return SyncOutcome.Skipped
        if (!health.available() || !health.hasAllPermissions()) return SyncOutcome.Skipped
        // night-derived, same formula as DayRepository.pastDaysStored and DayModelFactory, so stored pts match live scoring
        val hr = LoadEngine.hrParams(
            store.nightCache()?.nights.orEmpty().sortedBy { it.date.toEpochDay() }.mapNotNull { it.rhrBpm },
            null, profile.age, profile.male,
        )
        val allowed = health.allowedReads()
        // a token from before this was kept came from a sync that needed every permission
        val before = store.syncedReads() ?: OptionalRead.entries.toSet()
        val gained = allowed - before
        val windowFrom = today.minusDays(DayRepository.BASELINE_DAYS.toLong())
        val old = store.syncToken()?.takeIf { allowed == before }
        val changes = old?.let { health.changedDates(it, zone) }?.takeIf { !it.tokenExpired }
        if (changes == null) {
            // taken before the reads, so anything that changes while they run shows up in the next sync
            val fresh = health.changeToken()
            val days = repo.pastDays(windowFrom, today, hr)
            store.savePastDays(days.values)
            repo.backfill(today, days, force = if (gained.isEmpty()) emptySet() else days.keys)
            if (gained.any { it in OptionalRead.NIGHTLY }) repo.fillNights()
            // the history import went past these days without the new data: let it be run again from the start
            if (gained.isNotEmpty() && store.historyBackfillResumePoint() != null) store.saveHistoryBackfillResumePoint(windowFrom)
            store.saveSyncedReads(allowed)
            store.saveSyncToken(fresh)
            return SyncOutcome.Full
        }
        // around a zone change a record's date can be one off on the current clock: read the days beside it too
        val zones = repo.zones()
        val touched = changes.dates.flatMap { if (zones.changedNear(it, zone)) listOf(it.minusDays(1), it, it.plusDays(1)) else listOf(it) }.toSet()
        val dates = touched.filter { !it.isBefore(windowFrom) && !it.isAfter(today) }.sortedBy { it.toEpochDay() }
        val days = mutableMapOf<LocalDate, PastDay>()
        for (d in dates) days += repo.pastDays(d, d, hr)
        if (days.isNotEmpty()) {
            store.savePastDays(days.values)
            repo.backfill(today, days, force = days.keys)
        }
        if (changes.nextToken != null) store.saveSyncToken(changes.nextToken)
        return SyncOutcome.Incremental(days.size)
    }
}
