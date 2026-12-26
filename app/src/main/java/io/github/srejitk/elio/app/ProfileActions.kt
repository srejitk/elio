package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.HcAvailability
import io.github.srejitk.elio.data.HealthConnectSource
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.ui.state.HealthConnectState
import io.github.srejitk.elio.ui.state.SettingsState
import io.github.srejitk.elio.ui.state.WeekBuilder
import kotlinx.coroutines.CancellationException
import java.time.LocalTime

/** Changes to the profile, and the settings pages read from it. */
internal class ProfileActions(private val state: DayState, private val loader: DayLoader) {
    fun saveProfile(p: Profile): Boolean {
        val old = state.profile.value
        try {
            state.container.store.saveProfile(p)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false // the settings page says "Couldn't save" and keeps the draft
        }
        state.publishProfile(p)
        state.needsFirstRun.value = false
        // A theme-only change touches no day data: skip the Health Connect round trip.
        if (old == null || old.copy(theme = p.theme) != p) loader.refresh()
        return true
    }

    /** Sets only the theme: applied synchronously, persisted, and no Health Connect refresh needed. */
    fun setTheme(t: ThemePref) {
        val p = state.profile.value ?: state.container.store.profile() ?: DEFAULT_PROFILE
        if (p.theme == t) return
        val next = p.copy(theme = t)
        state.publishProfile(next)
        try {
            state.container.store.saveProfile(next)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.publishProfile(p)
            state.error.value = THEME_NOT_SAVED
        }
    }

    /** Persists [p]; returns false (and publishes nothing) when the store write fails, so the screen can say so. */

    /** Turns the wind-down reminder on (it rings [WindDownCue.lead] min before bed). False when there is no profile or the save failed. */
    fun enableWindDownReminder(): Boolean {
        val p = state.profile.value ?: state.container.store.profile() ?: return false
        if (p.windDownReminder && NudgeKind.WIND_DOWN.name !in p.nudgesOff) return true
        return saveProfile(p.copy(windDownReminder = true, nudgesOff = p.nudgesOff - NudgeKind.WIND_DOWN.name))
    }

    /** Turns the evening review cue on or off. */
    fun setEveningReview(on: Boolean) {
        val p = state.profile.value ?: state.container.store.profile() ?: return
        if (p.eveningReview == on) return
        saveProfile(p.copy(eveningReview = on))
    }

    /** Saves the sleep goal's bed and wake times together; both null clears the goal. One without the other is ignored. */
    fun setSleepGoal(bed: LocalTime?, wake: LocalTime?) {
        if ((bed == null) != (wake == null)) return
        val p = state.profile.value ?: state.container.store.profile() ?: return
        if (p.goalBed == bed && p.targetWake == wake) return
        saveProfile(p.copy(goalBed = bed, targetWake = wake))
    }

    /** Turns Now's daily habits question on or off; what was logged stays. */
    fun setHabitLog(on: Boolean) {
        val p = state.profile.value ?: state.container.store.profile() ?: return
        if (p.habitLog != on) saveProfile(p.copy(habitLog = on))
    }

    fun settings(): SettingsState = WeekBuilder.settings(state.profile.value ?: state.container.store.profile() ?: DEFAULT_PROFILE, state.model.value)

    /** [hc] is what the activity found on the phone; without it the page goes by the last refresh's reading. */
    fun healthConnect(granted: Set<String>, mindfulness: Boolean = true, hc: HcAvailability? = null, background: Boolean = false): HealthConnectState =
        WeekBuilder.healthConnect(
            hc?.let { it == HcAvailability.AVAILABLE } ?: state.healthAvailable, granted, HealthConnectSource.REQUIRED,
            state.model.value?.snapshot?.lastSyncAt, HealthConnectSource.optionalFor(mindfulness, background), state.model.value?.snapshot?.lastSync,
        ).let { st -> if (hc != null) st.copy(hc = hc) else st }
}

private const val THEME_NOT_SAVED = "Couldn't save your theme. Try again."
private val DEFAULT_PROFILE = Profile(35, true, 75.0)
