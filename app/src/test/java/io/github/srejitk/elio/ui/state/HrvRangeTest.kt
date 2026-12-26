package io.github.srejitk.elio.ui.state

import org.junit.Assert.*
import org.junit.Test

class HrvRangeTest {
    private val r = 50.9..60.6

    @Test fun belowInAbove() {
        assertEquals(HrvRange.Band.BELOW, HrvRange.band(50.0, r))
        assertEquals(HrvRange.Band.IN, HrvRange.band(51.0, r))
        assertEquals(HrvRange.Band.IN, HrvRange.band(61.0, r))
        assertEquals(HrvRange.Band.ABOVE, HrvRange.band(62.0, r))
        assertNull(HrvRange.band(55.0, null))
    }

    @Test fun rangeIsRoundedNotCut() {
        assertEquals("51–61", HrvRange.text(r.start, r.endInclusive))
    }

    @Test fun oneWordingEverywhere() {
        assertEquals("in your range", HrvRange.band(61.0, r)?.phrase)
        assertEquals("above your range", HrvRange.band(70.0, r)?.phrase)
        assertEquals("below your range", HrvRange.band(40.0, r)?.phrase)
    }
}
