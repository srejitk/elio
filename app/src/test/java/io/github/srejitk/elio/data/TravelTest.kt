package io.github.srejitk.elio.data

import io.github.srejitk.elio.app.PhoneClock
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.notify.NudgePlanner
import io.github.srejitk.elio.ui.state.BodyBuilder
import io.github.srejitk.elio.ui.state.TodayBuilder
import io.github.srejitk.elio.ui.state.WeekBuilder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*
import java.util.TimeZone

/** Three weeks at home in India (bed 23:00, up 07:00), then a flight that lands on Sunday 20 December. */
class TravelTest {
    private val home = ZoneId.of("Asia/Kolkata")
    private val d = LocalDate.of(2026, 12, 20)
    private val installed = Instant.parse("2026-11-01T00:00:00Z")
    private val landed = Instant.parse("2026-12-20T18:00:00Z")
    private val places = listOf("Asia/Dubai", "Europe/London", "America/New_York", "America/Los_Angeles", "Asia/Singapore", "Australia/Sydney", "Pacific/Auckland")
        .map { ZoneId.of(it) }

    private class Moving(var at: Instant, var where: ZoneId) : Clock() {
        override fun getZone() = where
        override fun withZone(z: ZoneId): Clock = fixed(at, z)
        override fun instant() = at
    }

    private class Health(val sleep: List<SleepRecord>, val exercise: List<ActivitySession>) : HealthSource {
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant) = sleep.filter { it.end.isAfter(from) && it.start.isBefore(to) }
        override suspend fun heartRate(from: Instant, to: Instant) = emptyList<HrSample>()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant) = exercise.filter { !it.start.isBefore(from) && it.start.isBefore(to) }
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId) = emptyMap<LocalDate, Int>()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    private class Mem : Store {
        var z = ZoneHistory.NONE
        override fun zones() = z
        override fun saveZones(z: ZoneHistory) { this.z = z }
        override fun profile() = Profile(40, true, 75.0)
        override fun saveProfile(p: Profile) {}
        override fun doses(from: Instant) = emptyList<CaffeineDose>()
        override fun addDose(d: CaffeineDose) {}
        override fun checkIns(from: Instant) = emptyList<EnergyCheckIn>()
        override fun addCheckIn(c: EnergyCheckIn) {}
        override fun sessions(from: Instant) = emptyList<ActivitySession>()
        override fun upsertSession(s: ActivitySession) {}
        override fun deleteSession(id: String) {}
        override fun dailyPts() = emptyMap<LocalDate, Int>()
        override fun saveDailyPts(date: LocalDate, pts: Int) {}
    }

    private fun night(date: LocalDate, zone: ZoneId) =
        SleepRecord(date.minusDays(1).atTime(23, 0).atZone(zone).toInstant(), date.atTime(7, 0).atZone(zone).toInstant(), 450)

    /** A run at 07:30 at home, every day before the flight. */
    private val runs = (0L..10L).map { val s = d.minusDays(it).atTime(7, 30).atZone(home).toInstant()
        ActivitySession("r$it", Activity.RUN, s, s.plusSeconds(1800), Source.ZEPP) }
    private val clock = Moving(installed, home)
    private val store = Mem()
    private val repo = DayRepository(Health((0L..40L).map { night(d.minusDays(it), home) }, runs), store, clock)

    private fun fly(to: ZoneId) { repo.zones(); clock.at = landed; clock.where = to }
    private fun model(date: LocalDate) = DayModelFactory.build(runBlocking { repo.snapshot(date) }!!)

    @Test fun phoneClockFollowsTheZone() {
        val was = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata")); assertEquals(home, PhoneClock.zone)
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/London")); assertEquals(ZoneId.of("Europe/London"), PhoneClock.zone)
        } finally { TimeZone.setDefault(was) }
    }

    @Test fun planMovesToLocalTime() {
        for (there in places) {
            store.z = ZoneHistory.NONE; clock.at = installed; clock.where = home
            fly(there)
            val m = model(landed.atZone(there).toLocalDate())
            assertEquals("$there", LocalTime.of(7, 0), m.wakeTarget)
            assertEquals("$there", LocalTime.of(22, 30), m.lightsOut.atZone(there).toLocalTime())
            assertEquals("$there", LocalTime.of(16, 0), m.lastCall!!.atZone(there).toLocalTime().withSecond(0).withNano(0))
            assertTrue("$there", m.nightsAvailable >= 40)
            val nudges = NudgePlanner.plan(m, landed)
            nudges.filter { it.kind == NudgeKind.WIND_DOWN }.forEach { assertEquals("$there", LocalTime.of(21, 45), it.at.atZone(there).toLocalTime()) }
            nudges.filter { it.kind == NudgeKind.PEAK }.forEach { assertTrue("$there ${it.at.atZone(there)}", it.at.atZone(there).hour in 7..20) }
            // every screen still builds on the day of the flight
            TodayBuilder.today(m, false); BodyBuilder.sleep(m); BodyBuilder.regularity(m); BodyBuilder.stages(m)
        }
    }

    @Test fun zoneIsSavedOnceForAMove() {
        fly(places[1]); repo.zones(); repo.zones()
        assertEquals(listOf(ZoneSpan(installed, home), ZoneSpan(landed, places[1])), store.z.spans)
    }

    @Test fun pastWorkoutsKeepTheirDayAndTime() {
        fly(ZoneId.of("America/New_York")) // 07:30 at home was 21:00 the evening before here
        val hr = HrParams(60.0, 180.0, true)
        val days = runBlocking { repo.pastDays(d.minusDays(5), d, hr) }
        for (i in 0L..5L) assertEquals(listOf("r$i"), days.getValue(d.minusDays(i)).zepp.map { it.id })
        val m = model(d)
        val day = WeekBuilder.day(m, d.minusDays(2), days.getValue(d.minusDays(2)).zepp)
        assertEquals("23:00", day.bed)
        assertTrue(day.rows.single().toString(), day.rows.single().toString().contains("07:30"))
        assertTrue(day.blocks.all { it.startH in 0f..28f })
    }

    @Test fun bedtimeSwingIgnoresTheFlight() {
        fly(ZoneId.of("Europe/London"))
        val m = model(d)
        assertTrue(BodyBuilder.sleep(m).toString(), BodyBuilder.sleep(m).prior.all { it.second == "23:00" })
        assertEquals(0, SleepProcessor.bedVarianceMin(m.sleepDays))
    }
}
