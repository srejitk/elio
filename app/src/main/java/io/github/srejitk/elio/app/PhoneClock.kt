package io.github.srejitk.elio.app

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * The phone's clock in the zone the phone is in right now. [Clock.systemDefaultZone] looks the zone up once, so an app
 * still running after a flight would stay on the clock it took off with.
 */
object PhoneClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun withZone(zone: ZoneId): Clock = system(zone)
    override fun instant(): Instant = Instant.now()
    override fun millis(): Long = System.currentTimeMillis()
}
