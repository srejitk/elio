package io.github.srejitk.elio.ui.screens.today

import io.github.srejitk.elio.ui.state.WaterEntryUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterSheetModelTest {
    @Test fun startIs250() {
        val t = 1_763_000_000_000L
        assertEquals(WaterDraft(250, t, null), WaterSheetModel.start(t))
    }

    @Test fun editLoadsEntry() {
        val t1 = 1_763_000_000_000L
        val d = WaterSheetModel.edit(WaterEntryUi(t1, 330, "13:40"))
        assertEquals(WaterDraft(330, t1, t1), d)
        assertTrue(d.editing)
    }

    @Test fun labelFollowsAmount() {
        val t = 1_763_000_000_000L
        assertEquals("Add 400 ml", WaterSheetModel.primaryLabel(WaterDraft(400, t, null)))
        assertEquals("Add 1,000 ml", WaterSheetModel.primaryLabel(WaterDraft(1000, t, null)))
    }

    @Test fun editLabelIsSave() {
        val t = 1_763_000_000_000L
        val d = WaterSheetModel.edit(WaterEntryUi(t, 330, "13:40"))
        assertEquals("Save", WaterSheetModel.primaryLabel(d))
    }

    @Test fun presetsSetAmountOnly() {
        val t = 1_763_000_000_000L
        val d = WaterSheetModel.start(t)
        for (ml in listOf(150, 250, 500, 750)) {
            val p = WaterSheetModel.preset(d, ml)
            assertEquals(ml, p.ml)
            assertEquals(t, p.atMs)
            assertNull(p.editingAtMs)
        }
        val e = WaterSheetModel.edit(WaterEntryUi(t, 330, "13:40"))
        val p = WaterSheetModel.preset(e, 500)
        assertEquals(WaterDraft(500, t, t), p)
        assertEquals(50, WaterSheetModel.ML_RANGE.first)
        assertEquals(2000, WaterSheetModel.ML_RANGE.last)
    }
}
