package io.github.srejitk.elio.data.db

import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ElioDatabaseTest {
    private lateinit var db: ElioDatabase

    @Before fun setUp() { db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()) }

    @After fun tearDown() { db.close() }

    @Test fun test_dose_roundtrip() {
        db.dao().putDose(DoseRow(1000L, 95.0))
        assertEquals(listOf(1000L to 95.0), db.dao().dosesSince(0L).map { it.at to it.mg })
    }

    @Test fun test_day_upsert_replaces() {
        db.dao().putDay(DayRow("2026-10-20", 40.0, null, null))
        db.dao().putDay(DayRow("2026-10-20", 55.0, null, null))
        assertEquals(55.0, db.dao().day("2026-10-20")!!.pts!!, 0.0)
    }

    @Test fun test_night_range_inclusive() {
        db.dao().putNight(NightRow("2026-10-18", 50.0, 55.0, null, null, 420, true))
        db.dao().putNight(NightRow("2026-10-20", 52.0, 54.0, null, null, 430, false))
        db.dao().putNight(NightRow("2026-10-25", 52.0, 54.0, null, null, 430, false))
        assertEquals(listOf("2026-10-18", "2026-10-20"), db.dao().nightsBetween("2026-10-18", "2026-10-20").map { it.date })
    }

    @Test fun test_water_roundtrip_and_remove_one() {
        db.dao().putWater(WaterRow(1000L, 250))
        db.dao().putWater(WaterRow(1000L, 250))
        db.dao().deleteOneWater(1000L, 250)
        assertEquals(listOf(1000L to 250), db.dao().waterSince(0L).map { it.at to it.ml })
    }

    private fun columns(sql: androidx.sqlite.db.SupportSQLiteDatabase): List<List<String>> =
        sql.query("PRAGMA table_info(`water`)").use { c ->
            generateSequence { if (c.moveToNext()) (1..5).map { c.getString(it) } else null }.toList()
        }

    @Test fun test_migration_1_2_adds_water_table_as_room_expects() {
        // what Room itself creates for version 2
        val expected = columns(db.openHelper.writableDatabase)
        assertEquals(3, expected.size)
        // version 1 had no water table; the migration alone must produce the same one
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ApplicationProvider.getApplicationContext())
                .name(null).callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }).build(),
        )
        val old = helper.writableDatabase
        ElioDatabase.MIGRATION_1_2.migrate(old)
        assertEquals(expected, columns(old))
        helper.close()
    }

    @Test fun test_migration_range_is_1_to_2() {
        assertEquals(1, ElioDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, ElioDatabase.MIGRATION_1_2.endVersion)
    }

    private fun sessionColumns(sql: androidx.sqlite.db.SupportSQLiteDatabase): List<List<String?>> =
        sql.query("PRAGMA table_info(`session`)").use { c ->
            generateSequence { if (c.moveToNext()) listOf(c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5)) else null }.toList()
        }

    @Test fun test_migration_2_3_adds_nullable_strap_flag_as_room_expects() {
        // what Room itself creates for version 3
        val expected = sessionColumns(db.openHelper.writableDatabase)
        assertEquals(listOf("id", "activity", "start", "end", "source", "pts", "hcType", "origin", "activeSec", "strapHr"), expected.map { it[0] })
        // version 2's session table, with a session already saved in it
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ApplicationProvider.getApplicationContext())
                .name(null).callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }).build(),
        )
        val old = helper.writableDatabase
        old.execSQL(
            "CREATE TABLE IF NOT EXISTS `session` (`id` TEXT NOT NULL, `activity` TEXT NOT NULL, `start` INTEGER NOT NULL, " +
                "`end` INTEGER NOT NULL, `source` TEXT NOT NULL, `pts` REAL NOT NULL, `hcType` INTEGER, `origin` TEXT, " +
                "`activeSec` INTEGER, PRIMARY KEY(`id`))",
        )
        old.execSQL("INSERT INTO `session` VALUES ('s1', 'WALK', 1000, 2000, 'ELIO', 12.0, NULL, NULL, NULL)")
        ElioDatabase.MIGRATION_2_3.migrate(old)
        assertEquals(expected, sessionColumns(old))
        // the saved session survives, and its strap flag is unknown
        old.query("SELECT id, pts, strapHr FROM `session`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("s1", c.getString(0))
            assertEquals(12.0, c.getDouble(1), 0.0)
            assertTrue(c.isNull(2))
        }
        helper.close()
    }

    @Test fun test_migration_range_is_2_to_3() {
        assertEquals(2, ElioDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, ElioDatabase.MIGRATION_2_3.endVersion)
    }

    private fun missedColumns(sql: androidx.sqlite.db.SupportSQLiteDatabase): List<List<String?>> =
        sql.query("PRAGMA table_info(`missed_night`)").use { c ->
            generateSequence { if (c.moveToNext()) (1..5).map { c.getString(it) } else null }.toList()
        }

    @Test fun test_migration_3_4_adds_missed_night_table_as_room_expects() {
        // what Room itself creates for version 4
        val expected = missedColumns(db.openHelper.writableDatabase)
        assertEquals(listOf("date", "asleepMin", "confirmed"), expected.map { it[0] })
        // version 3 had no such table, but did have the others: the migration alone must add exactly this one
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ApplicationProvider.getApplicationContext())
                .name(null).callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }).build(),
        )
        val old = helper.writableDatabase
        old.execSQL("CREATE TABLE IF NOT EXISTS `water` (`at` INTEGER NOT NULL, `ml` INTEGER NOT NULL, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)")
        old.execSQL("INSERT INTO `water` (`at`, `ml`) VALUES (1000, 250)")
        ElioDatabase.MIGRATION_3_4.migrate(old)
        assertEquals(expected, missedColumns(old))
        // the new table takes rows and replaces one per date; what was there before survives
        old.execSQL("INSERT OR REPLACE INTO `missed_night` VALUES ('2026-10-21', 0, 0)")
        old.execSQL("INSERT OR REPLACE INTO `missed_night` VALUES ('2026-10-21', 180, 1)")
        old.query("SELECT date, asleepMin, confirmed FROM `missed_night`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("2026-10-21", c.getString(0)); assertEquals(180, c.getInt(1)); assertEquals(1, c.getInt(2))
            assertTrue(!c.moveToNext())
        }
        old.query("SELECT ml FROM `water`").use { c -> assertTrue(c.moveToFirst()); assertEquals(250, c.getInt(0)) }
        helper.close()
    }

    @Test fun test_migration_range_is_3_to_4() {
        assertEquals(3, ElioDatabase.MIGRATION_3_4.startVersion)
        assertEquals(4, ElioDatabase.MIGRATION_3_4.endVersion)
    }

    @Test fun test_missed_night_upsert_replaces_and_reads_from_date() {
        db.dao().putMissedNight(MissedNightRow("2026-10-20", 0, false))
        db.dao().putMissedNight(MissedNightRow("2026-10-21", 0, false))
        db.dao().putMissedNight(MissedNightRow("2026-10-21", 150, true))
        assertEquals(
            listOf(Triple("2026-10-21", 150, true)),
            db.dao().missedNightsFrom("2026-10-21").map { Triple(it.date, it.asleepMin, it.confirmed) },
        )
        assertEquals(2, db.dao().missedNightsFrom("2026-10-01").size)
    }
}
