package io.github.srejitk.elio.ui.screens.energy

import org.junit.Assert.assertEquals
import org.junit.Test

class LabelLanesTest {
    @Test fun apartStaysOneLane() {
        val lanes = labelLanes(listOf(0f..0.2f, 0.5f..0.7f), gap = 0.02f)
        assertEquals(listOf(0, 0), lanes)
    }

    @Test fun overlapGoesDown() {
        val lanes = labelLanes(listOf(0f..0.4f, 0.2f..0.6f), gap = 0.02f)
        assertEquals(listOf(0, 1), lanes)
    }

    @Test fun threeOverlapsUseThreeLanes() {
        val lanes = labelLanes(listOf(0f..0.5f, 0.2f..0.7f, 0.3f..0.8f), gap = 0.02f)
        assertEquals(listOf(0, 1, 2), lanes)
    }

    @Test fun freedLaneIsReused() {
        val lanes = labelLanes(listOf(0f..0.2f, 0.1f..0.3f, 0.6f..0.8f), gap = 0.05f)
        assertEquals(listOf(0, 1, 0), lanes)
    }

    @Test fun inputOrderKept() {
        val lanes = labelLanes(listOf(0.6f..0.8f, 0f..0.2f, 0.1f..0.3f), gap = 0.05f)
        assertEquals(listOf(0, 0, 1), lanes)
    }
}
