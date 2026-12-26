package io.github.srejitk.elio.ui

import io.github.srejitk.elio.ui.components.stripMarkXs
import io.github.srejitk.elio.ui.screens.week.bedLabelLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PapercutsUnitTest {
    // item 3
    @Test fun closeMarksAreSpreadAndFarOnesStayPut() {
        val w = 294f; val gap = 24f
        for (lead in listOf(30, 45, 60)) {
            val xs = stripMarkXs(listOf(23.5f - lead / 60f, 23.5f), 16, 18f, w, gap)
            assertTrue("lead $lead: ${xs[1] - xs[0]}", xs[1] - xs[0] >= gap - 0.01f)
            assertEquals("pair stays centred", (w * (23.5f - 16f) / 18f + w * (23.5f - lead / 60f - 16f) / 18f) / 2f, (xs[0] + xs[1]) / 2f, 0.01f)
        }
        val far = stripMarkXs(listOf(21.5f, 23.5f), 16, 18f, w, gap)
        assertEquals(w * 5.5f / 18f, far[0], 0.01f)
        assertEquals(w * 7.5f / 18f, far[1], 0.01f)
        val edge = stripMarkXs(listOf(34f, 34f), 16, 18f, w, gap)
        assertTrue(edge.all { it in 0f..w })
    }

    // item 11
    @Test fun bedLabelStepsOutOfTheStemsWay() {
        val textW = 70f
        val clear = bedLabelLayout(346f, textW, 100f) // stem far to the left: unchanged
        assertEquals(360f, clear.right, 0f)
        val near = bedLabelLayout(346f, textW, 330f) // stem inside the label: label moves left of it
        assertTrue(near.right <= 330f - 6f + 0.01f)
        assertEquals(near.stemEnd, clear.stemEnd, 0f)
        val boxed = bedLabelLayout(200f, 400f, 100f) // no room either side: stem stops above the label
        assertTrue(boxed.stemEnd < clear.stemEnd)
    }
}
