package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import java.time.LocalDate

class JsonStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun file() = File(tmp.root, "elio.json")
    private fun t(ms: Long) = Instant.ofEpochMilli(ms)
    private fun sess(id: String, start: Long, pts: Int = 0) =
        ActivitySession(id, Activity.RUN, t(start), t(start + 1000), Source.ELIO, pts)

    @Test fun roundTripAcrossInstances() {
        val a = JsonStore(file())
        val p = Profile(34, true, 80.5, 6.0, false, ThemePref.DARK)
        a.saveProfile(p)
        a.addDose(CaffeineDose(t(1000), 95.0))
        a.addCheckIn(EnergyCheckIn(t(2000), 4))
        a.upsertSession(ActivitySession("s1", Activity.TABLE_TENNIS, t(3000), null, Source.ELIO, 12))
        a.saveDailyPts(LocalDate.of(2026, 10, 21), 77)
        val b = JsonStore(file())
        // the file is from before the general defaults, whatever wrote it
        assertEquals(p.copy(drinks = ORIGINAL_DRINKS, defaults = Defaults.ORIGINAL), b.profile())
        assertEquals(listOf(CaffeineDose(t(1000), 95.0)), b.doses(t(0)))
        assertEquals(listOf(EnergyCheckIn(t(2000), 4)), b.checkIns(t(0)))
        assertEquals(listOf(ActivitySession("s1", Activity.TABLE_TENNIS, t(3000), null, Source.ELIO, 12)), b.sessions(t(0)))
        assertEquals(mapOf(LocalDate.of(2026, 10, 21) to 77), b.dailyPts())
    }

    @Test fun strapHrRoundTripsAndOldFilesReadAsUnknown() {
        val a = JsonStore(file())
        a.upsertSession(sess("t", 1000).copy(strapHr = true))
        a.upsertSession(sess("f", 2000).copy(strapHr = false))
        a.upsertSession(sess("n", 3000))
        assertEquals(mapOf<String, Boolean?>("t" to true, "f" to false, "n" to null),
            JsonStore(file()).sessions(t(0)).associate { it.id to it.strapHr })
        file().writeText("""{"sessions":[{"id":"old","activity":"RUN","start":1000,"end":2000,"source":"ELIO","pts":5}]}""")
        assertNull(JsonStore(file()).sessions(t(0)).single().strapHr)
    }

    @Test fun bodyFieldsRoundTrip() {
        JsonStore(file()).saveProfile(Profile(34, true, 80.5, heightCm = 180.0, waistCm = 95.0, nudgesOff = setOf("PEAK")))
        val p = JsonStore(file()).profile()!!
        assertEquals(180.0, p.heightCm!!, 0.0); assertEquals(95.0, p.waistCm!!, 0.0)
        assertEquals(setOf("PEAK"), p.nudgesOff)
    }

    @Test fun oldJsonDefaults() {
        file().writeText("""{"profile":{"age":34,"male":true,"weightKg":80.5,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}}""")
        val p = JsonStore(file()).profile()!!
        assertNull(p.heightCm); assertNull(p.waistCm); assertTrue(p.nudgesOff.isEmpty())
    }

    @Test fun targetWakeRoundTrip() {
        JsonStore(file()).saveProfile(Profile(34, true, 80.5, targetWake = java.time.LocalTime.of(7, 0)))
        assertEquals(java.time.LocalTime.of(7, 0), JsonStore(file()).profile()!!.targetWake)
    }

    @Test fun oldJsonNoTargetWake() {
        file().writeText("""{"profile":{"age":30,"male":true,"weightKg":70.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}}""")
        assertNull(JsonStore(file()).profile()!!.targetWake)
    }

    @Test fun replaceCheckInDropsRecentTapsOnly() {
        val s = JsonStore(file())
        s.addCheckIn(EnergyCheckIn(t(1000), 2))
        s.addCheckIn(EnergyCheckIn(t(5000), 3))
        s.addCheckIn(EnergyCheckIn(t(6000), 4))
        s.replaceCheckIn(EnergyCheckIn(t(7000), 5), t(5000))
        assertEquals(listOf(EnergyCheckIn(t(1000), 2), EnergyCheckIn(t(7000), 5)), JsonStore(file()).checkIns(t(0)))
    }

    @Test fun emptyWhenNoFile() {
        val s = JsonStore(file())
        assertNull(s.profile()); assertTrue(s.doses(t(0)).isEmpty()); assertTrue(s.dailyPts().isEmpty())
    }

    @Test fun corruptFileStartsEmpty() {
        file().writeText("{not json")
        val s = JsonStore(file())
        assertNull(s.profile())
        s.addDose(CaffeineDose(t(5), 65.0))
        assertEquals(1, JsonStore(file()).doses(t(0)).size)
    }

    @Test fun atomicWrite() {
        val s = JsonStore(file())
        s.addDose(CaffeineDose(t(5), 65.0))
        assertTrue(file().exists())
        assertEquals(listOf("elio.json"), tmp.root.list()!!.toList())
    }

    @Test fun upsertReplacesById() {
        val s = JsonStore(file())
        s.upsertSession(sess("a", 1000, 1)); s.upsertSession(sess("b", 2000, 2))
        s.upsertSession(sess("a", 1000, 9))
        val all = s.sessions(t(0))
        assertEquals(2, all.size)
        assertEquals(9, all.first { it.id == "a" }.pts)
        s.deleteSession("a")
        assertEquals(listOf("b"), s.sessions(t(0)).map { it.id })
    }

    @Test fun dosesFromFilter() {
        val s = JsonStore(file())
        s.addDose(CaffeineDose(t(1000), 1.0)); s.addDose(CaffeineDose(t(2000), 2.0)); s.addDose(CaffeineDose(t(3000), 3.0))
        assertEquals(listOf(2.0, 3.0), s.doses(t(2000)).map { it.mg })
        s.addCheckIn(EnergyCheckIn(t(1000), 1)); s.addCheckIn(EnergyCheckIn(t(2000), 2))
        assertEquals(1, s.checkIns(t(1500)).size)
        s.upsertSession(sess("x", 1000)); s.upsertSession(sess("y", 3000))
        assertEquals(listOf("y"), s.sessions(t(2000)).map { it.id })
    }

    @Test fun saveDailyPtsOverwritesDate() {
        val s = JsonStore(file()); val d = LocalDate.of(2026, 10, 21)
        s.saveDailyPts(d, 10); s.saveDailyPts(d, 20)
        assertEquals(mapOf(d to 20), s.dailyPts())
    }

    @Test fun corruptFileIsKeptAside() {
        file().writeText("{not json")
        val a = JsonStore(file())
        assertNull(a.profile())
        a.saveDailyPts(LocalDate.of(2026, 10, 21), 5)
        assertEquals("{not json", File(tmp.root, "elio.json.corrupt").readText())
        assertEquals(5, JsonStore(file()).dailyPts().values.single())
    }

    @Test fun dailyPtsOverwriteAndPersist() {
        val a = JsonStore(file())
        val d = LocalDate.of(2026, 10, 1)
        a.saveDailyPts(d, 10)
        a.saveDailyPts(d, 250)
        a.saveDailyPts(mapOf(d.plusDays(1) to 0, d.plusDays(2) to 30))
        assertEquals(mapOf(d to 250, d.plusDays(1) to 0, d.plusDays(2) to 30), JsonStore(file()).dailyPts())
    }

    @Test fun activityCorrectionsRoundTrip() {
        val a = JsonStore(file())
        a.saveActivityOverride("zepp-1", Activity.TABLE_TENNIS)
        a.saveActivityOverride("zepp-2", Activity.WALK)
        a.saveActivityOverride("zepp-1", Activity.RUN)
        a.saveLearnedActivity(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 0), Activity.TABLE_TENNIS)
        a.saveLearnedActivity(HcMappers.learnKey("com.sec.android.app.shealth", 0), Activity.STRENGTH)
        a.saveLearnedActivity(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 37), Activity.WALK)
        a.saveLearnedActivity(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 37), null)
        val b = JsonStore(file())
        assertEquals(mapOf("zepp-1" to Activity.RUN, "zepp-2" to Activity.WALK), b.activityOverrides())
        assertEquals(
            mapOf(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 0) to Activity.TABLE_TENNIS,
                HcMappers.learnKey("com.sec.android.app.shealth", 0) to Activity.STRENGTH),
            b.learnedActivities(),
        )
    }

    @Test fun oldTypeOnlyLearnedKeysReadAsZepp() {
        // written before learned activities were keyed by app: type-only keys, all from Zepp
        file().writeText("""{"learnedActivities":{"0":"TABLE_TENNIS","37":"WALK"}}""")
        val s = JsonStore(file())
        val zepp0 = HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 0)
        val zepp37 = HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 37)
        assertEquals(mapOf(zepp0 to Activity.TABLE_TENNIS, zepp37 to Activity.WALK), s.learnedActivities())
        // relearning and forgetting a Zepp type replaces the old entry; another app's same type is separate
        s.saveLearnedActivity(zepp0, Activity.RUN)
        s.saveLearnedActivity(zepp37, null)
        s.saveLearnedActivity(HcMappers.learnKey("com.strava", 37), Activity.WALK)
        assertEquals(
            mapOf(zepp0 to Activity.RUN, HcMappers.learnKey("com.strava", 37) to Activity.WALK),
            JsonStore(file()).learnedActivities(),
        )
    }

    @Test fun oldFileWithoutCorrectionsLoads() {
        file().writeText(
            """{"profile":{"age":40,"male":true,"weightKg":75.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"},""" +
                """"sessions":[{"id":"s1","activity":"RUN","start":3000,"source":"ELIO","pts":12}],"dailyPts":{"2026-10-21":77}}"""
        )
        val s = JsonStore(file())
        assertEquals(40, s.profile()!!.age)
        assertEquals(1, s.sessions(t(0)).size)
        assertEquals(mapOf(LocalDate.of(2026, 10, 21) to 77), s.dailyPts())
        assertTrue(s.activityOverrides().isEmpty())
        assertTrue(s.learnedActivities().isEmpty())
        s.saveLearnedActivity(HcMappers.learnKey(HcMappers.ZEPP_PACKAGE, 0), Activity.TABLE_TENNIS)
        assertEquals(mapOf(LocalDate.of(2026, 10, 21) to 77), JsonStore(file()).dailyPts())
    }

    @Test fun nightCacheRoundTripKeepsNullSignals() {
        val c = NightCache(
            LocalDate.of(2026, 8, 20), LocalDate.of(2026, 10, 20),
            listOf(NightSignals(LocalDate.of(2026, 10, 19), 55.5, 52.0, null, 96.5, 420), NightSignals(LocalDate.of(2026, 10, 20), null, null, null, null, null)),
        )
        JsonStore(file()).saveNightCache(c)
        assertEquals(c, JsonStore(file()).nightCache())
    }

    @Test fun oldFileWithoutNightCacheLoads() {
        file().writeText("""{"profile":{"age":40,"male":true,"weightKg":75.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"},"dailyPts":{"2026-10-21":77}}""")
        val s = JsonStore(file())
        assertNull(s.nightCache())
        assertEquals(40, s.profile()!!.age)
        s.saveNightCache(NightCache(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 2), emptyList()))
        assertEquals(mapOf(LocalDate.of(2026, 10, 21) to 77), JsonStore(file()).dailyPts())
    }

    @Test fun removeDoseDropsOneMatchAndPersists() {
        val a = JsonStore(file())
        a.addDose(CaffeineDose(t(1000), 95.0)); a.addDose(CaffeineDose(t(1000), 95.0)); a.addDose(CaffeineDose(t(2000), 65.0))
        a.removeDose(CaffeineDose(t(1000), 95.0))
        assertEquals(listOf(CaffeineDose(t(1000), 95.0), CaffeineDose(t(2000), 65.0)), JsonStore(file()).doses(t(0)))
        a.removeDose(CaffeineDose(t(2000), 80.0)) // different amount: nothing to remove
        a.removeDose(CaffeineDose(t(3000), 65.0)) // different time
        assertEquals(2, JsonStore(file()).doses(t(0)).size)
    }

    @Test fun waterRoundTripsAndRemovesOneMatch() {
        val a = JsonStore(file())
        a.addWater(WaterEntry(t(2000), 500)); a.addWater(WaterEntry(t(1000), 250)); a.addWater(WaterEntry(t(1000), 250))
        assertEquals(listOf(250, 250, 500), JsonStore(file()).water(t(0)).map { it.ml })
        assertEquals(listOf(WaterEntry(t(2000), 500)), JsonStore(file()).water(t(1500)))
        a.removeWater(WaterEntry(t(1000), 250))
        a.removeWater(WaterEntry(t(1000), 300))
        assertEquals(listOf(WaterEntry(t(1000), 250), WaterEntry(t(2000), 500)), JsonStore(file()).water(t(0)))
    }

    @Test fun waterGoalRoundTripsAndOldFilesHaveNone() {
        val a = JsonStore(file())
        a.saveProfile(Profile(34, true, 80.5, waterGoalMl = 2750))
        assertEquals(2750, JsonStore(file()).profile()!!.waterGoalMl)
        file().writeText("""{"profile":{"age":30,"male":true,"weightKg":70.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}}""")
        val old = JsonStore(file())
        assertNull(old.profile()!!.waterGoalMl); assertTrue(old.water(t(0)).isEmpty())
        // an older file has no threshold and reads as the usual 40 mg; a saved one comes back as saved
        assertEquals(40, old.profile()!!.caffeineThresholdMg)
        assertEquals(45, old.profile()!!.windDownLeadMin); assertNull(old.profile()!!.windDownAction)
        old.saveProfile(old.profile()!!.copy(windDownLeadMin = 60, windDownAction = "READ"))
        assertEquals(60, JsonStore(file()).profile()!!.windDownLeadMin)
        assertEquals("READ", JsonStore(file()).profile()!!.windDownAction)
        old.saveProfile(old.profile()!!.copy(caffeineThresholdMg = 30))
        assertEquals(30, JsonStore(file()).profile()!!.caffeineThresholdMg)
    }
}
