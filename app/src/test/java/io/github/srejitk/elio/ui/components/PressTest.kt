package io.github.srejitk.elio.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PressTest {
    @Test fun pressedScales() = assertEquals(0.98f, pressScaleTarget(true, false, 0.98f), 0f)

    @Test fun offStaysOne() = assertEquals(1f, pressScaleTarget(true, true, 0.98f), 0f)

    @Test fun releasedIsOne() = assertEquals(1f, pressScaleTarget(false, false, 0.98f), 0f)
}
