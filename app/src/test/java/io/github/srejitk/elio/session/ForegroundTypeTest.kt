package io.github.srejitk.elio.session

import android.content.pm.ServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundTypeTest {
    @Test fun connectedDeviceOnlyNoHealth() {
        for (sdk in listOf(29, 33, 34, 35)) {
            val t = foregroundType(sdk)
            assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE, t)
            assertEquals(0, t and ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        }
    }

    @Test fun foregroundNeedsBtConnectOn31Plus() {
        assertEquals(true, foregroundAllowed(30, false))
        assertEquals(false, foregroundAllowed(34, false))
        assertEquals(true, foregroundAllowed(34, true))
    }
}
