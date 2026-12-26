package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.ui.screens.today.TodaySamples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TodayStatesContractTest {
    @Test fun defaults() {
        val s = TodaySamples.normal
        assertNull(s.hero)
        assertNull(s.note)
        assertNull(s.heartBpm)
        assertEquals(930, s.nowMin)
        assertEquals("", s.moment)
    }

    @Test fun otherDefaults() {
        val w = WindDownState("d", "01:00", emptyList(), "", false)
        assertEquals(emptyList<ReadyCheckUi>(), w.checks)
        assertNull(w.clockMin)
        val m = MeditationState(MeditationMode.values().first(), 60, 60, null, null, "")
        assertEquals(emptyList<Int>(), m.hrBars)
        assertNull(m.restingBpm)
    }
}
