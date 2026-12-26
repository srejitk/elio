package io.github.srejitk.elio.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Dates are ISO strings (yyyy-MM-dd); instants are epoch millis.
 *
 * Day keys (`day.date`, `night.date`, `past_session.date`, `missed_night.date`) are the logical local date the
 * record belongs to, worked out in the phone's zone when it was recorded. No zone is stored with them, so they are
 * never converted again: after a trip or a DST change a stored day keeps the date it was given, and an instant
 * column (`at`, `start`, `end`) is the only exact time. Code that turns an instant into a day key must use the zone
 * of the moment it records (see `DayClock` in `:engine`).
 */
@Entity(tableName = "profile")
data class ProfileRow(@PrimaryKey val id: Int = 1, val json: String)

@Entity(tableName = "dose", indices = [Index("at")])
data class DoseRow(val at: Long, val mg: Double, @PrimaryKey(autoGenerate = true) val id: Long = 0)

@Entity(tableName = "water", indices = [Index("at")])
data class WaterRow(val at: Long, val ml: Int, @PrimaryKey(autoGenerate = true) val id: Long = 0)

@Entity(tableName = "check_in", indices = [Index("at")])
data class CheckInRow(val at: Long, val rating: Int, @PrimaryKey(autoGenerate = true) val id: Long = 0)

@Entity(tableName = "session")
data class SessionRow(
    @PrimaryKey val id: String,
    val activity: String,
    val start: Long,
    val end: Long,
    val source: String,
    val pts: Double,
    val hcType: Int?,
    val origin: String?,
    val activeSec: Long?,
    /** 1 = the strap supplied HR, 0 = Elio session without strap HR, null = unknown ([ActivitySession.strapHr]). */
    val strapHr: Int? = null,
)

@Entity(tableName = "activity_override")
data class ActivityOverrideRow(@PrimaryKey val sessionId: String, val activity: String)

@Entity(tableName = "learned_origin")
data class LearnedOriginRow(@PrimaryKey val key: String, val activity: String)

@Entity(tableName = "day")
data class DayRow(
    @PrimaryKey val date: String,
    val pts: Double?,
    val steps: Long?,
    val everydayJson: String?,
)

@Entity(tableName = "night")
data class NightRow(
    @PrimaryKey val date: String,
    val hrvMs: Double?,
    val rhrBpm: Double?,
    val respRate: Double?,
    val spo2: Double?,
    val asleepMin: Int?,
    val final: Boolean,
)

@Entity(tableName = "past_session")
data class PastSessionRow(@PrimaryKey val id: String, val date: String, val json: String)

@Entity(tableName = "sync_state")
data class SyncStateRow(@PrimaryKey val key: String, val value: String)

/** A label the user gave a detected moment, keyed by the moment's start. [kind] and [label] are enum names. */
@Entity(tableName = "moment_label")
data class MomentLabelRow(@PrimaryKey val startMs: Long, val endMs: Long, val kind: String, val label: String)

/** [confirmed]: 1 once the user answered, 0 for a night Elio found itself. */
@Entity(tableName = "missed_night")
data class MissedNightRow(@PrimaryKey val date: String, val asleepMin: Int, val confirmed: Boolean)

/** One minute of heart rate heard live from the strap: the rounded average of [samples] readings. */
@Entity(tableName = "hr_minute")
data class HrMinuteRow(@PrimaryKey val minuteMs: Long, val bpm: Int, val samples: Int)
