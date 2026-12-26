package io.github.srejitk.elio.data

import androidx.health.connect.client.HealthConnectClient
import org.junit.Assert.assertEquals
import org.junit.Test

class HcAvailabilityTest {
    @Test fun readsTheSdkStatusForThePhone() {
        assertEquals(HcAvailability.AVAILABLE, hcAvailability(HealthConnectClient.SDK_AVAILABLE, 33))
        assertEquals(HcAvailability.AVAILABLE, hcAvailability(HealthConnectClient.SDK_AVAILABLE, 35))
        assertEquals(HcAvailability.UPDATE_REQUIRED, hcAvailability(HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED, 30))
        // before Android 14 the app is separate: missing means install it
        assertEquals(HcAvailability.NOT_INSTALLED, hcAvailability(HealthConnectClient.SDK_UNAVAILABLE, 33))
        // from Android 14 it is built in: missing means the phone cannot run it
        assertEquals(HcAvailability.UNSUPPORTED, hcAvailability(HealthConnectClient.SDK_UNAVAILABLE, 34))
    }
}
