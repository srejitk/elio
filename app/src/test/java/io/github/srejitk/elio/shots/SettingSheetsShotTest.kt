package io.github.srejitk.elio.shots

import androidx.compose.ui.test.ExperimentalTestApi
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.ui.screens.settings.SettingsDetailScreen
import io.github.srejitk.elio.ui.state.SettingsState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SettingSheetsShotTest {
    private fun st(p: Profile, bed: String, learned: LocalTime = LocalTime.of(10, 8)) = SettingsState(
        p, "7h 45", "Usual", "01:40", ThemePref.SYSTEM, "Connected", "0.1", learnedWake = learned, bedLine = bed, waterUsualMl = 2900,
    )

    private val base = Profile(34, true, 90.5)
    private val wake = st(base.copy(targetWake = LocalTime.of(7, 3)), "22:26")
    private val bedtime = st(base, "02:25")

    private fun page(page: String, state: String, kind: String, s: SettingsState, draft: Profile? = null, note: String? = null) =
        shoot(page, state) { SettingsDetailScreen(kind, s, { true }, {}, draft, note) }

    @Test fun wakeDefault() = page("setting-wake", "default", "wake", wake)

    @Test fun wakeDirty() = page("setting-wake", "dirty", "wake", wake, wake.profile.copy(targetWake = LocalTime.of(7, 30)))

    @Test fun wakeSaved() {
        val s = wake.copy(profile = wake.profile.copy(targetWake = LocalTime.of(7, 30)), bedLine = "22:53")
        page("setting-wake", "saved", "wake", s, note = "Saved. Bedtime eases toward 22:53.")
    }

    @Test fun caffeineDefault() = page("setting-caffeine", "default", "caffeine", bedtime)

    @Test fun caffeineDirty() = page("setting-caffeine", "dirty", "caffeine", bedtime, base.copy(caffeineThresholdMg = 30, caffeineHalfLifeH = 6.0))

    @Test fun reminderDefault() = page("setting-reminder", "default", "reminder", bedtime.copy(profile = base.copy(windDownAction = "PHONE")))

    @Test fun reminderDirty() {
        val s = bedtime.copy(profile = base.copy(windDownAction = "PHONE"))
        page("setting-reminder", "dirty", "reminder", s, s.profile.copy(windDownLeadMin = 60))
    }

    @Test fun reminderOff() {
        val s = bedtime.copy(profile = base.copy(windDownAction = "PHONE"))
        page("setting-reminder", "off", "reminder", s, s.profile.copy(windDownReminder = false))
    }

    @Test fun nudges() = page("setting-nudges", "default", "nudges", bedtime.copy(profile = base.copy(nudgesOff = setOf("MORNING_LIGHT", "WEEKLY"))))

    @Test fun appearance() = page("setting-appearance", "default", "appearance", bedtime)

    @Test fun bodyDefault() = page("setting-body", "default", "height", bedtime.copy(profile = base.copy(heightCm = 190.0)))

    @Test fun bodyInvalid() = page("setting-body", "invalid", "height", bedtime.copy(profile = base.copy(heightCm = 19.0)))

    @Test fun water() = page("setting-water", "default", "water", bedtime)

    @Test fun caffeineFont130() =
        shoot("setting-caffeine", "font130", fontScale = 1.3f) { SettingsDetailScreen("caffeine", bedtime, { true }, {}, null, null) }
}
