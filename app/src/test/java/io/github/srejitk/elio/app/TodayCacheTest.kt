package io.github.srejitk.elio.app

import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.WindowKind
import io.github.srejitk.elio.ui.state.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class TodayCacheTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun file() = File(tmp.root, "today.json")
    private val day = LocalDate.of(2026, 10, 22)
    private val state = TodayState(
        TodayMode.NORMAL, "Thursday 22 Oct", "Room for a run", 120, 300, Tone.ESTIMATED,
        listOf(Segment(Activity.RUN, 90, false), Segment(null, 120, true)),
        listOf(SessionRowUi("s1", Activity.RUN, "Run", "08:00 · 30 min · done", 90, true)),
        "Room for 30 min of run", listOf(Activity.RUN, Activity.WALK),
        EnergyStripUi("Energy", listOf(0f to 0.2f, 0.5f to 0.9f), 0.4f, listOf(WindowUi(WindowKind.SHARP, "Sharp", 0.1f, 0.3f)),
            listOf(0.2f), 0.7f, null, "footer"),
        12, null,
    )

    @Test fun roundTrip() {
        FileTodayCache(file()).save(day, state)
        val c = FileTodayCache(file()).load()!!
        assertEquals(day, c.date)
        assertEquals(state, c.state)
    }

    @Test fun missingFileIsNoCache() = assertNull(FileTodayCache(file()).load())

    @Test fun corruptFileIsNoCache() {
        file().writeText("{not json")
        assertNull(FileTodayCache(file()).load())
    }

    @Test fun saveReplacesThePreviousToday() {
        val cache = FileTodayCache(file())
        cache.save(day, state)
        cache.save(day.plusDays(1), state.copy(directive = "Later"))
        assertEquals("Later", cache.load()!!.state.directive)
    }

    @Test fun unwritableLocationDoesNotThrow() {
        FileTodayCache(File(tmp.root, "missing/dir/today.json")).save(day, state)
    }
}
