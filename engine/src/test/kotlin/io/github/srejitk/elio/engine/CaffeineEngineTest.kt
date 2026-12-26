package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class CaffeineEngineTest {
    private val e = CaffeineEngine()
    private fun at(h: Int, m: Int = 0): Instant = Instant.parse("2026-10-22T00:00:00Z").plusSeconds(h * 3600L + m * 60L)

    @Test fun bodyMgExample() {
        assertEquals(49.2, e.bodyMg(listOf(CaffeineDose(at(8), 95.0)), at(13)), 0.5)
    }

    @Test fun zeroBeforeDose() {
        assertEquals(0.0, e.bodyMg(listOf(CaffeineDose(at(8), 95.0)), at(7)), 0.0)
        assertEquals(0.0, e.bodyMg(emptyList(), at(7)), 0.0)
    }

    @Test fun sumsDoses() {
        val a = CaffeineDose(at(8), 95.0)
        val b = CaffeineDose(at(10), 65.0)
        val t = at(14)
        assertEquals(e.bodyMg(listOf(a), t) + e.bodyMg(listOf(b), t), e.bodyMg(listOf(a, b), t), 1e-9)
    }

    @Test fun residualMonotonic() {
        val bed = at(22, 45)
        val base = listOf(CaffeineDose(at(8), 95.0))
        val more = base + CaffeineDose(at(15), 65.0)
        assertTrue(e.residualAtBed(more, bed) >= e.residualAtBed(base, bed))
        assertEquals(e.bodyMg(base, bed), e.residualAtBed(base, bed), 1e-9)
    }

    @Test fun lastCallExample() {
        val r = e.lastCall(95.0, at(22, 45))
        assertTrue(Math.abs(Duration.between(at(16, 15), r).toMinutes()) <= 2)
    }

    @Test fun lastCallLeavesThetaAtBed() {
        val bed = at(22, 45)
        val r = e.lastCall(95.0, bed)
        assertEquals(40.0, e.bodyMg(listOf(CaffeineDose(r, 95.0)), bed), 0.5)
    }

    @Test fun thresholdChoicesMoveLastCall() {
        val bed = at(22, 45)
        val sensitive = CaffeineEngine(5.0, 30.0).lastCall(95.0, bed)
        val usual = CaffeineEngine(5.0, 40.0).lastCall(95.0, bed)
        val relaxed = CaffeineEngine(5.0, 50.0).lastCall(95.0, bed)
        assertTrue(Math.abs(Duration.between(at(14, 10), sensitive).toMinutes()) <= 2)
        assertTrue(Math.abs(Duration.between(at(16, 15), usual).toMinutes()) <= 2)
        assertTrue(Math.abs(Duration.between(at(17, 51), relaxed).toMinutes()) <= 2)
        assertEquals(usual, CaffeineEngine().lastCall(95.0, bed))
    }

    @Test fun loggedCoffeeMovesLastCallEarlier() {
        val bed = at(22, 45)
        val none = e.lastCall(95.0, bed)
        val one = e.lastCall(95.0, bed, listOf(CaffeineDose(at(13), 95.0)))
        val two = e.lastCall(95.0, bed, listOf(CaffeineDose(at(13), 95.0), CaffeineDose(at(15), 95.0)))
        assertTrue(one.isBefore(none)); assertTrue(two.isBefore(one))
        // with the room used up, last call is long past (48 h before bed)
        assertEquals(bed.minusSeconds(48 * 3600L), e.lastCall(95.0, bed, listOf(CaffeineDose(at(20), 400.0))))
        // and the cup it allows still leaves the threshold at bed, counting what was already there
        val doses = listOf(CaffeineDose(at(13), 95.0))
        val total = e.bodyMg(doses + CaffeineDose(one, 95.0), bed)
        assertEquals(40.0, total, 0.5)
    }

    @Test fun halfLifeIsClampedNotReset() {
        assertEquals(2.0, CaffeineEngine.clampHalfLife(0.5), 0.0)
        assertEquals(2.0, CaffeineEngine.clampHalfLife(-3.0), 0.0)
        assertEquals(12.0, CaffeineEngine.clampHalfLife(40.0), 0.0)
        assertEquals(5.0, CaffeineEngine.clampHalfLife(Double.NaN), 0.0)
        assertEquals(7.5, CaffeineEngine.clampHalfLife(7.5), 0.0)
    }

    @Test fun firstCupExample() {
        assertEquals(at(7, 40) to at(8, 10), e.firstCup(at(6, 40)))
    }

    @Test fun degenerateHalfLifeIsClampedToTheShortestAllowed() {
        val bad = CaffeineEngine(0.0)
        val shortest = CaffeineEngine(2.0)
        val v = bad.bodyMg(listOf(CaffeineDose(at(8), 100.0)), at(10))
        assertTrue(v.isFinite())
        assertEquals(shortest.bodyMg(listOf(CaffeineDose(at(8), 100.0)), at(10)), v, 1e-9)
    }
}
