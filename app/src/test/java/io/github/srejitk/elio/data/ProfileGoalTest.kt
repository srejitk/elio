package io.github.srejitk.elio.data

import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.data.db.ProfileRow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileGoalTest {
    private lateinit var db: ElioDatabase
    private lateinit var s: RoomStore

    @Before fun setUp() { db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()); s = RoomStore(db) }

    @After fun tearDown() { db.close() }

    @Test fun default_off() = assertEquals(null, Profile(30, true, 70.0).goalBed)

    @Test fun round_trip() {
        s.saveProfile(Profile(30, true, 70.0, targetWake = java.time.LocalTime.of(7, 30), goalBed = java.time.LocalTime.of(23, 30)))
        val p = s.profile()!!
        assertEquals(java.time.LocalTime.of(23, 30), p.goalBed)
        assertEquals(true, p.goalOn)
    }

    @Test fun old_row_has_no_goal() {
        db.dao().putProfile(ProfileRow(1, """{"age":30,"male":true,"weightKg":70.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}"""))
        assertEquals(null, s.profile()!!.goalBed)
    }
}
