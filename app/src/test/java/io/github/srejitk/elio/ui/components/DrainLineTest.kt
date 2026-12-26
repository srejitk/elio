package io.github.srejitk.elio.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DrainLineTest {
    @Test fun startFull() {
        assertEquals(1f, drainFraction(0, 5000), 0f)
    }

    @Test fun halfway() {
        assertEquals(0.5f, drainFraction(2500, 5000), 0f)
    }

    @Test fun clampsPastEnd() {
        assertEquals(0f, drainFraction(6000, 5000), 0f)
        assertEquals(0f, drainFraction(1000, 0), 0f)
    }

    @Test fun negativeElapsedIsFull() {
        assertEquals(1f, drainFraction(-1000, 5000), 0f)
    }
}
