package io.github.srejitk.elio.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.engine.EnergyCheckIn
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.MomentKind
import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.engine.MomentLabelRecord
import io.github.srejitk.elio.engine.Source
import io.github.srejitk.elio.engine.ZoneHistory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.Executors

/** Readiness 1.3: memory answers exactly as Room would, writes reach disk in order, and disk reads stay off main. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainSafeStoreTest {
    // like the app's database: main-thread queries are refused, so any Room call on main would throw
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ElioDatabase::class.java).build()
    private val room = RoomStore(db)
    private val bg = Executors.newSingleThreadExecutor()

    @After fun close() { bg.shutdownNow(); db.close() }

    private fun <T> offMain(f: () -> T): T = bg.submit<T> { f() }.get()
    private fun t(min: Long) = Instant.parse("2026-11-01T06:00:00Z").plusSeconds(min * 60)
    private val epoch = Instant.ofEpochMilli(0)

    private fun writeSomeOfEverything(s: Store) {
        s.saveProfile(Profile(34, false, 61.5, targetWake = LocalTime.of(6, 45, 30), nudgesOff = setOf("HYDRATE")))
        s.addDose(CaffeineDose(t(300), 63.5)); s.addDose(CaffeineDose(t(0), 95.0)); s.addDose(CaffeineDose(t(0), 95.0))
        s.removeDose(CaffeineDose(t(0), 95.0))
        s.addWater(WaterEntry(t(30), 250)); s.addWater(WaterEntry(t(30), 250)); s.addWater(WaterEntry(t(10), 300))
        s.removeWater(WaterEntry(t(30), 250))
        s.addCheckIn(EnergyCheckIn(t(100), 3)); s.replaceCheckIn(EnergyCheckIn(t(101), 4), t(90))
        s.upsertSession(ActivitySession("b", Activity.RUN, t(60), t(100), Source.ELIO, 320, hcTitle = "kept nowhere", strapHr = true))
        s.upsertSession(ActivitySession("a", Activity.WALK, t(20), null, Source.ELIO, 12))
        s.upsertSession(ActivitySession("b", Activity.RUN, t(60), t(110), Source.ELIO, 340))
        s.upsertSession(ActivitySession("c", Activity.OTHER, t(400), t(460), Source.OTHER, 90, hcType = 79, origin = "com.example"))
        s.deleteSession("c")
        s.saveDailyPts(LocalDate.of(2026, 10, 30), 410); s.saveDailyPts(mapOf(LocalDate.of(2026, 10, 31) to 520, LocalDate.of(2026, 10, 30) to 415))
        s.saveMomentLabel(MomentLabelRecord(t(5), t(15), MomentKind.STILL, MomentLabel.STRESSED))
        s.saveMomentLabel(MomentLabelRecord(t(5), t(16), MomentKind.STILL, MomentLabel.PRIVATE))
        s.saveMomentLabel(MomentLabelRecord(t(50), t(60), MomentKind.MOVING, MomentLabel.WALK)); s.deleteMomentLabel(t(50))
        s.saveHabits(LocalDate.of(2026, 10, 31), setOf(Habit.SCREENS, Habit.ALCOHOL)); s.saveHabits(LocalDate.of(2026, 10, 30), emptySet())
        s.saveHabits(LocalDate.of(2026, 10, 29), setOf(Habit.STRESS)); s.saveHabits(LocalDate.of(2026, 10, 29), null)
        s.saveMissedNight(MissedNight(LocalDate.of(2026, 10, 29), 0, true))
        s.saveActivityOverride("x", Activity.TABLE_TENNIS); s.saveLearnedActivity("k", Activity.RUN); s.saveLearnedActivity("k2", Activity.WALK)
        s.saveLearnedActivity("k2", null)
        s.savePastSyncedFrom(LocalDate.of(2026, 10, 1)); s.saveHistoryBackfillResumePoint(LocalDate.of(2026, 9, 1))
        s.saveLastWakeNotified(LocalDate.of(2026, 11, 1)); s.saveSyncToken("tok"); s.saveSyncedReads(setOf(OptionalRead.STEPS, OptionalRead.HRV)); s.saveLastSync(LastSync(SyncResult.DENIED, t(7)))
        s.saveZones(ZoneHistory.NONE.moved(t(0), ZoneId.of("Asia/Kolkata")).moved(t(9), ZoneId.of("Europe/London")))
        s.saveWeekFocus(WeekFocus(FocusTopic.COFFEE, LocalDate.of(2026, 10, 26)))
        s.savePlan(PlannedDay(LocalDate.of(2026, 6, 1), t(0), 700)) // dropped once the ones below are saved
        s.savePlan(PlannedDay(LocalDate.of(2026, 10, 30), t(-1500), 900)); s.savePlan(PlannedDay(LocalDate.of(2026, 10, 29), t(-3000), 850))
        s.savePlan(PlannedDay(LocalDate.of(2026, 10, 30), t(-1470).plusNanos(1_234), 880))
    }

    private fun reads(s: Store) = listOf(
        s.habitDays(),
        s.profile(), s.doses(epoch), s.doses(t(100)), s.water(epoch), s.checkIns(epoch), s.sessions(epoch), s.sessions(t(30)),
        s.dailyPts(), s.momentLabels(epoch), s.missedNights(LocalDate.of(2026, 1, 1)), s.activityOverrides(), s.learnedActivities(),
        s.pastSyncedFrom(), s.historyBackfillResumePoint(), s.lastWakeNotified(), s.syncToken(), s.syncedReads(), s.lastSync(), s.zones(), s.weekFocus(),
        s.plans(LocalDate.of(2026, 1, 1)), s.plans(LocalDate.of(2026, 10, 30)),
    )

    @Test fun memoryAnswersExactlyAsRoomDoes() {
        val s = MainSafeStore(room, strict = true)
        writeSomeOfEverything(s)
        val fromMemory = reads(s) // on the main thread: no disk involved
        s.flush()
        assertEquals(offMain { reads(room) }, fromMemory)
        // and a fresh store, loaded from that disk, agrees too
        assertEquals(fromMemory, reads(MainSafeStore(room)))
        // the profile is as Room keeps it (minutes only), not as it was handed in
        assertEquals(LocalTime.of(6, 45), s.profile()?.targetWake)
        assertNull(s.sessions(epoch).first { it.id == "b" }.hcTitle)
    }

    @Test fun aWriteIsReadableAtOnce() {
        val s = MainSafeStore(room)
        s.addDose(CaffeineDose(t(1), 80.0))
        assertEquals(listOf(CaffeineDose(t(1), 80.0)), s.doses(epoch))
    }

    @Test fun diskReadsSeeEveryWriteQueuedBeforeThem() {
        val s = MainSafeStore(room)
        val day = LocalDate.of(2026, 10, 30)
        s.saveDailyPts(day, 777)
        // savePastDays keeps the day's stored points; it must not run before the points reach disk
        offMain { s.savePastDays(listOf(PastDay(day, emptyList(), null, 5000, null))) }
        assertEquals(777, offMain { room.dailyPts() }[day])
        assertEquals(5000, offMain { s.pastDays(day, day) }[day]?.steps)
    }

    @Test fun strictModeRefusesADiskReadOnTheMainThread() {
        val s = MainSafeStore(room, strict = true)
        val e = assertThrows(IllegalStateException::class.java) { s.pastDays(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)) }
        assertTrue(e.message!!.contains("main thread"))
        // off the main thread it is fine
        assertEquals(emptyMap<LocalDate, PastDay>(), offMain { s.pastDays(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)) })
    }

    @Test fun importRefillsMemoryAndTheStartupNoteComesOnce() {
        val other = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ElioDatabase::class.java).build()
        try {
            val source = MainSafeStore(RoomStore(other))
            writeSomeOfEverything(source)
            val backup = offMain { source.exportBackup(0) }!!
            val s = MainSafeStore(room, startup = { "Couldn't read your old data." })
            offMain { s.importBackup(backup) }
            assertEquals(source.sessions(epoch), s.sessions(epoch))
            assertEquals(source.profile(), s.profile())
            assertEquals("Couldn't read your old data.", s.takeRecoveryNote())
            assertNull(s.takeRecoveryNote())
        } finally { other.close() }
    }
}
