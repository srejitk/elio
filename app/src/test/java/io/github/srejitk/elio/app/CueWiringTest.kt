package io.github.srejitk.elio.app

import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.WaterEntry
import io.github.srejitk.elio.ui.components.Cue
import io.github.srejitk.elio.ui.components.Feedback
import io.github.srejitk.elio.ui.screens.energy.coffeeLogged
import io.github.srejitk.elio.ui.screens.today.waterLogged
import io.github.srejitk.elio.ui.state.ActivityMeterUi
import io.github.srejitk.elio.ui.state.CoffeeLog
import io.github.srejitk.elio.ui.state.GoalChimeStore
import io.github.srejitk.elio.ui.state.WaterLog
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CueWiringTest {
    private class Rec : Feedback {
        val cues = mutableListOf<Cue>()
        var action: (() -> Unit)? = null
        override fun cue(c: Cue) { cues += c }
        override fun show(message: String, actionLabel: String?, onAction: (() -> Unit)?) { action = onAction }
    }

    private fun meter(min: Int) = ActivityMeterUi(min, 150, 1f, "", "", 0, 2, "", "")

    @Test fun water_saved_plays_log_then_undo() {
        val f = Rec()
        f.waterLogged(WaterLog.Saved(WaterEntry(Instant.EPOCH, 250), "Added 250 ml", true)) {}
        assertEquals(listOf(Cue.LOG), f.cues)
        f.action!!.invoke()
        assertEquals(listOf(Cue.LOG, Cue.UNDO), f.cues)
    }

    @Test fun water_failed_silent() {
        val f = Rec()
        f.waterLogged(WaterLog.Failed("nope")) {}
        assertEquals(emptyList<Cue>(), f.cues)
    }

    @Test fun coffee_ignored_silent() {
        val f = Rec()
        f.coffeeLogged(CoffeeLog.Ignored) {}
        assertEquals(emptyList<Cue>(), f.cues)
    }

    @Test fun goal_once() {
        val f = Rec()
        val store = GoalChimeStore(ApplicationProvider.getApplicationContext())
        val mon = LocalDate.of(2026, 11, 9)
        chimeGoalOnce(meter(149), mon, store, f)
        chimeGoalOnce(meter(150), mon, store, f)
        chimeGoalOnce(meter(160), mon, store, f)
        assertEquals(listOf(Cue.GOAL), f.cues)
    }
}
