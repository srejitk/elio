package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BodyMetricsTest {
    @Test fun bmiExample() = assertEquals(27.932, BodyMetrics.bmi(90.5, 180.0), 0.001)

    @Test fun healthyRangeExample() {
        val r = BodyMetrics.healthyWeightKg(180.0)
        assertEquals(59.94, r.start, 0.001)
        assertEquals(80.676, r.endInclusive, 0.001)
    }

    @Test fun whtrExample() = assertEquals(0.5278, BodyMetrics.waistToHeight(95.0, 180.0), 0.0001)

    @Test fun zeroHeightThrows() {
        assertThrows(IllegalArgumentException::class.java) { BodyMetrics.bmi(70.0, 0.0) }
    }
}
