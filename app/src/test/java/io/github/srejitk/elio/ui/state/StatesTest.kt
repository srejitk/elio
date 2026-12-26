package io.github.srejitk.elio.ui.state

import org.junit.Assert.assertNull
import org.junit.Test

class StatesTest {

    @Test
    fun segmentReserve() {
        assertNull(Segment(null, 280, false).activity)
    }
}
