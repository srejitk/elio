package io.github.srejitk.elio.ui.screens.week

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.shots.DayShotStates
import io.github.srejitk.elio.ui.state.DayDetailState
import io.github.srejitk.elio.ui.state.WeekBuilder
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The state is a hand-built fake by default (the board's Thu 10 Dec), the same story as
 * WeekBuilder.day produces; ELIO_REAL=1 checks that WeekBuilder's output still draws the same rows and tiles.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DayDetailScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun state(): DayDetailState = if (System.getenv("ELIO_REAL") == "1") real() else DayShotStates.bigDay

    @Test fun rowOpensSession() {
        var opened: String? = null
        rule.setContent { ElioTheme(false) { DayDetailScreen(state(), {}, onSession = { opened = it }) } }
        rule.onNodeWithTag("row-b").performScrollTo().performClick()
        assertEquals("b", opened)
        rule.onNodeWithTag("row-e").assertDoesNotExist()
    }

    @Test fun todayTile() {
        var today = 0
        var day: LocalDate? = null
        rule.setContent { ElioTheme(false) { DayDetailScreen(state(), {}, onDay = { day = it }, onToday = { today++ }) } }
        rule.onNodeWithTag("tile-2026-12-14").performClick()
        assertEquals(1, today)
        assertEquals(null, day)
        rule.onNodeWithTag("tile-2026-12-12").performClick()
        assertEquals(LocalDate.of(2026, 12, 12), day)
        assertEquals(1, today)
    }

    @Test fun nightCardOpensDetails() {
        var n = 0
        rule.setContent { ElioTheme(false) { DayDetailScreen(state(), {}, onNight = { n++ }) } }
        rule.onNodeWithTag("night-card").performScrollTo().performClick()
        assertEquals(1, n)
        rule.onNodeWithText("Sleep details").assertExists()
    }

    @Test fun blockTapReads() {
        val s = state()
        rule.setContent { ElioTheme(false) { DayDetailScreen(s, {}) } }
        rule.onNodeWithText(s.readingDefault).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("block-1").performClick()
        rule.onNodeWithText(s.blocks[1].reading).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("block-1").assertIsSelected()
        rule.onNodeWithTag("block-2").assertIsNotSelected()
        rule.onNodeWithTag("block-1").performClick()
        rule.onNodeWithText(s.readingDefault).performScrollTo().assertIsDisplayed()
    }

    @Test fun arrowsFollowTheStrip() {
        var prev = 0
        var next = 0
        var today = 0
        // Thu is third in the strip: the day before is open, the day after is Fri
        rule.setContent { ElioTheme(false) { DayDetailScreen(state(), {}, onPrev = { prev++ }, onNext = { next++ }, onToday = { today++ }) } }
        rule.onNodeWithTag("tile-2026-12-10").assertIsSelected()
        rule.onNodeWithContentDescription("Day before").performClick()
        rule.onNodeWithContentDescription("Day after").performClick()
        assertEquals(listOf(1, 1, 0), listOf(prev, next, today))
    }

    @Test fun prevDimsOnTheFirstDay() {
        val s = DayShotStates.bigDay
        val first = s.copy(eyebrow = "Tue 8 Dec · 820 pts · 6h 54 asleep", strip = s.strip.mapIndexed { i, t -> t.copy(selected = i == 0) })
        var prev = 0
        rule.setContent { ElioTheme(false) { DayDetailScreen(first, {}, onPrev = { prev++ }) } }
        rule.onNodeWithContentDescription("Day before").performClick()
        assertEquals(0, prev)
    }

    @Test fun sundayNextOpensNow() {
        var today = 0
        var next = 0
        rule.setContent { ElioTheme(false) { DayDetailScreen(DayShotStates.steady, {}, onNext = { next++ }, onToday = { today++ }) } }
        rule.onNodeWithContentDescription("Day after").performClick()
        assertEquals(listOf(1, 0), listOf(today, next))
    }

    private fun real(): DayDetailState {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 14)
        val thu = LocalDate.of(2026, 12, 10)
        val snap = DaySnapshot(today, zone, Instant.parse("2026-12-14T10:00:00Z"), Profile(35, true, 70.0), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), null, null, null)
        val m = DayModel(snap, emptyList(), null, 442 / 60.0, 0.0, RecoveryRead(emptySet(), Level.NORMAL, 1.0, null), HrParams(60.0, 180.0, true), 900,
            false, emptyList(), 0, null, Instant.parse("2026-12-14T23:30:00Z"), emptyList(), emptyList(), null, 0.0, DayPlan(Directive.PUSH, 292, emptyList(), emptyList()), 14)
        fun at(day: Int, h: Int, min: Int = 0) = Instant.parse("2026-12-%02dT%02d:%02d:00Z".format(day, h, min))
        fun act(id: String, a: Activity, h: Int, min: Int, len: Int, pts: Int) = ActivitySession(id, a, at(10, h, min), at(10, h, min).plusSeconds(len * 60L), Source.ELIO, pts)
        fun night(d: LocalDate, bed: Instant, wake: Instant, asleep: Int) = SleepDay(d, SleepRecord(bed, wake, asleep), emptyList(), asleep, 3.0)
        val sessions = listOf(act("w1", Activity.WALK, 8, 45, 30, 120), act("w2", Activity.WALK, 13, 15, 30, 120), act("b", Activity.BADMINTON, 19, 0, 60, 560),
            act("e", Activity.EVERYDAY, 8, 0, 0, 110))
        val stripPts = mapOf(8 to 820, 9 to 640, 11 to 700, 12 to 1020, 13 to 560).mapKeys { LocalDate.of(2026, 12, it.key) }
        return WeekBuilder.day(m.copy(sleepDays = listOf(night(thu.plusDays(1), at(10, 23, 36), at(11, 7), 400))), thu, sessions,
            night(thu, at(10, 0, 36), at(10, 4, 50), 232), null, 900, stripPts)
    }

    @Test fun dayTagStaysInsideChart() {
        // a Bed tag starting near the right edge is end-aligned and clamped inside a 300 dp chart
        assertEquals(true, dayTagOverflows(280f, 300f))
        assertEquals(180f, dayTagLeft(280f, 300f), 0f)
        assertEquals(0f, dayTagLeft(-20f, 300f), 0f)
        assertEquals(50f, dayTagLeft(50f, 300f), 0f)
    }

    @Test fun wideTagStaysInside() {
        assertEquals(180f, dayTagLeft(300f, 340f, tagW = 160f), 0f)
    }

    @Test fun wideTagOverflowFlag() {
        assertEquals(true, dayTagOverflows(200f, 340f, tagW = 160f))
    }
}
