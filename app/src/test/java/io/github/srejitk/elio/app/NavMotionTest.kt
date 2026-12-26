package io.github.srejitk.elio.app

import io.github.srejitk.elio.app.NavMotion.Kind
import io.github.srejitk.elio.ui.components.DrawInGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavMotionTest {
    @Test fun drills() {
        assertEquals(Kind.Drill, NavMotion.kind("today", "why"))
        assertEquals(Kind.Drill, NavMotion.kind("why", "sleep"))
        assertEquals(Kind.Drill, NavMotion.kind("week", "day/{date}"))
        assertEquals(Kind.Drill, NavMotion.kind("settings", "settings/{kind}"))
    }

    @Test fun modals() {
        for (r in listOf("session", "review", "winddown", "meditation", "energy")) assertEquals(r, Kind.Modal, NavMotion.kind("today", r))
        assertEquals(Kind.Modal, NavMotion.kind("session", "after/{id}"))
        assertEquals(Kind.Modal, NavMotion.kind("today", "after/{id}"))
    }

    @Test fun lateralAndInstant() {
        assertEquals(Kind.Lateral, NavMotion.kind("day/{date}", "day/{date}"))
        assertEquals(Kind.Instant, NavMotion.kind("today", "week"))
        assertEquals(Kind.Instant, NavMotion.kind("firstrun", "today"))
        assertEquals(Kind.Instant, NavMotion.kind("today", "firstrun"))
    }

    @Test fun direction() {
        assertEquals(1, NavMotion.lateralDirection("2026-01-01", "2026-01-02"))
        assertEquals(-1, NavMotion.lateralDirection("2026-01-02", "2026-01-01"))
        assertEquals(0, NavMotion.lateralDirection(null, "2026-01-01"))
        assertEquals(0, NavMotion.lateralDirection("2026-01-01", "2026-01-01"))
    }

    @Test fun offIsInstantForEveryKind() {
        for ((a, b) in listOf("today" to "why", "today" to "session", "day/{date}" to "day/{date}", "today" to "week", "firstrun" to "today")) {
            assertTrue(NavMotion.instant(a, b, true))
        }
        assertFalse(NavMotion.instant("today", "why", false))
    }

    @Test fun gateNotPendingAfterPlayed() {
        val g = DrawInGate()
        assertTrue(g.pending(0, Unit))
        g.markPlayed(0, Unit)
        assertFalse(g.pending(0, Unit))
    }
}
