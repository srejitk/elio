package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class DayRepositoryTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 10, 22)
    private fun at(h: Int, m: Int = 0) = date.atTime(h, m).atZone(zone).toInstant()
    private val clock = Clock.fixed(at(21, 0), zone)
    private val profile = Profile(40, true, 75.0)

    private class FakeHealth : HealthSource {
        var avail = true
        var exercise = listOf<ActivitySession>()
        var sleepArgs: Pair<Instant, Instant>? = null
        var sleepCalls = 0
        var nightSleep: List<SleepRecord>? = null
        var nightArgs: Pair<LocalDate, LocalDate>? = null
        var hrArgs: Pair<Instant, Instant>? = null
        val hrCalls = mutableListOf<Pair<Instant, Instant>>()
        var hr: (Instant, Instant) -> List<HrSample> = { _, _ -> emptyList() }
        var sleep = listOf<SleepRecord>()
        val exerciseCalls = mutableListOf<Pair<Instant, Instant>>()
        override suspend fun available() = avail
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant): List<SleepRecord> { sleepArgs = from to to; sleepCalls++; return sleep }
        override suspend fun heartRate(from: Instant, to: Instant): List<HrSample> {
            hrArgs = from to to; hrCalls += from to to; return hr(from, to)
        }

        /** Every night Health Connect holds; [nights] returns the ones inside the requested range. */
        var nightData = listOf<NightSignals>()
        val nightCalls = mutableListOf<Pair<LocalDate, LocalDate>>()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>): List<NightSignals> {
            nightArgs = from to to; nightSleep = sleep; nightCalls += from to to
            return nightData.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
        }
        override suspend fun exercise(from: Instant, to: Instant): List<ActivitySession> {
            exerciseCalls += from to to
            return exercise.filter { !it.start.isBefore(from) && it.start.isBefore(to) }
        }
        override suspend fun vo2(): Double? = 42.0
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = 1234
        val stepsByDayCalls = mutableListOf<Pair<LocalDate, LocalDate>>()
        var stepsFail = false
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, Int> {
            stepsByDayCalls += from to to
            if (stepsFail) throw IllegalStateException("no permission")
            return generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.associateWith { 1234 }
        }
        var weight: () -> Double? = { null }
        var height: () -> Double? = { null }
        override suspend fun weightKg(): Double? = weight()
        override suspend fun heightCm(): Double? = height()
        var zepp: Instant? = null
        override suspend fun lastZeppRecordAt(): Instant? = zepp
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class FakeStore : Store {
        var profile: Profile? = null
        var sessions = listOf<ActivitySession>()
        var pts = mapOf<LocalDate, Int>()
        val saved = mutableMapOf<LocalDate, Int>()
        var dosesFrom: Instant? = null
        var strap = listOf<HrSample>()
        override fun strapHr(from: Instant, to: Instant) = strap
        override fun profile() = profile
        override fun saveProfile(p: Profile) { profile = p }
        override fun doses(from: Instant): List<CaffeineDose> { dosesFrom = from; return emptyList() }
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant): List<EnergyCheckIn> = emptyList()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = sessions
        val upserted = mutableListOf<ActivitySession>()
        var upsertFails = false
        override fun upsertSession(s: ActivitySession) {
            if (upsertFails) throw IllegalStateException("disk full")
            upserted += s
            sessions = sessions.map { if (it.id == s.id) s else it }
        }
        override fun deleteSession(id: String) {}
        override fun dailyPts() = pts
        override fun saveDailyPts(date: LocalDate, pts: Int) { saved[date] = pts; this.pts = this.pts + (date to pts) }
        var nights: NightCache? = null
        override fun nightCache() = nights
        override fun saveNightCache(c: NightCache) { nights = c }
        var missed = listOf<MissedNight>()
        var missedFrom: LocalDate? = null
        var missedSaveFails = false
        val missedSaves = mutableListOf<MissedNight>()
        override fun missedNights(from: LocalDate): List<MissedNight> { missedFrom = from; return missed.filter { !it.date.isBefore(from) } }
        override fun saveMissedNight(n: MissedNight) {
            if (missedSaveFails) throw IllegalStateException("disk full")
            missedSaves += n
            missed = missed.filter { it.date != n.date } + n
        }
    }

    private val health = FakeHealth()
    private val store = FakeStore().also { it.profile = profile }
    private val repo = DayRepository(health, store, clock)
    private fun snap() = runBlocking { repo.snapshot(date) }

    // ---- nights with no recorded sleep ----

    /** A watch that was worn all day and synced at [synced]: a sample every 10 minutes. */
    private fun wornWatch(synced: Instant? = at(8, 0)) {
        health.hr = { from, to -> generateSequence(from) { it.plusSeconds(600) }.takeWhile { it.isBefore(to) }.map { HrSample(it, 62) }.toList() }
        health.zepp = synced
    }

    @Test fun theStrapsLiveMinutesLeadAndHealthConnectFillsTheirGaps() {
        health.hr = { _, _ -> listOf(HrSample(at(7, 0), 60), HrSample(at(7, 30), 61)) }
        store.strap = listOf(HrSample(at(7, 29), 90))
        val hr = snap()!!.hrToday
        // 07:30 is within the strap's reach of 07:29, so the strap's sample stands in for it; 07:00 is a gap the strap left
        assertEquals(listOf(HrSample(at(7, 0), 60), HrSample(at(7, 29), 90)), hr)
    }

    @Test fun aStoreOnlyRebuildPicksUpTheStrapsNewMinutesWithoutDoublingOldOnes() {
        store.strap = listOf(HrSample(at(7, 29), 90))
        val s = snap()!!
        store.strap = listOf(HrSample(at(7, 29), 90), HrSample(at(7, 31), 95))
        assertEquals(listOf(HrSample(at(7, 29), 90)), s.hrToday.filter { it.bpm >= 90 })
        assertEquals(listOf(HrSample(at(7, 29), 90), HrSample(at(7, 31), 95)), repo.localSnapshot(s).hrToday.filter { it.bpm >= 90 })
    }

    @Test fun aLiveStrapReadingCountsAsTheNewestSync() {
        health.zepp = at(8, 0)
        store.strap = listOf(HrSample(at(9, 30), 70))
        assertEquals(at(9, 30), snap()!!.lastSyncAt)
        store.strap = listOf(HrSample(at(7, 30), 70))
        assertEquals(at(8, 0), snap()!!.lastSyncAt)
    }

    @Test fun snapshotReadsTheMissedNightsOfTheSleepWindow() {
        store.missed = listOf(MissedNight(date.minusDays(3), 0, true), MissedNight(date.minusDays(100), 0, true))
        val s = snap()!!
        assertEquals(date.minusDays(DayRepository.SLEEP_DAYS), store.missedFrom)
        assertEquals(listOf(MissedNight(date.minusDays(3), 0, true)), s.missedNights)
        // a store-only rebuild reads them again, picking up an answer given since
        store.saveMissedNight(MissedNight(date, 240, true))
        assertEquals(listOf(MissedNight(date.minusDays(3), 0, true), MissedNight(date, 240, true)), repo.localSnapshot(s).missedNights)
        assertEquals(listOf(MissedNight(date, 240, true)), runBlocking { repo.offlineSnapshot(date) }!!.missedNights.filter { it.date == date })
    }

    @Test fun aSleeplessNightIsSavedOnceAndCounted() {
        wornWatch()
        val first = repo.withDetectedMissedNight(snap()!!)
        assertEquals(listOf(MissedNight(date, 0, false)), first.missedNights)
        assertEquals(listOf(MissedNight(date, 0, false)), store.missedSaves)
        // the same snapshot again, and a fresh one that reads it back from the store, save nothing more
        assertSame(first, repo.withDetectedMissedNight(first))
        assertEquals(listOf(MissedNight(date, 0, false)), repo.withDetectedMissedNight(snap()!!).missedNights)
        assertEquals(1, store.missedSaves.size)
    }

    @Test fun aConfirmedNightIsNeverReplaced() {
        wornWatch()
        store.missed = listOf(MissedNight(date, 210, true))
        val s = snap()!!
        assertSame(s, repo.withDetectedMissedNight(s))
        assertEquals(emptyList<MissedNight>(), store.missedSaves)
        assertEquals(listOf(MissedNight(date, 210, true)), store.missed)
    }

    @Test fun noGuessWhenTheWatchWasNotWornOrNotSyncedOrSleepIsThere() {
        // not worn: no HR at all
        health.zepp = at(8, 0)
        assertTrue(repo.withDetectedMissedNight(snap()!!).missedNights.isEmpty())
        // worn but not synced past the night
        wornWatch(synced = at(3, 0))
        assertTrue(repo.withDetectedMissedNight(snap()!!).missedNights.isEmpty())
        // worn and synced, and a main night is there
        wornWatch()
        health.sleep = listOf(SleepRecord(at(23, 0).minusSeconds(86_400), at(6, 30), 400))
        assertTrue(repo.withDetectedMissedNight(snap()!!).missedNights.isEmpty())
        assertEquals(emptyList<MissedNight>(), store.missedSaves)
    }

    @Test fun aFailedSaveIsSkippedNotThrown() {
        wornWatch()
        store.missedSaveFails = true
        val s = snap()!!
        assertSame(s, repo.withDetectedMissedNight(s))
    }

    @Test fun snapshotReadsHcBody() {
        health.weight = { 88.0 }; health.height = { 181.0 }
        val s = snap()!!
        assertEquals(88.0, s.hcWeightKg!!, 0.0); assertEquals(181.0, s.hcHeightCm!!, 0.0)
    }

    @Test fun bodyReadFailureIsNull() {
        health.weight = { throw SecurityException("no") }; health.height = { throw SecurityException("no") }
        val s = snap()!!
        assertNull(s.hcWeightKg); assertNull(s.hcHeightCm)
    }

    @Test fun bodyReadKeepsCancellation() {
        health.weight = { throw kotlinx.coroutines.CancellationException("c") }
        assertTrue(runCatching { snap() }.exceptionOrNull() is kotlinx.coroutines.CancellationException)
    }

    private val params = HrParams(60.0, 180.0, true)
    private fun day(n: Long, h: Int, m: Int = 0) = date.minusDays(n).atTime(h, m).atZone(zone).toInstant()
    private fun night(n: Long) = SleepRecord(day(n + 1, 23), day(n, 7), 450)
    private fun s(id: String, src: Source, a: Instant, b: Instant) = ActivitySession(id, Activity.TABLE_TENNIS, a, b, src)

    @Test fun nullWithoutProfile() {
        store.profile = null
        assertNull(snap())
    }

    @Test fun nullWhenHealthUnavailable() {
        health.avail = false
        assertNull(snap())
    }

    @Test fun zeppOverlapDropped() {
        store.sessions = listOf(s("h", Source.ELIO, at(19, 2), at(20, 10)))
        health.exercise = listOf(s("z", Source.ZEPP, at(19), at(20, 15)))
        assertEquals(listOf("h"), snap()!!.sessions.map { it.id })
    }

    @Test fun zeppKeptWhenNoOverlap() {
        store.sessions = listOf(s("h", Source.ELIO, at(19, 2), at(20, 10)))
        health.exercise = listOf(s("z", Source.ZEPP, at(8), at(9)))
        assertEquals(listOf("z", "h"), snap()!!.sessions.map { it.id })
    }

    @Test fun dailyPtsLast28OldestFirst() {
        store.pts = (0..40).associate { date.minusDays(it.toLong()) to 100 + it }
        val p = snap()!!.dailyPts
        assertEquals(28, p.size)
        assertEquals(128, p.first())
        assertEquals(101, p.last())
    }

    @Test fun dailyPtsSkipsMissing() {
        store.pts = mapOf(date.minusDays(3) to 30, date.minusDays(1) to 10, date to 999)
        assertEquals(listOf(30, 10), snap()!!.dailyPts)
    }

    @Test fun windows60Days() {
        val r = snap()!!
        assertEquals(date.minusDays(61).atStartOfDay(zone).toInstant(), health.sleepArgs!!.first)
        assertEquals(at(21), health.sleepArgs!!.second)
        assertEquals(date.minusDays(60) to date, health.nightArgs)
        assertEquals(at(0) to at(21), health.hrArgs)
        assertEquals(at(0).minusSeconds(86400), store.dosesFrom)
        assertEquals(42.0, r.vo2!!, 0.0)
    }

    @Test fun snapshotReadsSleepOnceAndSharesItWithNights() {
        health.sleep = listOf(night(70), night(2), night(1))
        val r = snap()!!
        assertEquals(1, health.sleepCalls)
        fun here(n: SleepRecord) = n.copy(zone = zone) // each night carries the clock it was slept on
        assertEquals(health.sleep.map(::here), health.nightSleep)
        assertEquals(listOf(here(night(2)), here(night(1))), r.sleepRecords) // trimmed to the 60 days before the date
    }

    @Test fun snapshotWithPassedWindowReadsNoSleep() {
        val window = listOf(night(2), night(1))
        val r = runBlocking { repo.snapshot(date.minusDays(1), window) }!!
        assertEquals(0, health.sleepCalls)
        assertEquals(window, health.nightSleep)
        assertEquals(date.minusDays(1), r.date)
    }

    @Test fun sleepWindowNullWithoutProfileOrHealth() {
        health.avail = false
        assertNull(runBlocking { repo.sleepWindow(date) })
        health.avail = true
        store.profile = null
        assertNull(runBlocking { repo.sleepWindow(date) })
        assertEquals(0, health.sleepCalls)
    }

    @Test fun pastDaysScoresZeppFromItsOwnHrWindow() {
        val run = s("z", Source.ZEPP, day(3, 18), day(3, 18, 30))
        health.exercise = listOf(run)
        health.hr = { a, b -> (0 until 30).map { HrSample(a.plusSeconds(it * 60L), 150) }.filter { it.at.isBefore(b) } }
        val days = runBlocking { repo.pastDays(date.minusDays(7), date.minusDays(1), params, listOf(night(3))) }
        assertEquals((7L downTo 1).map { date.minusDays(it) }, days.keys.toList())
        val z = days[date.minusDays(3)]!!.zepp.single()
        assertTrue(z.pts > 0)
        // one HR read for the whole range, shared by session scoring and everyday activity
        assertEquals(listOf(date.minusDays(7).atStartOfDay(zone).toInstant() to at(0)), health.hrCalls)
        assertEquals(listOf(date.minusDays(7).atStartOfDay(zone).toInstant() to at(0)), health.exerciseCalls)
        assertNotNull(days[date.minusDays(3)]!!.sleep?.main)
        assertNull(days[date.minusDays(4)]!!.sleep)
        assertNull("passed-in sleep is reused, not re-read", health.sleepArgs)
    }

    @Test fun pastDaysReadsSleepWhenNotGiven() {
        health.sleep = listOf(night(2))
        val days = runBlocking { repo.pastDays(date.minusDays(2), date.minusDays(2), params) }
        assertEquals(date.minusDays(3).atStartOfDay(zone).toInstant(), health.sleepArgs!!.first)
        assertEquals(450, days[date.minusDays(2)]!!.sleep!!.tstMin)
    }

    private fun strapless(id: String, a: Instant, b: Instant, pts: Int = 20, strapHr: Boolean? = false) =
        ActivitySession(id, Activity.WALK, a, b, Source.ELIO, pts, strapHr = strapHr)
    private fun watchHr(from: Instant, minutes: Int, bpm: Int = 115) = (0..minutes).map { HrSample(from.plusSeconds(it * 60L), bpm) }

    @Test fun snapshotRescoresStraplessElioSessionFromWatchHr() {
        val walk = strapless("w", at(8), at(8, 30))
        store.sessions = listOf(walk)
        val hr = watchHr(at(8), 30)
        health.hr = { _, _ -> hr }
        val snap = snap()!!
        val expected = LoadEngine.sessionPts(hr, snap.let { DayModelFactory.hrParams(it.nights, it.hrToday, it.profile) }, Activity.WALK, 30)
        assertNotEquals(20, expected)
        assertEquals(expected, snap.sessions.single().pts)
        // persisted, so stored daily points agree with what is shown
        assertEquals(listOf(walk.copy(pts = expected)), store.upserted)
        assertEquals(expected, store.sessions.single().pts)
    }

    @Test fun snapshotLeavesStrapAndLegacySessionsAlone() {
        store.sessions = listOf(strapless("a", at(8), at(8, 30), strapHr = true), strapless("b", at(9), at(9, 30), strapHr = null))
        health.hr = { _, _ -> watchHr(at(8), 90) }
        val snap = snap()!!
        assertEquals(listOf(20, 20), snap.sessions.map { it.pts })
        assertTrue(store.upserted.isEmpty())
    }

    @Test fun snapshotKeepsFallbackPtsWithoutWatchHrAndDoesNotRewrite() {
        store.sessions = listOf(strapless("w", at(8), at(8, 30)))
        assertEquals(20, snap()!!.sessions.single().pts)
        assertTrue(store.upserted.isEmpty())
    }

    @Test fun snapshotDoesNotRewriteAnAlreadyRescoredSession() {
        store.sessions = listOf(strapless("w", at(8), at(8, 30)))
        health.hr = { _, _ -> watchHr(at(8), 30) }
        snap()
        snap()
        assertEquals(1, store.upserted.size)
    }

    @Test fun snapshotStillShowsRescoredPtsWhenTheStoreRefusesTheWrite() {
        store.sessions = listOf(strapless("w", at(8), at(8, 30)))
        store.upsertFails = true
        health.hr = { _, _ -> watchHr(at(8), 30) }
        assertNotEquals(20, snap()!!.sessions.single().pts)
    }

    @Test fun pastDaysPersistsRescoredStraplessElioSession() {
        // a late-evening walk whose watch HR synced after midnight
        val walk = strapless("late", day(1, 22), day(1, 22, 40))
        store.sessions = listOf(walk)
        val hr = watchHr(day(1, 22), 40)
        health.hr = { a, b -> hr.filter { !it.at.isBefore(a) && it.at.isBefore(b) } }
        val days = runBlocking { repo.pastDays(date.minusDays(2), date.minusDays(1), params, emptyList()) }
        val expected = LoadEngine.sessionPts(hr, params, Activity.WALK, 40)
        assertNotEquals(20, expected)
        assertEquals(listOf(walk.copy(pts = expected)), store.upserted)
        // the sessions it hides from everyday activity are the re-scored ones
        val by = repo.sessionsByDay(date.minusDays(2), date.minusDays(1)) { days[it]?.sessions.orEmpty() }
        assertEquals(expected, by[date.minusDays(1)]!!.single { it.id == "late" }.pts)
    }

    @Test fun pastDaysLeavesStrapSessionsUntouched() {
        store.sessions = listOf(strapless("late", day(1, 22), day(1, 22, 40), strapHr = true))
        health.hr = { a, _ -> watchHr(a, 40) }
        runBlocking { repo.pastDays(date.minusDays(2), date.minusDays(1), params, emptyList()) }
        assertTrue(store.upserted.isEmpty())
    }

    @Test fun pastDaysEndsAtNow() {
        assertTrue(runBlocking { repo.pastDays(date.plusDays(1), date.plusDays(3), params) }.isEmpty())
    }

    @Test fun sessionsByDayMergesAndDedupes() {
        store.sessions = listOf(s("h", Source.ELIO, day(2, 19, 2), day(2, 20, 10)))
        val zepp = mapOf(
            date.minusDays(2) to listOf(s("z1", Source.ZEPP, day(2, 19), day(2, 20, 15)), s("z2", Source.ZEPP, day(2, 8), day(2, 9))),
            date.minusDays(1) to listOf(s("z3", Source.ZEPP, day(1, 8), day(1, 9))),
        )
        val by = repo.sessionsByDay(date.minusDays(3), date.minusDays(1)) { zepp[it].orEmpty() }
        assertEquals(emptyList<String>(), by[date.minusDays(3)]!!.map { it.id })
        assertEquals(listOf("z2", "h"), by[date.minusDays(2)]!!.map { it.id })
        assertEquals(listOf("z3"), by[date.minusDays(1)]!!.map { it.id })
    }

    @Test fun backfillFillsMissingRewritesYesterdaySkipsEmpty() {
        store.pts = mapOf(date.minusDays(5) to 50, date.minusDays(1) to 10)
        val sleepDay = { n: Long -> SleepDay(date.minusDays(n), night(n), emptyList(), 450, 3.0) }
        val days = mapOf(
            date.minusDays(5) to PastDay(date.minusDays(5), listOf(s("a", Source.ZEPP, day(5, 8), day(5, 9)).copy(pts = 100)), sleepDay(5)),
            date.minusDays(4) to PastDay(date.minusDays(4), emptyList(), null),
            date.minusDays(3) to PastDay(date.minusDays(3), emptyList(), sleepDay(3)),
            date.minusDays(2) to PastDay(date.minusDays(2), listOf(s("b", Source.ZEPP, day(2, 8), day(2, 9)).copy(pts = 300)), null),
            date.minusDays(1) to PastDay(date.minusDays(1), listOf(s("c", Source.ZEPP, day(1, 8), day(1, 9)).copy(pts = 200)), sleepDay(1)),
        )
        assertTrue(repo.backfill(date, days))
        assertEquals(mapOf(date.minusDays(3) to 0, date.minusDays(2) to 300, date.minusDays(1) to 200), store.saved)
        assertEquals(50, store.pts[date.minusDays(5)])
        assertFalse("nothing left to fill", repo.backfill(date, days))
    }

    @Test fun backfillCountsElioSessions() {
        store.sessions = listOf(s("h", Source.ELIO, day(2, 19), day(2, 20)).copy(pts = 420))
        assertTrue(repo.backfill(date, mapOf(date.minusDays(2) to PastDay(date.minusDays(2), emptyList(), null))))
        assertEquals(420, store.saved[date.minusDays(2)])
    }

    @Test fun pastDaysReadStepsInOneCall() {
        val days = runBlocking { repo.pastDays(date.minusDays(28), date.minusDays(1), params, emptyList()) }
        assertEquals(listOf(date.minusDays(28) to date.minusDays(1)), health.stepsByDayCalls)
        assertEquals(28, days.size)
        assertTrue(days.values.all { it.steps == 1234 })
    }

    @Test fun pastDaysStepsNullWhenGroupedReadFails() {
        health.stepsFail = true
        val days = runBlocking { repo.pastDays(date.minusDays(2), date.minusDays(1), params, emptyList()) }
        assertEquals(listOf(null, null), days.values.map { it.steps })
    }

    @Test fun pastDaysCarrySteps() {
        val days = runBlocking { repo.pastDays(date.minusDays(2), date.minusDays(1), params, emptyList()) }
        assertEquals(listOf(1234, 1234), days.values.map { it.steps })
    }

    @Test fun backfillStoresZeroForAWornDayWithOnlySteps() {
        val d = date.minusDays(4)
        assertTrue(repo.backfill(date, mapOf(d to PastDay(d, emptyList(), null, steps = 5200))))
        assertEquals(0, store.saved[d])
        assertFalse(repo.backfill(date, mapOf(date.minusDays(6) to PastDay(date.minusDays(6), emptyList(), null, steps = 0))))
    }

    // ---- night cache ----

    private fun signals(daysAgo: Long) = NightSignals(date.minusDays(daysAgo), 50.0 + daysAgo, 55.0, 14.0, 96.0, 420)

    /** A night every day but the ones in [noSleep]. */
    private fun allNights(noSleep: Set<Long> = emptySet()) = (70L downTo 0L).filter { it !in noSleep }.map(::signals)

    @Test fun secondSnapshotReadsOnlyRecentNights() {
        health.nightData = allNights()
        val first = snap()!!
        assertEquals(listOf(date.minusDays(60) to date), health.nightCalls)
        val second = snap()!!
        assertEquals(listOf(date.minusDays(60) to date, date.minusDays(1) to date), health.nightCalls) // after day-2 only
        assertEquals(first.nights, second.nights)
        assertEquals((60L downTo 0L).map { date.minusDays(it) }, second.nights.map { it.date })
    }

    @Test fun cachedResultEqualsUncachedRead() {
        val noSleep = setOf(30L, 31L, 5L, 1L)
        health.nightData = allNights(noSleep)
        snap()
        val cached = snap()!!.nights
        val fresh = DayRepository(health, FakeStore().also { it.profile = profile }, clock).let { r -> runBlocking { r.snapshot(date) }!!.nights }
        assertEquals(fresh, cached)
    }

    @Test fun nightsWithoutSleepAreNotReadAgain() {
        health.nightData = allNights(setOf(30L))
        snap()
        health.nightCalls.clear()
        snap()
        assertEquals(listOf(date.minusDays(1) to date), health.nightCalls)
    }

    @Test fun cacheCoversFinalNightsOnly() {
        health.nightData = allNights()
        snap()
        val c = store.nights!!
        assertEquals(date.minusDays(2), c.to)
        assertEquals(date.minusDays(60), c.from)
        assertTrue(c.nights.all { !it.date.isAfter(date.minusDays(2)) })
    }

    @Test fun nextDayReadsFromWhereCoverageEnds() {
        health.nightData = allNights()
        snap()
        health.nightCalls.clear()
        val next = runBlocking { repo.snapshot(date.plusDays(1)) }!!
        assertEquals(listOf(date.minusDays(1) to date.plusDays(1)), health.nightCalls)
        assertEquals(date.minusDays(59), next.nights.first().date)
        assertEquals(date.minusDays(1), store.nights!!.to)
    }

    @Test fun gapInCoverageFallsBackToFullRead() {
        health.nightData = allNights()
        store.nights = NightCache(date.minusDays(30), date.minusDays(2), listOf(signals(10)))
        val r = snap()!!
        assertEquals(listOf(date.minusDays(60) to date), health.nightCalls)
        assertEquals(61, r.nights.size)
        assertEquals(date.minusDays(60), store.nights!!.from)
    }

    @Test fun staleCoverageFallsBackToFullRead() {
        health.nightData = allNights()
        store.nights = NightCache(date.minusDays(80), date.minusDays(70), listOf(signals(75)))
        snap()
        assertEquals(listOf(date.minusDays(60) to date), health.nightCalls)
    }

    @Test fun cacheIsPrunedBeyondWindowSlack() {
        health.nightData = allNights()
        store.nights = NightCache(date.minusDays(70), date.minusDays(2), (70L downTo 2L).map(::signals))
        snap()
        val c = store.nights!!
        assertEquals(date.minusDays(67), c.from)
        assertEquals(date.minusDays(67), c.nights.first().date)
    }

    @Test fun lateSyncedNightIsReadAgain() {
        // cached as covered with no sleep on day -4; its sleep (and signals) land afterwards
        val cachedNights = (60L downTo 2L).filter { it != 4L }.map(::signals)
        store.nights = NightCache(date.minusDays(60), date.minusDays(2), cachedNights)
        health.nightData = allNights()
        health.sleep = listOf(night(4))
        val r = snap()!!
        assertEquals(listOf(date.minusDays(4) to date), health.nightCalls)
        assertEquals((60L downTo 0L).map { date.minusDays(it) }, r.nights.map { it.date })
        assertEquals(signals(4), r.nights.first { it.date == date.minusDays(4) })
        assertEquals(signals(4), store.nights!!.nights.single { it.date == date.minusDays(4) })
        assertEquals(59, store.nights!!.nights.size)
        health.nightCalls.clear()
        snap()
        assertEquals(listOf(date.minusDays(1) to date), health.nightCalls) // settled: normal path again
    }

    @Test fun nightCacheNotRewrittenWhenUnchanged() {
        health.nightData = allNights()
        snap()
        val saved = store.nights
        val counting = object : Store by store {
            var saves = 0
            override fun saveNightCache(c: NightCache) { saves++ }
        }
        val r = DayRepository(health, counting, clock)
        runBlocking { r.snapshot(date) }
        assertEquals(saved, store.nights)
        assertEquals(0, counting.saves)
    }

    // ---- other apps and everyday activity ----

    private val samsung = "com.sec.android.app.shealth"
    private fun other(id: String, a: Instant, b: Instant, origin: String = samsung) =
        ActivitySession(id, Activity.RUN, a, b, Source.OTHER, origin = origin, hcType = 56)

    @Test fun snapshotMergesAppsElioFirstThenZeppThenOthers() {
        store.sessions = listOf(s("h", Source.ELIO, at(19, 2), at(20, 10)))
        health.exercise = listOf(
            s("z", Source.ZEPP, at(19), at(20, 15)), // Elio's own covers it
            other("o-dup", at(19, 5), at(20, 5)),
            s("z2", Source.ZEPP, at(12), at(12, 40)),
            other("o-mirror", at(12, 2), at(12, 38)), // Zepp's beats it
            other("o-only", at(8), at(8, 45)), // only Samsung Health saw this
            other("o-only-fit", at(8, 1), at(8, 44), "com.google.android.apps.fitness"),
        )
        val sessions = snap()!!.sessions
        assertEquals(listOf("o-only", "z2", "h"), sessions.map { it.id })
        assertEquals(samsung, sessions.first().origin)
    }

    @Test fun otherAppSessionsScoredFromHr() {
        health.exercise = listOf(other("o", at(8), at(8, 30)))
        health.hr = { a, b -> (0 until 60).map { HrSample(at(8).plusSeconds(it * 30L), 150) }.filter { !it.at.isBefore(a) && !it.at.isAfter(b) } }
        val m = DayModelFactory.build(snap()!!)
        val o = m.sessions.first { it.id == "o" }
        assertTrue(o.pts > 0)
        assertTrue("HR inside the run is not everyday activity", m.sessions.none { it.isEveryday })
    }

    private fun walkHr(from: Instant, minutes: Int, bpm: Int = 130) = (0 until minutes).map { HrSample(from.plusSeconds(it * 60L), bpm) }

    @Test fun pastDaysFindEverydayActivityOutsideAllSessions() {
        // day 2: Elio session 10:00-10:30, Zepp run 18:00-18:30, an unrecorded walk 12:00-12:30; all at zone 2+
        store.sessions = listOf(s("h", Source.ELIO, day(2, 10), day(2, 10, 30)).copy(pts = 100))
        health.exercise = listOf(s("z", Source.ZEPP, day(2, 18), day(2, 18, 30)))
        val samples = walkHr(day(2, 10), 30) + walkHr(day(2, 12), 30) + walkHr(day(2, 18), 30, 150) + walkHr(day(3, 9), 2)
        health.hr = { a, b -> samples.filter { !it.at.isBefore(a) && it.at.isBefore(b) } }
        val days = runBlocking { repo.pastDays(date.minusDays(3), date.minusDays(1), params, emptyList()) }
        assertEquals(1, health.hrCalls.size)
        val e = days[date.minusDays(2)]!!.everyday!!
        assertEquals(Activity.EVERYDAY, e.activity)
        assertEquals(day(2, 12), e.start)
        assertEquals(30 * 60, e.activeSec)
        assertTrue(e.pts > 0)
        assertNull("2 min of stairs is not a bout", days[date.minusDays(3)]!!.everyday)
        assertNull(days[date.minusDays(1)]!!.everyday)
        // backfill counts it with the day's sessions
        assertTrue(repo.backfill(date, days))
        val z = days[date.minusDays(2)]!!.zepp.single()
        assertEquals(100 + z.pts + e.pts, store.saved[date.minusDays(2)])
    }

    @Test fun everydayActivityIsNeverDedupedAway() {
        store.sessions = listOf(s("h", Source.ELIO, day(2, 12, 10), day(2, 12, 50)))
        // bouts before and after the Elio session: its span is mostly covered by it, yet it stays
        val e = ActivitySession("everyday-x", Activity.EVERYDAY, day(2, 12), day(2, 13), Source.ELIO, 30, activeSec = 1200)
        val by = repo.sessionsByDay(date.minusDays(2), date.minusDays(2)) { listOf(e) }
        assertEquals(listOf("everyday-x", "h"), by[date.minusDays(2)]!!.map { it.id })
    }

    @Test fun backfillStoresEverydayOnlyDays() {
        val e = ActivitySession("everyday-x", Activity.EVERYDAY, day(2, 12), day(2, 13), Source.ELIO, 60, activeSec = 1800)
        assertTrue(repo.backfill(date, mapOf(date.minusDays(2) to PastDay(date.minusDays(2), emptyList(), null, everyday = e))))
        assertEquals(60, store.saved[date.minusDays(2)])
    }

    @Test fun relabelAppliesToOtherAppSessionsByAppAndType() {
        val learning = object : Store by store {
            override fun learnedActivities() = mapOf(HcMappers.learnKey(samsung, 0) to Activity.TABLE_TENNIS)
        }
        val r = DayRepository(health, learning, clock)
        val samsungRun = other("o1", at(8), at(9)).copy(activity = Activity.OTHER, hcType = 0)
        val zeppSame = s("z", Source.ZEPP, at(10), at(11)).copy(activity = Activity.OTHER, hcType = 0)
        val out = r.relabel(listOf(samsungRun, zeppSame))
        assertEquals(Activity.TABLE_TENNIS, out[0].activity)
        assertEquals(Activity.OTHER, out[1].activity) // Samsung's mapping is not Zepp's
    }

    @Test fun snapshotReadsCheckInsFromAllHistory() {
        var from: Instant? = null
        val recording = object : Store by store {
            override fun checkIns(from0: Instant): List<EnergyCheckIn> { from = from0; return emptyList() }
        }
        runBlocking { DayRepository(health, recording, clock).snapshot(date) }
        assertEquals(Instant.EPOCH, from)
        from = null
        runBlocking { DayRepository(health, recording, clock).offlineSnapshot(date) }
        assertEquals(Instant.EPOCH, from)
    }

    @Test fun snapshotDatesThePastPointsSoAHardYesterdayIsKnown() {
        store.pts = (1L..28L).associate { date.minusDays(it) to if (it == 1L) 1600 else 800 }
        val s = snap()!!
        assertEquals(1600, s.ptsByDay[date.minusDays(1)])
        assertTrue(DayModelFactory.build(s).easePts > 0)
        store.pts = store.pts + (date.minusDays(1) to 700)
        assertEquals(0, DayModelFactory.build(repo.withPastPts(s)).easePts)
    }
}
