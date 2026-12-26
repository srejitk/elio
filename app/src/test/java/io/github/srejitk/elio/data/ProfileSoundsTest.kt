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
class ProfileSoundsTest {
    private lateinit var db: ElioDatabase
    private lateinit var s: RoomStore

    @Before fun setUp() { db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()); s = RoomStore(db) }

    @After fun tearDown() { db.close() }

    @Test fun default_on() = assertEquals(true, Profile(30, true, 70.0).sounds)

    @Test fun round_trip() {
        s.saveProfile(Profile(30, true, 70.0, sounds = false))
        assertEquals(false, s.profile()!!.sounds)
    }

    @Test fun old_row() {
        db.dao().putProfile(ProfileRow(1, """{"age":30,"male":true,"weightKg":70.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}"""))
        assertEquals(true, s.profile()!!.sounds)
    }
}
