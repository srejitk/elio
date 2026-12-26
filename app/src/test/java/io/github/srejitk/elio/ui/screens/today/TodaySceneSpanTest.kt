package io.github.srejitk.elio.ui.screens.today

import org.junit.Assert.assertEquals
import org.junit.Test

class TodaySceneSpanTest {
    @Test fun x_start() = assertEquals(20f, sceneX(12f, 12f, 15f), 0.01f)

    @Test fun x_end() = assertEquals(370f, sceneX(27f, 12f, 15f), 0.01f)

    @Test fun x_mid() = assertEquals(195f, sceneX(19.5f, 12f, 15f), 0.01f)

    @Test fun numeric_zero_span() = assertEquals(20f, sceneX(12f, 12f, 0f), 0f)

    @Test fun ticks_stop_at_bed() = assertEquals(listOf(12f, 15f, 18f, 21f, 24f, 27f), sceneTicks(12f, 15f))

    @Test fun ticks_offhour() = assertEquals(listOf(9f, 12f, 15f, 18f, 21f, 24f), sceneTicks(6.5f, 20f))
}
