package io.github.srejitk.elio.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.ui.state.HcPermissionUi
import io.github.srejitk.elio.ui.state.HealthConnectState
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.theme.ElioTheme

object SettingsSamples {
    val state = SettingsState(
        profile = Profile(34, true, 72.0),
        sleepNeedLine = "7h 45", caffeineLine = "14:00", reminderLine = "22:00",
        appearance = ThemePref.SYSTEM, hcLine = "Connected", version = "0.1",
    )
    val hcAll = HealthConnectState(
        true, true,
        listOf("Sleep", "Heart rate", "HRV", "Steps", "Exercise", "VO2 max", "Blood oxygen").map { HcPermissionUi(it, true) },
        "06:58",
    )
    val hcNeeded = HealthConnectState(true, false, emptyList(), "06:58")
}

@Composable
private fun All(dark: Boolean) = ElioTheme(dark) { SettingsScreen(SettingsSamples.state, {}, {}, {}) }

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun SettingsLightPreview() = All(false)

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun SettingsDarkPreview() = All(true)

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun SettingsCaffeineLightPreview() = ElioTheme(false) { SettingsDetailScreen("caffeine", SettingsSamples.state, { true }, {}) }

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun SettingsCaffeineDarkPreview() = ElioTheme(true) { SettingsDetailScreen("caffeine", SettingsSamples.state, { true }, {}) }

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun HealthConnectLightPreview() = ElioTheme(false) { HealthConnectScreen(SettingsSamples.hcAll, {}, {}, {}) }

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun HealthConnectDarkPreview() = ElioTheme(true) { HealthConnectScreen(SettingsSamples.hcNeeded, {}, {}, {}) }
