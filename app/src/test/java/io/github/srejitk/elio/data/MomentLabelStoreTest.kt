package io.github.srejitk.elio.data

import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.MomentKind
import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.engine.MomentLabelRecord
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MomentLabelStoreTest {
    private val dbs = mutableListOf<ElioDatabase>()
    private fun store(): RoomStore {
        val db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }
        return RoomStore(db)
    }

    @After fun close() { dbs.forEach { it.close() } }

    private fun t(min: Long) = Instant.parse("2026-11-01T06:00:00Z").plusSeconds(min * 60)

    @Test fun save_and_read_back_from_a_time() {
        val s = store()
        val r = MomentLabelRecord(t(0), t(20), MomentKind.STILL, MomentLabel.STRESSED)
        s.saveMomentLabel(r)
        s.saveMomentLabel(MomentLabelRecord(t(-60), t(-40), MomentKind.MOVING, MomentLabel.WALK))
        assertEquals(listOf(r), s.momentLabels(t(-10)))
    }

    @Test fun same_start_replaces_and_delete_removes() {
        val s = store()
        s.saveMomentLabel(MomentLabelRecord(t(0), t(20), MomentKind.STILL, MomentLabel.STRESSED))
        s.saveMomentLabel(MomentLabelRecord(t(0), t(20), MomentKind.STILL, MomentLabel.WALK))
        assertEquals(listOf(MomentLabel.WALK), s.momentLabels(t(-1)).map { it.label })
        s.deleteMomentLabel(t(0))
        assertTrue(s.momentLabels(t(-1)).isEmpty())
    }

    @Test fun profile_evening_review_default_true() {
        val s = store()
        // a v4 profile row has no eveningReview key
        s.saveProfile(Profile(30, true, 70.0))
        assertTrue(s.profile()!!.eveningReview)
        s.saveProfile(Profile(30, true, 70.0, eveningReview = false))
        assertEquals(false, s.profile()!!.eveningReview)
    }

    @Test fun v4_profile_json_without_key_reads_true() {
        val db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }
        db.dao().putProfile(io.github.srejitk.elio.data.db.ProfileRow(1,
            """{"age":30,"male":true,"weightKg":70.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}"""))
        assertTrue(RoomStore(db).profile()!!.eveningReview)
    }

    @Test fun migration_4_5_keeps_rows() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ApplicationProvider.getApplicationContext())
                .name(null).callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }).build(),
        )
        val old = helper.writableDatabase
        old.execSQL("CREATE TABLE IF NOT EXISTS `profile` (`id` INTEGER NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`id`))")
        old.execSQL("INSERT INTO `profile` VALUES (1, '{}')")
        ElioDatabase.MIGRATION_4_5.migrate(old)
        old.query("SELECT json FROM `profile`").use { c -> assertTrue(c.moveToFirst()); assertEquals("{}", c.getString(0)) }
        old.query("SELECT COUNT(*) FROM `moment_label`").use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        old.query("PRAGMA table_info(`moment_label`)").use { c ->
            val names = generateSequence { if (c.moveToNext()) c.getString(1) else null }.toList()
            assertEquals(listOf("startMs", "endMs", "kind", "label"), names)
        }
        assertEquals(4, ElioDatabase.MIGRATION_4_5.startVersion); assertEquals(5, ElioDatabase.MIGRATION_4_5.endVersion)
        helper.close()
    }

    @Test fun backup_round_trip_labels() {
        val a = store(); val b = store()
        a.saveMomentLabel(MomentLabelRecord(t(0), t(20), MomentKind.ACTIVE, MomentLabel.WORKOUT))
        a.saveMomentLabel(MomentLabelRecord(t(60), t(75), MomentKind.STILL, MomentLabel.PRIVATE))
        b.importBackup(a.exportBackup(0L))
        assertEquals(a.momentLabels(t(-1000)), b.momentLabels(t(-1000)))
        assertEquals(2, b.momentLabels(t(-1000)).size)
        b.importBackup(a.exportBackup(0L)) // twice changes nothing
        assertEquals(2, b.momentLabels(t(-1000)).size)
    }

    @Test fun backup_v1_without_labels_imports() {
        val s = store()
        s.importBackup("""{"app":"elio","format":1,"exportedAtMs":0,"water":[{"at":1,"ml":250}]}""")
        assertTrue(s.momentLabels(t(-1000)).isEmpty())
        assertEquals(1, s.water(Instant.EPOCH).size)
    }
}
