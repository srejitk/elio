package io.github.srejitk.elio.ble

import org.junit.Assert.*
import org.junit.Test

/** Why a strap search cannot start, in words a person can act on. */
class StrapProblemTest {
    @Test fun missingPermissionComesFirstAndPointsToSettings() {
        assertEquals(NO_BT_PERMISSION, strapProblem(hasPermission = false, hasAdapter = true, adapterOn = true))
        assertEquals(NO_BT_PERMISSION, strapProblem(false, false, false))
        assertTrue(NO_BT_PERMISSION.contains("Settings"))
    }

    @Test fun noBluetoothAtAllIsSaidPlainly() {
        assertEquals(NO_BT_ADAPTER, strapProblem(true, false, false))
    }

    @Test fun bluetoothOffTellsThemToTurnItOn() {
        assertEquals(BT_SWITCHED_OFF, strapProblem(true, true, false))
        assertTrue(BT_SWITCHED_OFF.contains("Turn it on"))
    }

    @Test fun allGoodIsNoProblem() {
        assertNull(strapProblem(true, true, true))
    }

    @Test fun everyMessageFitsTheSnackbarFilter() {
        for (m in listOf(NO_BT_PERMISSION, NO_BT_ADAPTER, BT_SWITCHED_OFF)) {
            assertEquals(m, io.github.srejitk.elio.ui.components.plainError(m))
        }
    }
}
