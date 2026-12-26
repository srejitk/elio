package io.github.srejitk.elio.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Each migration against the exported schemas in app/schemas: the result must match what Room expects, data kept. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ElioDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private fun indexes(db: SupportSQLiteDatabase, table: String): Set<String> =
        db.query("PRAGMA index_list(`$table`)").use { c ->
            generateSequence { if (c.moveToNext()) c.getString(c.getColumnIndexOrThrow("name")) else null }.toSet()
        }

    private fun count(db: SupportSQLiteDatabase, sql: String): Int = db.query(sql).use { it.moveToFirst(); it.getInt(0) }

    @Test fun everyMigrationKeepsDataAndMatchesItsSchema() {
        helper.createDatabase(name, 1).use { db ->
            db.execSQL("INSERT INTO dose (`at`, mg, id) VALUES (1000, 95.0, 1)")
            db.execSQL("INSERT INTO check_in (`at`, rating, id) VALUES (2000, 3, 1)")
            db.execSQL("INSERT INTO session (id, activity, start, `end`, source, pts, hcType, origin, activeSec) " +
                "VALUES ('s1', 'RUN', 3000, 4000, 'ELIO', 42.0, NULL, NULL, 900)")
            db.execSQL("INSERT INTO sync_state (`key`, value) VALUES ('syncToken', 'tok')")
        }
        helper.runMigrationsAndValidate(name, 2, true, ElioDatabase.MIGRATION_1_2).use { db ->
            db.execSQL("INSERT INTO water (`at`, ml, id) VALUES (5000, 250, 1)")
        }
        helper.runMigrationsAndValidate(name, 3, true, ElioDatabase.MIGRATION_2_3).use { db ->
            db.query("SELECT strapHr FROM session WHERE id = 's1'").use { it.moveToFirst(); assertTrue(it.isNull(0)) }
        }
        helper.runMigrationsAndValidate(name, 4, true, ElioDatabase.MIGRATION_3_4).use { db ->
            assertEquals(0, count(db, "SELECT COUNT(*) FROM missed_night"))
        }
        helper.runMigrationsAndValidate(name, 5, true, ElioDatabase.MIGRATION_4_5).use { db ->
            assertEquals(0, count(db, "SELECT COUNT(*) FROM moment_label"))
        }
        helper.runMigrationsAndValidate(name, 6, true, ElioDatabase.MIGRATION_5_6).use { db ->
            assertEquals(0, count(db, "SELECT COUNT(*) FROM hr_minute"))
        }
        helper.runMigrationsAndValidate(name, 7, true, ElioDatabase.MIGRATION_6_7).use { db ->
            assertEquals(1, count(db, "SELECT COUNT(*) FROM dose"))
            assertEquals(1, count(db, "SELECT COUNT(*) FROM water"))
            assertEquals(1, count(db, "SELECT COUNT(*) FROM check_in"))
            assertEquals(1, count(db, "SELECT COUNT(*) FROM session"))
            assertEquals(1, count(db, "SELECT COUNT(*) FROM sync_state"))
        }
    }

    @Test fun migrate6To7OnlyAddsIndexes() {
        helper.createDatabase(name, 6).use { db ->
            assertTrue(indexes(db, "dose").none { it.startsWith("index_") })
            db.execSQL("INSERT INTO dose (`at`, mg, id) VALUES (1000, 95.0, 1)")
            db.execSQL("INSERT INTO water (`at`, ml, id) VALUES (1000, 250, 1)")
            db.execSQL("INSERT INTO check_in (`at`, rating, id) VALUES (1000, 4, 1)")
        }
        helper.runMigrationsAndValidate(name, 7, true, ElioDatabase.MIGRATION_6_7).use { db ->
            assertTrue("index_dose_at" in indexes(db, "dose"))
            assertTrue("index_water_at" in indexes(db, "water"))
            assertTrue("index_check_in_at" in indexes(db, "check_in"))
            assertEquals(1, count(db, "SELECT COUNT(*) FROM dose WHERE `at` >= 1000"))
        }
    }

    /** The app's own migration list opens a version 1 file. */
    @Test fun appOpensAVersion1File() {
        helper.createDatabase(name, 1).use { db -> db.execSQL("INSERT INTO dose (`at`, mg, id) VALUES (1000, 95.0, 1)") }
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), ElioDatabase::class.java, name)
            .addMigrations(*ElioDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(listOf(1000L to 95.0), db.dao().dosesSince(0).map { it.at to it.mg })
            assertNull(db.dao().profile())
        } finally { db.close() }
    }
}
