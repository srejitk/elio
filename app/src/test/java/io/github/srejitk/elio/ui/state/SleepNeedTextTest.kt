package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.LiveSnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.engine.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SleepNeedTextTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 12, 14)
    private val now = Instant.parse("2026-12-14T10:00:00Z")
    private val profile = Profile(35, true, 70.0)
    private val tt = ActivitySession("a", Activity.TABLE_TENNIS, Instant.parse("2026-12-14T19:00:00Z"), null, Source.ELIO)

    private fun model(needMin: Int = 442, nights: Int = 14, left: Int = 400): DayModel {
        val snap = DaySnapshot(date, zone, now, profile, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), null, null, null)
        return DayModel(snap, listOf(SleepDay(date, null, emptyList(), 470, 3.0)), null, needMin / 60.0, 0.0,
            RecoveryRead(emptySet(), Level.NORMAL, 1.0, null), HrParams(60.0, 180.0, true), 560, false, emptyList(), 0,
            null, Instant.parse("2026-12-14T22:45:00Z"), emptyList(), emptyList(), null, 0.0,
            DayPlan(Directive.PUSH, left, emptyList(), emptyList()), nights)
    }

    @Test fun valueAndNote() {
        val (value, note) = WeekBuilder.sleepNeedText(442, 14)
        assertEquals("7h 22", value)
        assertEquals("a night \u00b7 learned from 14 nights", note)
        val settings = WeekBuilder.settings(profile, model(442, 14))
        assertEquals("7h 22", settings.sleepNeedValue)
        assertEquals("a night \u00b7 learned from 14 nights", settings.sleepNeedNote)
        assertEquals("Needs about 7h 22 a night", settings.sleepNeedLine)
    }

    @Test fun stillLearning() {
        assertEquals("Still learning" to "", WeekBuilder.sleepNeedText(null, 0))
        assertEquals("Still learning" to "", WeekBuilder.sleepNeedText(442, 3))
        val settings = WeekBuilder.settings(profile, null)
        assertEquals("Still learning", settings.sleepNeedValue)
        assertEquals("", settings.sleepNeedNote)
    }

    @Test fun pausedGuidance() {
        val live = LiveSnapshot(tt, paused = true, strapConnected = true, bpm = 150, elapsedSec = 1440, spentPts = 210,
            zoneSeconds = listOf(0, 0, 0, 0, 0))
        // 400 left at the start: ease off at 340, 210 spent, so 130 left before easing off
        assertEquals("Points stop until you resume. 130 pts left before you should ease off.",
            WeekBuilder.live(model(left = 400), live).guidance)
    }
}
