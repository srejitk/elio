package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.HrParams
import io.github.srejitk.elio.engine.LoadEngine
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

sealed interface HistoryBackfillResult {
    /** [earliest] is the oldest date now covered (null when there was nothing to import); [daysImported] counts chunks that read cleanly. */
    data class Done(val earliest: LocalDate?, val daysImported: Int, val chunksSkipped: Int = 0) : HistoryBackfillResult
    data object NoProfile : HistoryBackfillResult
    data object Unavailable : HistoryBackfillResult
}

/**
 * One-time import of everything Zepp has ever written to Health Connect, from just before the normal rolling sync's
 * window back to the earliest record Health Connect holds. Walks backward in 30-day chunks, saving a resume marker
 * after each one so an interrupted run only redoes the chunk in progress next time.
 */
class HistoryBackfill(
    private val health: HealthSource, private val store: Store, private val repo: DayRepository, private val clock: Clock,
) {
    suspend fun run(progress: (LocalDate) -> Unit = {}): HistoryBackfillResult {
        if (!health.available() || !health.hasAllPermissions() || OptionalRead.OLDER_HISTORY !in health.allowedReads())
            return HistoryBackfillResult.Unavailable
        val profile = store.profile() ?: return HistoryBackfillResult.NoProfile
        val zone = clock.zone
        val today = LocalDate.now(clock)
        val end = today.minusDays(DayRepository.BASELINE_DAYS.toLong() + 1)
        val earliest = health.earliestRecordAt()?.atZone(zone)?.toLocalDate() ?: return HistoryBackfillResult.Done(null, 0)
        if (earliest.isAfter(end)) return HistoryBackfillResult.Done(earliest, 0)
        val hr = LoadEngine.hrParams(
            store.nightCache()?.nights.orEmpty().sortedBy { it.date.toEpochDay() }.mapNotNull { it.rhrBpm },
            null, profile.age, profile.male,
        )
        var chunkTo = store.historyBackfillResumePoint()?.minusDays(1) ?: end
        var daysImported = 0
        var chunksSkipped = 0
        var chunks = 0
        while (!chunkTo.isBefore(earliest) && chunks < MAX_CHUNKS) {
            chunks++
            val chunkFrom = maxOf(chunkTo.minusDays(CHUNK_DAYS - 1), earliest)
            try {
                importChunk(chunkFrom, chunkTo, zone, hr)
                daysImported += chunkTo.toEpochDay().toInt() - chunkFrom.toEpochDay().toInt() + 1
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                chunksSkipped++
            }
            store.saveHistoryBackfillResumePoint(chunkFrom)
            progress(chunkFrom)
            chunkTo = chunkFrom.minusDays(1)
        }
        return HistoryBackfillResult.Done(earliest, daysImported, chunksSkipped)
    }

    private suspend fun importChunk(from: LocalDate, to: LocalDate, zone: ZoneId, hr: HrParams) {
        val sleepFrom = from.minusDays(1).atStartOfDay(zone).toInstant()
        val sleepTo = to.plusDays(1).atStartOfDay(zone).toInstant()
        val sleepRecords = repo.sleep(sleepFrom, sleepTo)
        val days = repo.pastDays(from, to, hr, sleepRecords)
        store.savePastDays(days.values)
        val nights = health.nights(from, to, zone, sleepRecords)
        store.saveHistoricalNights(nights)
    }

    companion object {
        private const val CHUNK_DAYS = 30L

        /** ~15 years of 30-day chunks: a safety cap in case the earliest-record lookup misbehaves. */
        private const val MAX_CHUNKS = 180
    }
}
