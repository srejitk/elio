package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.ui.screens.after.AfterSamples
import io.github.srejitk.elio.ui.screens.session.LiveSessionSamples
import org.junit.Assert.*
import org.junit.Test

class SessionStatesContractTest {
    @Test fun defaults() {
        val l = LiveSessionSamples.live
        assertTrue(l.hrBars.isEmpty()); assertTrue(l.zoneBounds.isEmpty())
        assertNull(l.targetZones); assertEquals("", l.tip); assertNull(l.avgBpm); assertNull(l.peakBpm)
        assertFalse(l.strapLost); assertTrue(LiveSessionSamples.strapLost.strapLost)
        assertEquals(l.easeOffMin, l.minutesToEaseOff)
        val a = AfterSamples.tableTennis
        assertTrue(a.traceBpm.isEmpty()); assertNull(a.gapLabel); assertTrue(a.zoneRanges.isEmpty())
        assertNull(a.earlierPts); assertNull(a.budgetPts); assertTrue(a.meaning.isEmpty())
        assertEquals(AfterOutcome.ON_PLAN, a.outcome); assertEquals(a.zoneSecs, a.zoneSec)
        assertEquals(MeaningRowUi("h", "t", MeaningIcon.SUN).icon, MeaningIcon.SUN)
    }
}
