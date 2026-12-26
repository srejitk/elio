package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.ActionKind
import io.github.srejitk.elio.engine.Directive
import io.github.srejitk.elio.engine.TimedAction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

/** The exact words, which the engine's own tests held before the text moved to the app. */
class PlanLinesTest {
    @Test fun everyDirectiveHasItsLine() {
        assertEquals(
            listOf(
                "Past bedtime. Sleep now", "Wind down. Bed by 22:30", "Easy evening. Bed by 22:30", "Budget spent. Rest and recover",
                "Keep it steady after short nights", "Keep it easy after short nights", "Keep it steady today", "Keep it easy today",
                "Keep it steady after yesterday", "Good day to push", "Room for a session. Go by feel", "Plenty left for an easy session",
            ),
            Directive.entries.map { PlanLines.directive(it, "22:30") },
        )
    }

    @Test fun actionsSayWhatAndWhen() {
        fun line(kind: ActionKind, first: String? = null) = PlanLines.action(TimedAction(LocalTime.of(22, 5), kind), first)
        assertEquals("Last call for coffee", line(ActionKind.LAST_CALL))
        assertEquals("Energy dip", line(ActionKind.DIP))
        assertEquals("Bed by 22:05", line(ActionKind.BED))
        assertEquals("Start winding down", line(ActionKind.WIND_DOWN))
        assertEquals("Wind down: phone down", line(ActionKind.WIND_DOWN, "PHONE"))
        assertEquals("Start winding down", line(ActionKind.WIND_DOWN, "NOT_A_MOVE"))
    }
}
