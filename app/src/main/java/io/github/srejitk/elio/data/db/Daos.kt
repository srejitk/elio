package io.github.srejitk.elio.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ElioDao {
    @Query("SELECT * FROM profile WHERE id = 1") fun profile(): ProfileRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putProfile(row: ProfileRow)

    @Query("SELECT * FROM dose WHERE `at` >= :fromMs ORDER BY `at`") fun dosesSince(fromMs: Long): List<DoseRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putDose(row: DoseRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putDoses(rows: List<DoseRow>)

    @Query("DELETE FROM dose WHERE id = (SELECT id FROM dose WHERE `at` = :at AND mg = :mg ORDER BY id LIMIT 1)")
    fun deleteOneDose(at: Long, mg: Double)

    @Query("SELECT * FROM water WHERE `at` >= :fromMs ORDER BY `at`") fun waterSince(fromMs: Long): List<WaterRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putWater(row: WaterRow)

    @Query("DELETE FROM water WHERE id = (SELECT id FROM water WHERE `at` = :at AND ml = :ml ORDER BY id LIMIT 1)")
    fun deleteOneWater(at: Long, ml: Int)

    @Query("SELECT * FROM check_in WHERE `at` >= :fromMs ORDER BY `at`") fun checkInsSince(fromMs: Long): List<CheckInRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putCheckIn(row: CheckInRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putCheckIns(rows: List<CheckInRow>)

    @Query("DELETE FROM check_in WHERE `at` >= :fromMs") fun deleteCheckInsFrom(fromMs: Long)

    @Query("SELECT * FROM session ORDER BY start") fun sessions(): List<SessionRow>

    @Query("SELECT * FROM session WHERE start >= :fromMs AND start < :toMs ORDER BY start")
    fun sessionsBetween(fromMs: Long, toMs: Long): List<SessionRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putSession(row: SessionRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putSessions(rows: List<SessionRow>)

    @Query("DELETE FROM session WHERE id = :id") fun deleteSession(id: String)

    @Query("SELECT * FROM activity_override") fun overrides(): List<ActivityOverrideRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putOverride(row: ActivityOverrideRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putOverrides(rows: List<ActivityOverrideRow>)

    @Query("SELECT * FROM learned_origin") fun learnedOrigins(): List<LearnedOriginRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putLearnedOrigin(row: LearnedOriginRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putLearnedOrigins(rows: List<LearnedOriginRow>)

    @Query("DELETE FROM learned_origin WHERE `key` = :key") fun deleteLearnedOrigin(key: String)

    @Query("SELECT * FROM day WHERE date = :date") fun day(date: String): DayRow?

    @Query("SELECT * FROM day WHERE date BETWEEN :from AND :to ORDER BY date") fun daysBetween(from: String, to: String): List<DayRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putDay(row: DayRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putDays(rows: List<DayRow>)

    @Query("SELECT * FROM night WHERE date = :date") fun night(date: String): NightRow?

    @Query("SELECT * FROM night WHERE date BETWEEN :from AND :to ORDER BY date") fun nightsBetween(from: String, to: String): List<NightRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putNight(row: NightRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putNights(rows: List<NightRow>)

    @Query("DELETE FROM night WHERE date = :date") fun deleteNight(date: String)

    @Query("SELECT * FROM past_session WHERE date = :date") fun pastSessions(date: String): List<PastSessionRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putPastSessions(rows: List<PastSessionRow>)

    @Query("DELETE FROM past_session WHERE date = :date") fun deletePastSessions(date: String)

    @Query("SELECT * FROM missed_night WHERE date >= :from ORDER BY date") fun missedNightsFrom(from: String): List<MissedNightRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putMissedNight(row: MissedNightRow)

    @Query("SELECT * FROM moment_label WHERE startMs >= :from ORDER BY startMs") fun momentLabelsFrom(from: Long): List<MomentLabelRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putMomentLabel(row: MomentLabelRow)

    @Query("DELETE FROM moment_label WHERE startMs = :start") fun deleteMomentLabel(start: Long)

    @Query("SELECT value FROM sync_state WHERE `key` = :key") fun syncValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putSyncState(row: SyncStateRow)

    @Query("DELETE FROM sync_state WHERE `key` = :key") fun deleteSyncState(key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putHrMinutes(rows: List<HrMinuteRow>)

    @Query("SELECT * FROM hr_minute WHERE minuteMs >= :fromMs ORDER BY minuteMs") fun hrMinutesSince(fromMs: Long): List<HrMinuteRow>
}
