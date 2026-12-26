package io.github.srejitk.elio.data

import androidx.health.connect.client.HealthConnectClient

/** Whether Elio can talk to Health Connect on this phone, and if not, what the person can do about it. */
enum class HcAvailability {
    AVAILABLE,

    /** Android 13 and older without the Health Connect app: it installs from Google Play. */
    NOT_INSTALLED,

    /** Installed, but too old for Elio: it updates from Google Play. */
    UPDATE_REQUIRED,

    /** Android 14+ ships it built in; there it is unavailable only where the phone cannot run it at all. */
    UNSUPPORTED,
}

/** [status] is `HealthConnectClient.getSdkStatus`; on Android 14+ (API 34) Health Connect is part of the system. */
fun hcAvailability(status: Int, sdkInt: Int): HcAvailability = when (status) {
    HealthConnectClient.SDK_AVAILABLE -> HcAvailability.AVAILABLE
    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HcAvailability.UPDATE_REQUIRED
    else -> if (sdkInt >= 34) HcAvailability.UNSUPPORTED else HcAvailability.NOT_INSTALLED
}

/** Health Connect's package, and its Play page with the onboarding hand-off Google documents for this case. */
const val HC_PACKAGE = "com.google.android.apps.healthdata"
const val HC_MARKET_URI = "market://details?id=$HC_PACKAGE&url=healthconnect%3A%2F%2Fonboarding"
const val HC_WEB_URI = "https://play.google.com/store/apps/details?id=$HC_PACKAGE"
