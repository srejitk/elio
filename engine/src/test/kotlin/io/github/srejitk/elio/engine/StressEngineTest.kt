package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class StressEngineTest {
    private val t0 = Instant.parse("2026-11-01T06:00:00Z")
    private fun still(startMin: Long, lenMin: Long) =
        Moment(t0.plusSeconds(startMin * 60), t0.plusSeconds((startMin + lenMin) * 60), MomentKind.STILL, 0, 100)

    @Test fun only_still_stretches_count() {
        val moving = Moment(t0, t0.plusSeconds(1200), MomentKind.MOVING, 500, 100)
        assertEquals(30, StressEngine.minutes(listOf(still(0, 10), still(60, 20), moving), emptyList()))
    }

    @Test fun walk_workout_private_and_ignore_labels_leave_a_stretch_out_but_stress_keeps_it() {
        val a = still(0, 10)
        val b = still(60, 20)
        fun label(m: Moment, l: MomentLabel) = MomentLabelRecord(m.start, m.end, m.kind, l)
        assertEquals(20, StressEngine.minutes(listOf(a, b), listOf(label(a, MomentLabel.WALK))))
        assertEquals(20, StressEngine.minutes(listOf(a, b), listOf(label(a, MomentLabel.PRIVATE))))
        assertEquals(30, StressEngine.minutes(listOf(a, b), listOf(label(a, MomentLabel.STRESSED))))
    }

    @Test fun score_rises_with_minutes_and_stays_in_range() {
        assertEquals(0, StressEngine.score(0))
        assertTrue(StressEngine.score(60) < StressEngine.score(120))
        assertEquals(63, StressEngine.score(120))
        assertTrue(StressEngine.score(100000) <= 100)
    }
}
