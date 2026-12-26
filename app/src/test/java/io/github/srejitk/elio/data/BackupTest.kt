package io.github.srejitk.elio.data

import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.engine.EnergyCheckIn
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitDay
import io.github.srejitk.elio.engine.Source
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

/** Readiness 4.4: export and import of what only Elio holds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {
    private val dbs = mutableListOf<ElioDatabase>()
    private fun store(): Pair<ElioDatabase, RoomStore> {
        val db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }
        return db to RoomStore(db)
    }

    @After fun close() { dbs.forEach { it.close() } }

    private fun t(min: Long) = Instant.parse("2026-11-01T06:00:00Z").plusSeconds(min * 60)
    private val profile = Profile(34, false, 61.5, targetWake = LocalTime.of(6, 45), nudgesOff = setOf("HYDRATE"),
        waterGoalMl = 2600, drinks = listOf(Drink("Matcha", 70)), sounds = false, goalBed = LocalTime.of(23, 30))

    /** A phone with some of everything, written through the store the app uses. */
    private fun filled(): Pair<ElioDatabase, RoomStore> {
        val (db, s) = store()
        s.saveProfile(profile)
        s.saveHabits(LocalDate.of(2026, 10, 30), setOf(Habit.LATE_MEAL)); s.saveHabits(LocalDate.of(2026, 10, 31), emptySet())
        s.addDose(CaffeineDose(t(0), 95.0)); s.addDose(CaffeineDose(t(300), 63.5))
        s.addWater(WaterEntry(t(30), 250)); s.addWater(WaterEntry(t(30), 250)) // the same glass twice is two glasses
        s.addCheckIn(EnergyCheckIn(t(120), 4))
        s.upsertSession(ActivitySession("own", Activity.RUN, t(60), t(100), Source.ELIO, 320, activeSec = 2400, strapHr = true))
        s.upsertSession(ActivitySession("hc1", Activity.OTHER, t(400), t(460), Source.OTHER, 90, hcType = 79, origin = "com.example.fit"))
        s.upsertSession(ActivitySession("live", Activity.WALK, t(500), null, Source.ELIO, 12))
        s.saveActivityOverride("hc1", Activity.TABLE_TENNIS)
        s.saveLearnedActivity("com.example.fit:79", Activity.TABLE_TENNIS)
        s.saveMissedNight(MissedNight(LocalDate.of(2026, 10, 30), 0, true))
        s.savePlan(PlannedDay(LocalDate.of(2026, 10, 30), t(-1500), 900)); s.savePlan(PlannedDay(LocalDate.of(2026, 10, 31), t(-60), 850))
        return db to s
    }

    private fun rows(db: ElioDatabase) = db.dao().let { d ->
        listOf(
            d.profile()?.json,
            d.syncValue(HabitRows.KEY),
            d.dosesSince(Long.MIN_VALUE).map { it.at to it.mg },
            d.waterSince(Long.MIN_VALUE).map { it.at to it.ml },
            d.checkInsSince(Long.MIN_VALUE).map { it.at to it.rating },
            d.sessions(),
            d.overrides().sortedBy { it.sessionId },
            d.learnedOrigins().sortedBy { it.key },
            d.missedNightsFrom(""),
            d.syncValue("plans"),
        )
    }

    @Test fun roundTripRestoresIdenticalRows() {
        val (from, a) = filled()
        val text = a.exportBackup(t(600).toEpochMilli())
        val (to, b) = store()
        val r = b.importBackup(text)
        assertEquals(rows(from), rows(to))
        // and the store reads them back the same way
        assertEquals(a.profile(), b.profile())
        assertEquals(a.sessions(Instant.EPOCH), b.sessions(Instant.EPOCH))
        assertEquals(a.water(Instant.EPOCH), b.water(Instant.EPOCH))
        assertEquals(a.activityOverrides(), b.activityOverrides())
        assertEquals(3, r.sessions); assertEquals(2, r.doses); assertEquals(2, r.water); assertEquals(1, r.checkIns)
        assertEquals(0, r.skipped); assertTrue(r.profile)
    }

    @Test fun importingTwiceChangesNothing() {
        val (_, a) = filled()
        val text = a.exportBackup(0)
        val (to, b) = store()
        b.importBackup(text)
        val once = rows(to)
        val again = b.importBackup(text)
        assertEquals(once, rows(to))
        assertEquals(0, again.sessions + again.doses + again.water + again.checkIns + again.other)
        assertTrue(again.skipped > 0)
    }

    @Test fun importAddsToWhatIsHereAndDeletesNothing() {
        val (_, a) = filled()
        val text = a.exportBackup(0)
        val (_, b) = store()
        // the new phone already has a day of its own, and a different edit of one session
        b.addDose(CaffeineDose(t(2000), 80.0))
        b.upsertSession(ActivitySession("own", Activity.RUN, t(60), t(110), Source.ELIO, 999))
        b.saveHabits(LocalDate.of(2026, 10, 30), emptySet())
        b.importBackup(text)
        // the phone's own answer for a day wins
        assertEquals(listOf(HabitDay(LocalDate.of(2026, 10, 30), emptySet()), HabitDay(LocalDate.of(2026, 10, 31), emptySet())), b.habitDays())
        assertEquals(listOf(95.0, 63.5, 80.0), b.doses(Instant.EPOCH).map { it.mg })
        // a session already here keeps the phone's version
        assertEquals(999, b.sessions(Instant.EPOCH).first { it.id == "own" }.pts)
        assertEquals(3, b.sessions(Instant.EPOCH).size)
    }

    @Test fun aBackupUnderTheEarlierNameImports() {
        val (from, a) = filled()
        val text = a.exportBackup(0)!!.replace("\"app\": \"elio\"", "\"app\": \"helio\"").replace("\"source\": \"ELIO\"", "\"source\": \"HELIO\"")
        assertTrue(text.contains("\"HELIO\"") && !text.contains("\"ELIO\""))
        val (to, b) = store()
        b.importBackup(text)
        assertEquals(rows(from), rows(to))
        assertEquals(a.sessions(Instant.EPOCH), b.sessions(Instant.EPOCH))
    }

    @Test fun notABackupSaysSo() {
        val (_, s) = store()
        assertEquals("That file isn't an Elio backup.", assertThrows(BackupException::class.java) { s.importBackup("{\"hello\":1}") }.message)
        assertEquals("That file isn't an Elio backup.", assertThrows(BackupException::class.java) { s.importBackup("not json") }.message)
        assertEquals("That file isn't an Elio backup.",
            assertThrows(BackupException::class.java) { s.importBackup("{\"app\":\"other\",\"exportedAtMs\":0}") }.message)
        assertTrue(assertThrows(BackupException::class.java) { s.importBackup("{\"app\":\"elio\",\"format\":99,\"exportedAtMs\":0}") }
            .message!!.startsWith("This backup is from a newer Elio."))
        assertNull(s.profile())
    }

    @Test fun anUnreadableProfileDoesNotReplaceTheOneHere() {
        val (_, s) = store()
        s.saveProfile(profile)
        val r = s.importBackup("{\"app\":\"elio\",\"format\":1,\"exportedAtMs\":0,\"profile\":\"{broken\"}")
        assertEquals(profile, s.profile())
        assertEquals(false, r.profile)
        assertEquals("Nothing new to restore.", r.summary)
    }

    @Test fun summaryReadsPlainly() {
        assertEquals("Restored 30 sessions, 12 drinks and 4 water entries, and your settings. 3 were already here.",
            BackupResult(12, 4, 0, 30, 0, 3, true).summary)
        assertEquals("Restored 1 session.", BackupResult(0, 0, 0, 1, 0, 0, false).summary)
        assertEquals("Restored 1 water entry and 2 check-ins. 1 was already here.", BackupResult(0, 1, 2, 0, 0, 1, false).summary)
    }

    @Test fun readCappedStopsAtTheLimit() {
        assertEquals("abc", String(io.github.srejitk.elio.readCapped("abc".byteInputStream(), 3)!!))
        assertNull(io.github.srejitk.elio.readCapped(ByteArray(200_000).inputStream(), 100_000))
    }
}
