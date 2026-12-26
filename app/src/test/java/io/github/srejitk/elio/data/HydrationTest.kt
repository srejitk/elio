package io.github.srejitk.elio.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class HydrationTest {
    private val t0 = Instant.parse("2026-10-23T07:00:00Z")
    private val t1 = Instant.parse("2026-10-23T19:00:00Z")

    @Test fun usualGoalIs32MlPerKgRoundedTo50() {
        assertEquals(2400, Hydration.defaultGoalMl(75.0))
        assertEquals(2300, Hydration.defaultGoalMl(72.0))
        assertEquals(1000, Hydration.defaultGoalMl(20.0))
        assertEquals(4000, Hydration.defaultGoalMl(200.0))
    }

    @Test fun ownGoalWinsOverUsual() {
        assertEquals(2400, Hydration.goalMl(Profile(30, true, 75.0)))
        assertEquals(1800, Hydration.goalMl(Profile(30, true, 75.0, waterGoalMl = 1800)))
    }

    @Test fun paceIsEvenAndClamped() {
        assertEquals(0, Hydration.expectedMl(2400, t0, t1, t0.minusSeconds(3600)))
        assertEquals(1200, Hydration.expectedMl(2400, t0, t1, Instant.parse("2026-10-23T13:00:00Z")))
        assertEquals(2400, Hydration.expectedMl(2400, t0, t1, t1.plusSeconds(3600)))
        assertEquals(2400, Hydration.expectedMl(2400, t1, t0, t0))
    }

    @Test fun clientIdTellsEntriesApart() {
        val a = HcMappers.waterClientId(WaterEntry(t0, 250))
        assertEquals("elio-water-${t0.toEpochMilli()}-250", a)
        assert(a != HcMappers.waterClientId(WaterEntry(t0, 500)))
    }
}
