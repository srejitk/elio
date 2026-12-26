package io.github.srejitk.elio.ui.state

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GoalChimeTest {
    private val w = LocalDate.of(2026, 11, 9)

    @Test fun reached_first_time() = assertEquals(true, GoalChime.shouldChime(150, 150, w, null))

    @Test fun already_chimed() = assertEquals(false, GoalChime.shouldChime(160, 150, w, w))

    @Test fun below_goal() = assertEquals(false, GoalChime.shouldChime(149, 150, w, null))

    @Test fun new_week_rearms() =
        assertEquals(true, GoalChime.shouldChime(200, 150, w.plusDays(7), w))

    @Test fun store_round_trip() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        GoalChimeStore(c).markChimed(w)
        assertEquals(w, GoalChimeStore(c).lastChimed())
    }
}
