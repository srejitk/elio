package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel

/** A night signal that some wearables never send. */
enum class DeviceSignal { HRV, STAGES, BREATHING, BLOOD_OXYGEN }

/**
 * Which signals this person's device does not send, so the screens can say so instead of "no data yet" forever.
 * A signal counts as missing only once [MIN_NIGHTS] nights of sleep are in and none of them carried it: a new user,
 * or a night the strap was off, still reads "no data yet".
 */
object DeviceSignals {
    const val MIN_NIGHTS = 3
    const val NOT_FROM_DEVICE = "not available from your device"

    fun missing(m: DayModel): Set<DeviceSignal> {
        val mains = m.sleepDays.mapNotNull { it.main }
        if (mains.size < MIN_NIGHTS) return emptySet()
        val n = m.snapshot.nights
        return buildSet {
            if (n.none { it.hrvMs != null }) add(DeviceSignal.HRV)
            if (n.none { it.respRate != null }) add(DeviceSignal.BREATHING)
            if (n.none { it.spo2 != null }) add(DeviceSignal.BLOOD_OXYGEN)
            if (mains.none { it.stages.isNotEmpty() }) add(DeviceSignal.STAGES)
        }
    }
}
