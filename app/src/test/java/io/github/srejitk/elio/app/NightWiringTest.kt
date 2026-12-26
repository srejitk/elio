package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class NightWiringTest {
    private fun snap(id: String, bpm: Int?, sec: Long, strap: Boolean = true) = LiveSnapshot(ActivitySession(id, Activity.WALK, Instant.EPOCH, null, Source.ELIO, 0), false, strap, bpm, sec, 0, listOf(0, 0, 0, 0, 0))

    @Test fun hrBufferRolls() {
        val b = HrBuffer()
        for (i in 0..60) b.accept(snap("a", 100 + i, i * 5L))
        val bars = b.forSession("a")!!.bars()
        assertEquals(60, bars.size)
        assertEquals(101, bars.first()) // the oldest (100) rolled off
        assertEquals(160, bars.last())
    }

    @Test fun avgPeakIgnoreZeros() {
        val b = HrBuffer()
        listOf(0, 120, 140, 0).forEachIndexed { i, v -> b.accept(snap("a", v, i * 5L)) }
        val s = b.forSession("a")!!
        assertEquals(130, s.avg()); assertEquals(140, s.peak()); assertEquals(listOf(120, 140), s.bars())
    }

    @Test fun strapLostAddsNoBarsAndNewSessionClears() {
        val b = HrBuffer()
        b.accept(snap("a", 110, 0)); b.accept(snap("a", 110, 5, strap = false))
        assertEquals(1, b.forSession("a")!!.bars().size)
        b.accept(null) // minimise or no snapshot keeps it
        assertEquals(1, b.forSession("a")!!.bars().size)
        b.accept(snap("b", 90, 0))
        assertNull(b.forSession("a")); assertEquals(listOf(90), b.forSession("b")!!.bars())
    }

    @Test fun meditationFromWindDownSaysBackToWindDown() {
        assertEquals("Back to wind-down", meditationDoneLabel("winddown"))
        assertEquals("Back to Now", meditationDoneLabel("today"))
        assertEquals("Back to Now", meditationDoneLabel(null))
    }
}
