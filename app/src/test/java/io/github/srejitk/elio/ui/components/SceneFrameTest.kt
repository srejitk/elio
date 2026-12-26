package io.github.srejitk.elio.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SceneFrameTest {
    @Test fun shift_settled() = assertEquals(0f, sceneShift(0, 0, 0f, 1000f), 0.001f)

    @Test fun shift_next_page() = assertEquals(-750f, sceneShift(1, 0, 0.25f, 1000f), 0.001f)

    @Test fun shift_prev_page() = assertEquals(250f, sceneShift(0, 0, 0.25f, 1000f), 0.001f)

    @Test fun default_unchanged() {
        val f = SceneFrame()
        assertEquals(null, f.height)
        assertEquals(false, f.fadeBottom)
        assertEquals(0f, f.shiftX(), 0f)
        assertEquals(1f, f.reveal(), 0f)
    }
}
