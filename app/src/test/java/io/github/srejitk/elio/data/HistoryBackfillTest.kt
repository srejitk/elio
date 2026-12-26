package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class HistoryBackfillTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 24)
    private val clock = Clock.fixed(today.atTime(21, 0).atZone(zone).toInstant(), zone)
    private val profile = Profile(40, true, 75.0)

    // end of the backfill range: the day before the normal rolling sync's window
    private val end = today.minusDays(DayRepository.BASELINE_DAYS.toLong() + 1)

    private class FakeHealth : HealthSource {
        var avail = true
        var perm = true
        var earliest: Instant? = null
        val sleepCalls = mutableListOf<Pair<Instant, Instant>>()
        val nightCalls = mutableListOf<Pair<LocalDate, LocalDate>>()
        var failSleepFor: LocalDate? = null // throws when a chunk's sleep() range starts on this date
        override suspend fun available() = avail
        override suspend fun hasAllPermissions() = perm
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> {
            sleepCalls += from to to
            if (failSleepFor != null && from.atZone(ZoneId.of("UTC")).toLocalDate() == failSleepFor) throw IllegalStateException("boom")
            return emptyList()
        }
        override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> = emptyList()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals> {
            nightCalls += from to to
            return listOf(NightSignals(from, null, 50.0, null, null, null))
        }
        override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> = emptyList()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId) =
            generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.associateWith { 0 }
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun earliestRecordAt(): Instant? = earliest
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class FakeStore : Store {
        var p: Profile? = null
        var cache: NightCache? = null
        var resume: LocalDate? = null
        val savedDays = mutableMapOf<LocalDate, PastDay>()
        val savedNights = mutableListOf<NightSignals>()
        override fun profile() = p
        override fun saveProfile(p: Profile) { this.p = p }
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = emptyList<ActivitySession>()
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts(): Map<LocalDate, Int> = emptyMap()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
        override fun nightCache() = cache
        override fun saveNightCache(c: NightCache) { cache = c }
        override fun saveHistoricalNights(nights: List<NightSignals>) { savedNights += nights }
        override fun historyBackfillResumePoint() = resume
        override fun saveHistoryBackfillResumePoint(d: LocalDate) { resume = d }
        override fun savePastDays(days: Collection<PastDay>) { days.forEach { savedDays[it.date] = it } }
        override fun pastDays(from: LocalDate, to: LocalDate) = savedDays.filterKeys { !it.isBefore(from) && !it.isAfter(to) }
    }

    private fun run(h: FakeHealth, store: FakeStore) =
        runBlocking { HistoryBackfill(h, store, DayRepository(h, store, clock), clock).run() }

    @Test fun noProfileStopsBeforeAnyRead() {
        val h = FakeHealth().apply { earliest = end.minusDays(100).atStartOfDay(zone).toInstant() }
        val store = FakeStore()
        assertEquals(HistoryBackfillResult.NoProfile, run(h, store))
        assertTrue(h.sleepCalls.isEmpty())
    }

    @Test fun unavailableHealthConnectStopsBeforeAnyRead() {
        val h = FakeHealth().apply { avail = false }
        val store = FakeStore().apply { p = profile }
        assertEquals(HistoryBackfillResult.Unavailable, run(h, store))
        val h2 = FakeHealth().apply { perm = false }
        assertEquals(HistoryBackfillResult.Unavailable, run(h2, store))
    }

    @Test fun noEarliestRecordImportsNothing() {
        val h = FakeHealth().apply { earliest = null }
        val store = FakeStore().apply { p = profile }
        assertEquals(HistoryBackfillResult.Done(null, 0), run(h, store))
        assertTrue(store.savedDays.isEmpty())
    }

    @Test fun firstRunWalksBackToEarliestAndSavesResumePoint() {
        val earliestDate = end.minusDays(79) // spans 3 chunks of 30 days
        val h = FakeHealth().apply { earliest = earliestDate.atStartOfDay(zone).toInstant() }
        val store = FakeStore().apply { p = profile }
        val result = run(h, store) as HistoryBackfillResult.Done
        assertEquals(earliestDate, result.earliest)
        assertEquals(0, result.chunksSkipped)
        // every date in [earliestDate, end] was imported exactly once
        assertEquals(end.toEpochDay() - earliestDate.toEpochDay() + 1, result.daysImported.toLong())
        assertEquals(earliestDate, store.historyBackfillResumePoint())
        assertEquals(earliestDate, store.savedDays.keys.minOrNull())
        assertEquals(end, store.savedDays.keys.maxOrNull())
        // the oldest (last processed) chunk reaches exactly to the earliest date, not past it
        assertEquals(earliestDate, h.nightCalls.minOf { it.first })
    }

    @Test fun secondRunResumesInsteadOfReimporting() {
        val earliestDate = end.minusDays(79)
        val h = FakeHealth().apply { earliest = earliestDate.atStartOfDay(zone).toInstant() }
        val store = FakeStore().apply { p = profile }
        run(h, store)
        val callsAfterFirst = h.nightCalls.size
        // a second run, already caught up to the earliest date, does no further chunk work
        val result = run(h, store) as HistoryBackfillResult.Done
        assertEquals(callsAfterFirst, h.nightCalls.size)
        assertEquals(0, result.daysImported)
        assertEquals(earliestDate, store.historyBackfillResumePoint())
    }

    @Test fun resumingMidwayOnlyRedoesRemainingChunks() {
        val earliestDate = end.minusDays(79)
        val h = FakeHealth().apply { earliest = earliestDate.atStartOfDay(zone).toInstant() }
        val store = FakeStore().apply { p = profile; resume = end.minusDays(29) } // first chunk already done
        run(h, store)
        // the already-imported newest chunk [end-29, end] is never re-read
        assertTrue(h.nightCalls.none { it.second == end })
        assertEquals(earliestDate, store.historyBackfillResumePoint())
    }

    @Test fun aChunkThatThrowsDoesNotAbortTheRun() {
        val earliestDate = end.minusDays(79)
        val failing = end.minusDays(59) // the from-date of the middle chunk
        val h = FakeHealth().apply { earliest = earliestDate.atStartOfDay(zone).toInstant(); failSleepFor = failing.minusDays(1) }
        val store = FakeStore().apply { p = profile }
        val result = run(h, store) as HistoryBackfillResult.Done
        assertEquals(1, result.chunksSkipped)
        // the resume point still advances past the failed chunk, so it is not retried forever
        assertEquals(earliestDate, store.historyBackfillResumePoint())
        // the chunk before and after the failure were still imported
        assertTrue(store.savedDays.keys.contains(end))
        assertTrue(store.savedDays.keys.contains(earliestDate))
    }
}
