package io.github.srejitk.elio.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailsContractTest {
    @Test fun labels() {
        assertEquals(listOf("Sleep", "Stages", "Regularity", "HRV", "VO2 max", "Energy"), DetailMetric.values().map { it.label })
    }

    @Test fun heroDefaultsNull() {
        assertNull(StagesState("t", emptyList(), emptyList(), "l").hero)
        assertNull(RegularityState("d", emptyList(), emptyList(), "v").hero)
        val h = DetailHeroUi("Sleep debt", "7h 58", null, "Well behind on sleep.", "Bed by 23:30.")
        assertNull(h.learning)
        assertEquals(h, StagesState("t", emptyList(), emptyList(), "l", hero = h).hero)
    }
}
