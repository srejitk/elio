package io.github.srejitk.elio.notify

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class WakeNoticeTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 10, 23)
    private fun at(h: Int, m: Int = 0, d: LocalDate = date): Instant = d.atTime(h, m).atZone(zone).toInstant()

    private fun model(
        wake: Instant? = at(6, 40), tst: Int = 432, day: LocalDate = date, off: Set<String> = emptySet(),
        target: LocalTime = LocalTime.of(7, 0),
    ): DayModel {
        val snap = DaySnapshot(day, zone, at(8), Profile(30, true, 75.0, nudgesOff = off),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, null, null)
        val night = wake?.let {
            SleepDay(day, SleepRecord(it.minusSeconds(tst * 60L), it, tst), emptyList(), tst, 3.0)
        }
        return DayModel(snap, emptyList(), night, 7.75, 0.4, RecoveryRead(emptySet(), Level.NORMAL, 1.0, null),
            HrParams(54.0, 190.0, true), 900, false, emptyList(), 0, wake, at(22, 45), emptyList(),
            emptyList(), null, 33.0, DayPlan(Directive.PUSH, 900, emptyList(), emptyList()), 20, target)
    }

    @Test fun firesOnceWokenToday() {
        val n = WakeNotice.check(model(), at(8), null, emptySet())!!
        assertEquals("Last night is in", n.title)
        assertEquals("Slept 7h 12. Today's plan is ready.", n.text)
    }

    @Test fun notWhenAlreadySettledForToday() {
        assertNull(WakeNotice.check(model(), at(8), date, emptySet()))
        assertNotNull(WakeNotice.check(model(), at(8), date.minusDays(1), emptySet()))
    }

    @Test fun notWhenSwitchedOff() {
        assertNull(WakeNotice.check(model(), at(8), null, setOf("LAST_NIGHT_IN")))
    }

    @Test fun notWithoutWakeOrForAnotherDay() {
        assertNull(WakeNotice.check(model(wake = null), at(8), null, emptySet()))
        assertNull(WakeNotice.check(model(day = date.minusDays(1)), at(8), null, emptySet()))
    }

    @Test fun notMoreThanFourHoursAfterWake() {
        assertNotNull(WakeNotice.check(model(), at(10, 40), null, emptySet()))
        assertNull(WakeNotice.check(model(), at(10, 41), null, emptySet()))
    }

    @Test fun splitNightIsHeldUntilNearWakeTarget() {
        // first half 23:00-03:40 syncs at 04:00; the target wake is 07:00, so nothing before 06:00
        val m = model(wake = at(3, 40), tst = 280)
        assertNull(WakeNotice.check(m, at(4), null, emptySet()))
        assertNotNull(WakeNotice.check(m, at(6), null, emptySet()))
    }

    @Test fun notBeforeTheWake() {
        assertNull(WakeNotice.check(model(), at(6, 30), null, emptySet()))
    }

    @Test fun notifierPostsOnceAndRecordsTheDate() = runBlocking {
        var saved: LocalDate? = null
        var posts = 0
        val n = WakeNotifier({ model() }, { at(8) }, { saved }, { saved = it }, { emptySet() }) { posts++; true }
        n.run(); n.run()
        assertEquals(1, posts)
        assertEquals(date, saved)
    }

    @Test fun notifierDoesNotRecordWhenPostFails() = runBlocking {
        var saved: LocalDate? = null
        WakeNotifier({ model() }, { at(8) }, { saved }, { saved = it }, { emptySet() }) { false }.run()
        assertNull(saved)
    }

    @Test fun notifierDoesNothingWithoutAModel() = runBlocking {
        var posts = 0
        WakeNotifier({ null }, { at(8) }, { null }, {}, { emptySet() }) { posts++; true }.run()
        assertEquals(0, posts)
    }
}
