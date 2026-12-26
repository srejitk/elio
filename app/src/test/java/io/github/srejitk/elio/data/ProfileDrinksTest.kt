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
class ProfileDrinksTest {
    private lateinit var db: ElioDatabase
    private lateinit var s: RoomStore

    @Before fun setUp() { db = ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()); s = RoomStore(db) }

    @After fun tearDown() { db.close() }

    @Test fun round_trip() {
        s.saveProfile(Profile(30, true, 70.0, drinks = listOf(Drink("Matcha", 70))))
        assertEquals(listOf(Drink("Matcha", 70)), s.profile()!!.drinks)
    }

    @Test fun old_row_defaults() {
        db.dao().putProfile(ProfileRow(1, """{"age":30,"male":true,"weightKg":70.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"SYSTEM"}"""))
        assertEquals(ORIGINAL_DRINKS, s.profile()!!.drinks)
    }

    @Test fun empty_list_kept() {
        s.saveProfile(Profile(30, true, 70.0, drinks = emptyList()))
        assertEquals(emptyList<Drink>(), s.profile()!!.drinks)
    }
}
