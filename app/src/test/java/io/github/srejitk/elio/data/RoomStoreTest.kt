package io.github.srejitk.elio.data

import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomStoreTest {
    private lateinit var db: ElioDatabase
    private lateinit var s: RoomStore
    private fun t(ms: Long) = Instant.ofEpochMilli(ms)
    private fun sess(id: String, start: Long, pts: Int = 0) =
        ActivitySession(id, Activity.RUN, t(start), t(start + 1000), Source.ELIO, pts)

    @Before fun setUp() { db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()); s = RoomStore(db) }

    @After fun tearDown() { db.close() }

    @Test fun caffeineThresholdRoundTripsAndOldRowsReadAsUsual() {
        s.saveProfile(Profile(34, true, 80.5, caffeineThresholdMg = 30))
        assertEquals(30, s.profile()!!.caffeineThresholdMg)
        db.dao().putProfile(io.github.srejitk.elio.data.db.ProfileRow(1,
            """{"age":30,"male":true,"weightKg":70.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}"""))
        assertEquals(40, s.profile()!!.caffeineThresholdMg)
        assertEquals(45, s.profile()!!.windDownLeadMin); assertNull(s.profile()!!.windDownAction)
        s.saveProfile(Profile(34, true, 80.5, windDownLeadMin = 30, windDownAction = "SHOWER"))
        assertEquals(30, s.profile()!!.windDownLeadMin); assertEquals("SHOWER", s.profile()!!.windDownAction)
    }

    @Test fun habitsKeepNoneApartFromNotAnswered() {
        val d = LocalDate.of(2026, 10, 19)
        s.saveHabits(d, setOf(Habit.ALCOHOL)); s.saveHabits(d.minusDays(1), emptySet())
        assertEquals(listOf(HabitDay(d.minusDays(1), emptySet()), HabitDay(d, setOf(Habit.ALCOHOL))), s.habitDays())
        s.saveHabits(d.minusDays(1), null)
        assertEquals(listOf(d), s.habitDays().map { it.date })
        // a habit from a later version makes the day unreadable, not a day with none
        assertEquals(emptyList<HabitDay>(), HabitRows.parse("2026-10-19@YOGA\nnonsense\n"))
    }

    @Test fun theHabitQuestionIsOnUntilTurnedOff() {
        s.saveProfile(Profile(30, true, 70.0, habitLog = false)); assertEquals(false, s.profile()!!.habitLog)
        s.saveProfile(Profile(30, true, 70.0)); assertEquals(true, s.profile()!!.habitLog)
    }

    @Test fun weekFocusRoundTripsAndClears() {
        assertNull(s.weekFocus())
        val f = WeekFocus(FocusTopic.SLEEP, LocalDate.of(2026, 10, 19))
        s.saveWeekFocus(f); assertEquals(f, s.weekFocus())
        s.saveWeekFocus(null); assertNull(s.weekFocus())
    }

    @Test fun plansKeepOneADayAndForgetOldOnes() {
        val d = LocalDate.of(2026, 10, 19)
        assertEquals(emptyList<PlannedDay>(), s.plans(LocalDate.MIN))
        s.savePlan(PlannedDay(d.minusDays(121), t(1), 700)); s.savePlan(PlannedDay(d.minusDays(1), t(2), 800))
        s.savePlan(PlannedDay(d, t(3), 900)); s.savePlan(PlannedDay(d, t(4), 910))
        assertEquals(listOf(PlannedDay(d.minusDays(1), t(2), 800), PlannedDay(d, t(4), 910)), s.plans(LocalDate.MIN))
        assertEquals(listOf(PlannedDay(d, t(4), 910)), s.plans(d))
        // a line that no longer parses is skipped, not fatal
        db.dao().putSyncState(io.github.srejitk.elio.data.db.SyncStateRow("plans", "junk\n$d@5@600"))
        assertEquals(listOf(PlannedDay(d, t(5), 600)), s.plans(LocalDate.MIN))
    }

    @Test fun roundTrip() {
        val p = Profile(34, true, 80.5, 6.0, false, ThemePref.DARK)
        s.saveProfile(p)
        s.addDose(CaffeineDose(t(1000), 95.0))
        s.addCheckIn(EnergyCheckIn(t(2000), 4))
        s.upsertSession(ActivitySession("s1", Activity.TABLE_TENNIS, t(3000), null, Source.ELIO, 12))
        s.saveDailyPts(LocalDate.of(2026, 10, 21), 77)
        assertEquals(p, s.profile())
        assertEquals(listOf(CaffeineDose(t(1000), 95.0)), s.doses(t(0)))
        assertEquals(listOf(EnergyCheckIn(t(2000), 4)), s.checkIns(t(0)))
        assertEquals(listOf(ActivitySession("s1", Activity.TABLE_TENNIS, t(3000), null, Source.ELIO, 12)), s.sessions(t(0)))
        assertEquals(mapOf(LocalDate.of(2026, 10, 21) to 77), s.dailyPts())
    }

    @Test fun bodyFieldsAndTargetWakeRoundTrip() {
        s.saveProfile(Profile(34, true, 80.5, heightCm = 180.0, waistCm = 95.0, nudgesOff = setOf("PEAK"), targetWake = LocalTime.of(7, 0)))
        val p = s.profile()!!
        assertEquals(180.0, p.heightCm!!, 0.0); assertEquals(95.0, p.waistCm!!, 0.0)
        assertEquals(setOf("PEAK"), p.nudgesOff); assertEquals(LocalTime.of(7, 0), p.targetWake)
    }

    @Test fun replaceCheckInDropsRecentTapsOnly() {
        s.addCheckIn(EnergyCheckIn(t(1000), 2)); s.addCheckIn(EnergyCheckIn(t(5000), 3)); s.addCheckIn(EnergyCheckIn(t(6000), 4))
        s.replaceCheckIn(EnergyCheckIn(t(7000), 5), t(5000))
        assertEquals(listOf(EnergyCheckIn(t(1000), 2), EnergyCheckIn(t(7000), 5)), s.checkIns(t(0)))
    }

    @Test fun emptyStore() {
        assertNull(s.profile()); assertTrue(s.doses(t(0)).isEmpty()); assertTrue(s.dailyPts().isEmpty())
        assertNull(s.takeRecoveryNote()); assertNull(s.nightCache()); assertNull(s.pastSyncedFrom())
    }

    @Test fun upsertReplacesById() {
        s.upsertSession(sess("a", 1000, 1)); s.upsertSession(sess("b", 2000, 2)); s.upsertSession(sess("a", 1000, 9))
        val all = s.sessions(t(0))
        assertEquals(2, all.size)
        assertEquals(9, all.first { it.id == "a" }.pts)
        s.deleteSession("a")
        assertEquals(listOf("b"), s.sessions(t(0)).map { it.id })
    }

    @Test fun strapHrRoundTripsAsTrueFalseOrUnknown() {
        s.upsertSession(sess("t", 1000).copy(strapHr = true))
        s.upsertSession(sess("f", 2000).copy(strapHr = false))
        s.upsertSession(sess("n", 3000))
        val by = s.sessions(t(0)).associate { it.id to it.strapHr }
        assertEquals(mapOf<String, Boolean?>("t" to true, "f" to false, "n" to null), by)
    }

    @Test fun fromFilters() {
        s.addDose(CaffeineDose(t(1000), 1.0)); s.addDose(CaffeineDose(t(2000), 2.0)); s.addDose(CaffeineDose(t(3000), 3.0))
        assertEquals(listOf(2.0, 3.0), s.doses(t(2000)).map { it.mg })
        s.addCheckIn(EnergyCheckIn(t(1000), 1)); s.addCheckIn(EnergyCheckIn(t(2000), 2))
        assertEquals(1, s.checkIns(t(1500)).size)
        s.upsertSession(sess("x", 1000)); s.upsertSession(sess("y", 3000))
        assertEquals(listOf("y"), s.sessions(t(2000)).map { it.id })
    }

    @Test fun dailyPtsOverwriteAndBatch() {
        val d = LocalDate.of(2026, 10, 1)
        s.saveDailyPts(d, 10); s.saveDailyPts(d, 250)
        s.saveDailyPts(mapOf(d.plusDays(1) to 0, d.plusDays(2) to 30))
        assertEquals(mapOf(d to 250, d.plusDays(1) to 0, d.plusDays(2) to 30), s.dailyPts())
    }

    @Test fun activityCorrectionsRoundTrip() {
        s.saveActivityOverride("zepp-1", Activity.TABLE_TENNIS); s.saveActivityOverride("zepp-2", Activity.WALK)
        s.saveActivityOverride("zepp-1", Activity.RUN)
        val z0 = HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 0)
        s.saveLearnedActivity(z0, Activity.TABLE_TENNIS)
        s.saveLearnedActivity(HcMappers.learnKey("com.sec.android.app.shealth", 0), Activity.STRENGTH)
        s.saveLearnedActivity(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 37), Activity.WALK)
        s.saveLearnedActivity(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 37), null)
        assertEquals(mapOf("zepp-1" to Activity.RUN, "zepp-2" to Activity.WALK), s.activityOverrides())
        assertEquals(mapOf(z0 to Activity.TABLE_TENNIS, HcMappers.learnKey("com.sec.android.app.shealth", 0) to Activity.STRENGTH), s.learnedActivities())
    }

    @Test fun nightCacheRoundTripKeepsNullSignals() {
        val c = NightCache(LocalDate.of(2026, 8, 20), LocalDate.of(2026, 10, 20), listOf(
            NightSignals(LocalDate.of(2026, 10, 19), 55.5, 52.0, null, 96.5, 420),
            NightSignals(LocalDate.of(2026, 10, 20), null, null, null, null, null)))
        s.saveNightCache(c)
        assertEquals(c, s.nightCache())
        val c2 = NightCache(c.from, c.to, listOf(c.nights[0]))
        s.saveNightCache(c2)
        assertEquals("a date dropped from the new cache is gone", c2, s.nightCache())
    }

    @Test fun saveHistoricalNightsNeverDeletesRowsOutsideWhatItWrites() {
        // a night cache first, as the live rolling sync would leave one
        s.saveNightCache(NightCache(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5),
            listOf(NightSignals(LocalDate.of(2026, 10, 3), 50.0, 51.0, 14.0, 97.0, 400))))
        // a historical row far outside that window
        s.saveHistoricalNights(listOf(NightSignals(LocalDate.of(2025, 1, 10), 40.0, 48.0, 13.0, 96.0, 390)))
        // writing another historical row elsewhere must not touch either of the above
        s.saveHistoricalNights(listOf(NightSignals(LocalDate.of(2025, 1, 20), 41.0, 49.0, 13.5, 96.5, 395)))
        val rows = db.dao().nightsBetween("0000-01-01", "9999-12-31")
        assertEquals(setOf("2025-01-10", "2025-01-20", "2026-10-03"), rows.map { it.date }.toSet())
        // the live rolling cache's bookkeeping is untouched
        assertEquals(NightCache(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5),
            listOf(NightSignals(LocalDate.of(2026, 10, 3), 50.0, 51.0, 14.0, 97.0, 400))), s.nightCache())
    }

    @Test fun historyBackfillResumePointRoundTrip() {
        assertNull(s.historyBackfillResumePoint())
        s.saveHistoryBackfillResumePoint(LocalDate.of(2025, 3, 1))
        assertEquals(LocalDate.of(2025, 3, 1), s.historyBackfillResumePoint())
        s.saveHistoryBackfillResumePoint(LocalDate.of(2024, 12, 15))
        assertEquals(LocalDate.of(2024, 12, 15), s.historyBackfillResumePoint())
    }

    @Test fun pastSyncedFromRoundTrip() {
        s.savePastSyncedFrom(LocalDate.of(2026, 7, 1))
        assertEquals(LocalDate.of(2026, 7, 1), s.pastSyncedFrom())
    }

    @Test fun removeDoseDropsOneMatch() {
        s.addDose(CaffeineDose(t(1000), 95.0)); s.addDose(CaffeineDose(t(1000), 95.0)); s.addDose(CaffeineDose(t(2000), 65.0))
        s.removeDose(CaffeineDose(t(1000), 95.0))
        assertEquals(listOf(CaffeineDose(t(1000), 95.0), CaffeineDose(t(2000), 65.0)), s.doses(t(0)))
        s.removeDose(CaffeineDose(t(2000), 80.0)); s.removeDose(CaffeineDose(t(3000), 65.0))
        assertEquals(2, s.doses(t(0)).size)
    }

    @Test fun recoveryNoteIsNullByDefault() { assertNull(s.takeRecoveryNote()) }

    @Test fun test_past_days_roundtrip() {
        val d = LocalDate.of(2026, 10, 20)
        val z = ActivitySession("z1", Activity.WALK, t(5000), t(9000), Source.ZEPP, 14, 79, "Walk", "n", HcMappers.ZEPP_PACKAGE)
        val sleep = SleepDay(d, SleepRecord(t(100), t(900), 400, listOf(StageSpan(t(100), t(500), Stage.DEEP))), emptyList(), 400, 3.5)
        val day = PastDay(d, listOf(z), sleep, 8000)
        s.savePastDays(listOf(day))
        assertEquals(mapOf(d to day), s.pastDays(d, d))
        assertEquals(PastDay(d, emptyList(), null, 8000).steps, s.pastDays(d, d)[d]!!.steps)
        s.savePastDays(listOf(PastDay(d, emptyList(), null, 8000)))
        assertEquals(mapOf(d to PastDay(d, emptyList(), null, 8000)), s.pastDays(d, d))
        assertTrue(s.pastDays(d.plusDays(1), d.plusDays(2)).isEmpty())
    }

    @Test fun pastDaysKeepStoredPoints() {
        val d = LocalDate.of(2026, 10, 20)
        s.saveDailyPts(d, 40)
        s.savePastDays(listOf(PastDay(d, emptyList(), null, 100)))
        assertEquals(mapOf(d to 40), s.dailyPts())
    }

    @Test fun test_synced_day_without_points_not_in_dailyPts() {
        val d = LocalDate.of(2026, 10, 20)
        s.savePastDays(listOf(PastDay(d, emptyList(), null, 100)))
        assertTrue(s.dailyPts().isEmpty())
    }

    @Test fun test_saveDailyPts_then_savePastDays_keeps_points() {
        val d = LocalDate.of(2026, 10, 20)
        s.saveDailyPts(d, 55)
        s.savePastDays(listOf(PastDay(d, emptyList(), null, 100)))
        assertEquals(55, s.dailyPts()[d])
    }

    @Test fun test_sync_token_null_clears() {
        assertNull(s.syncToken())
        s.saveSyncToken("a"); assertEquals("a", s.syncToken())
        s.saveSyncToken(null); assertNull(s.syncToken())
    }

    @Test fun waterRoundTripFilterAndRemove() {
        s.addWater(WaterEntry(t(3000), 500)); s.addWater(WaterEntry(t(1000), 250)); s.addWater(WaterEntry(t(1000), 250))
        assertEquals(listOf(250, 250, 500), s.water(t(0)).map { it.ml })
        assertEquals(listOf(WaterEntry(t(3000), 500)), s.water(t(2000)))
        s.removeWater(WaterEntry(t(1000), 250))
        assertEquals(listOf(WaterEntry(t(1000), 250), WaterEntry(t(3000), 500)), s.water(t(0)))
        s.removeWater(WaterEntry(t(1000), 300)) // different amount: nothing to remove
        assertEquals(2, s.water(t(0)).size)
    }

    @Test fun waterGoalRoundTrips() {
        s.saveProfile(Profile(34, true, 80.5, waterGoalMl = 2750))
        assertEquals(2750, s.profile()!!.waterGoalMl)
        s.saveProfile(Profile(34, true, 80.5))
        assertNull(s.profile()!!.waterGoalMl)
    }

    @Test fun missedNightsRoundTripInOrderAndReplacePerDate() {
        val d = LocalDate.of(2026, 10, 21)
        assertEquals(emptyList<MissedNight>(), s.missedNights(d.minusDays(60)))
        s.saveMissedNight(MissedNight(d, 0, false))
        s.saveMissedNight(MissedNight(d.minusDays(5), 210, true))
        assertEquals(listOf(MissedNight(d.minusDays(5), 210, true), MissedNight(d, 0, false)), s.missedNights(d.minusDays(60)))
        // only dates from the start on
        assertEquals(listOf(MissedNight(d, 0, false)), s.missedNights(d.minusDays(1)))
        // an answer replaces the guess for its date
        s.saveMissedNight(MissedNight(d, 90, true))
        assertEquals(listOf(MissedNight(d.minusDays(5), 210, true), MissedNight(d, 90, true)), s.missedNights(d.minusDays(60)))
    }

    @Test fun missedNightRowsThatNoLongerParseAreSkipped() {
        db.dao().putMissedNight(io.github.srejitk.elio.data.db.MissedNightRow("2026-10-21x", 0, false))
        s.saveMissedNight(MissedNight(LocalDate.of(2026, 10, 22), 0, false))
        assertEquals(listOf(LocalDate.of(2026, 10, 22)), s.missedNights(LocalDate.of(2026, 1, 1)).map { it.date })
    }

    @Test fun nightSavedBeforeZonesReadsOnTheClockItWasSleptOn() {
        val home = java.time.ZoneId.of("Asia/Kolkata")
        val night = SleepRecord(Instant.parse("2026-12-10T17:30:00Z"), Instant.parse("2026-12-11T01:30:00Z"), 450)
        val day = LocalDate.of(2026, 12, 11)
        s.savePastDays(listOf(PastDay(day, emptyList(), SleepDay(day, night, emptyList(), 450, 3.0))))
        assertEquals(night, s.pastDays(day, day)[day]!!.sleep!!.main) // no history yet: as saved
        s.saveZones(ZoneHistory.NONE.moved(Instant.parse("2026-12-12T00:00:00Z"), home)
            .moved(Instant.parse("2026-12-20T00:00:00Z"), java.time.ZoneId.of("Europe/London")))
        assertEquals(home, s.pastDays(day, day)[day]!!.sleep!!.main!!.zone)
    }
}
