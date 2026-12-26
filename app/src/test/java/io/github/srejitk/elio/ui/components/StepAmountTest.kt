package io.github.srejitk.elio.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class StepAmountTest {
    @Test fun stepUp() {
        assertEquals(300, stepAmount(250, 50, 50..2000))
        assertEquals(65, stepAmount(60, 5, 5..500))
    }

    @Test fun clampsTop() {
        assertEquals(2000, stepAmount(2000, 50, 50..2000))
        assertEquals(500, stepAmount(495, 5, 5..500))
    }

    @Test fun clampsBottom() {
        assertEquals(60, stepAmount(65, -5, 5..500))
        assertEquals(50, stepAmount(50, -50, 50..2000))
    }
}
