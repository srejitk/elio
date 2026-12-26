package io.github.srejitk.elio.data

import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LegacyImporterTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var db: ElioDatabase
    private lateinit var store: RoomStore
    private fun file() = File(tmp.root, "elio.json")
    private fun t(ms: Long) = Instant.ofEpochMilli(ms)

    @Before fun setUp() { db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()); store = RoomStore(db) }

    @After fun tearDown() { db.close() }

    private val full = """{"profile":{"age":34,"male":true,"weightKg":80.5,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"DARK"},
        "doses":[{"at":1000,"mg":95.0},{"at":2000,"mg":65.0}],"checkIns":[{"at":3000,"rating":4}],
        "sessions":[{"id":"s1","activity":"RUN","start":4000,"end":5000,"source":"ELIO","pts":12}],
        "dailyPts":{"2026-10-20":55},"activityOverrides":{"z1":"WALK"},
        "learnedByOrigin":{"com.strava#37":"WALK"},
        "pastSyncedFrom":"2026-07-01","nightCache":{"from":"2026-08-01","to":"2026-10-01","nights":[{"date":"2026-09-01","hrvMs":50.0}]}}"""

    @Test fun test_full_file_imported() {
        file().writeText(full)
        assertNull(LegacyImporter(file(), store).run())
        assertEquals(34, store.profile()!!.age)
        assertEquals(listOf(CaffeineDose(t(1000), 95.0), CaffeineDose(t(2000), 65.0)), store.doses(t(0)))
        assertEquals(listOf(EnergyCheckIn(t(3000), 4)), store.checkIns(t(0)))
        assertEquals(listOf(ActivitySession("s1", Activity.RUN, t(4000), t(5000), Source.ELIO, 12)), store.sessions(t(0)))
        assertEquals(mapOf(LocalDate.of(2026, 10, 20) to 55), store.dailyPts())
        assertEquals(mapOf("z1" to Activity.WALK), store.activityOverrides())
        assertEquals(mapOf("com.strava#37" to Activity.WALK), store.learnedActivities())
        assertNull(store.nightCache()); assertNull(store.pastSyncedFrom())
        assertFalse(file().exists())
        assertTrue(File(tmp.root, "elio.json.bak").exists())
    }

    @Test fun test_corrupt_file_untouched_note() {
        file().writeText("{not json")
        val note = LegacyImporter(file(), store).run()
        assertNotNull(note)
        assertEquals("{not json", File(tmp.root, "elio.json.corrupt").readText())
        assertFalse(File(tmp.root, "elio.json.bak").exists())
        assertNull(store.profile()); assertTrue(store.doses(t(0)).isEmpty()); assertTrue(store.dailyPts().isEmpty())
    }

    @Test fun test_no_file_noop() {
        assertNull(LegacyImporter(file(), store).run())
        assertTrue(tmp.root.list()!!.isEmpty())
    }

    @Test fun test_rerun_after_import_noop() {
        file().writeText(full)
        LegacyImporter(file(), store).run()
        assertNull(LegacyImporter(file(), store).run())
        assertEquals(2, store.doses(t(0)).size)
        assertTrue(File(tmp.root, "elio.json.bak").exists())
    }

    @Test fun test_retry_after_partial_import_does_not_double() {
        file().writeText(full)
        store.addDose(CaffeineDose(t(1000), 95.0)) // as if an earlier run died after one write
        LegacyImporter(file(), store).run()
        assertEquals(listOf(CaffeineDose(t(1000), 95.0), CaffeineDose(t(2000), 65.0)), store.doses(t(0)))
    }

    @Test fun test_legacy_int_keys_dropped() {
        file().writeText("""{"learnedActivities":{"5":"RUN"},"learnedByOrigin":{"com.strava#37":"WALK"}}""")
        LegacyImporter(file(), store).run()
        assertEquals(mapOf("com.strava#37" to Activity.WALK), store.learnedActivities())
    }
}
