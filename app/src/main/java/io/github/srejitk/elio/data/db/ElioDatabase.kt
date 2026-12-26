package io.github.srejitk.elio.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProfileRow::class, DoseRow::class, CheckInRow::class, SessionRow::class,
        ActivityOverrideRow::class, LearnedOriginRow::class, DayRow::class,
        NightRow::class, PastSessionRow::class, SyncStateRow::class, WaterRow::class, MissedNightRow::class, MomentLabelRow::class, HrMinuteRow::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class ElioDatabase : RoomDatabase() {
    abstract fun dao(): ElioDao

    companion object {
        fun create(context: Context): ElioDatabase =
            Room.databaseBuilder(context.applicationContext, ElioDatabase::class.java, "elio.db")
                .addMigrations(*MIGRATIONS)
                .build()

        /** Adds the water log. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `water` (`at` INTEGER NOT NULL, `ml` INTEGER NOT NULL, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)")
            }
        }

        /** Adds whether a strap supplied an Elio session's HR (null for sessions recorded before it). */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `session` ADD COLUMN `strapHr` INTEGER")
            }
        }

        /** Adds the nights with no recorded sleep that Elio counts anyway. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `missed_night` (`date` TEXT NOT NULL, `asleepMin` INTEGER NOT NULL, `confirmed` INTEGER NOT NULL, PRIMARY KEY(`date`))")
            }
        }

        /** Adds the labels given to detected moments. The profile is JSON, so its new setting needs no column. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `moment_label` (`startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, `kind` TEXT NOT NULL, `label` TEXT NOT NULL, PRIMARY KEY(`startMs`))")
            }
        }

        /** Adds the heart rate heard live from the strap, one row per minute. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `hr_minute` (`minuteMs` INTEGER NOT NULL, `bpm` INTEGER NOT NULL, `samples` INTEGER NOT NULL, PRIMARY KEY(`minuteMs`))")
            }
        }

        /** Indexes the `at` columns the DAOs range-filter ("since", "from"). Indexes only: no data changes. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dose_at` ON `dose` (`at`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_water_at` ON `water` (`at`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_check_in_at` ON `check_in` (`at`)")
            }
        }

        /** Every migration, oldest first; [create] and the migration tests use the same list. */
        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)

        fun inMemory(context: Context): ElioDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, ElioDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
