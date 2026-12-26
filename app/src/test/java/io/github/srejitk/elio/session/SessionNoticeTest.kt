package io.github.srejitk.elio.session

import androidx.compose.ui.graphics.toArgb
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.screens.session.LiveDesign
import io.github.srejitk.elio.ui.state.RibbonSlice
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionNoticeTest {
    private val now = 1_000_000_000L

    @Test fun runningSaysTheMinutesToTheLineAndTheZone() {
        val n = SessionNotice.live(LiveDesign.story, now, dark = false)
        assertEquals("Table tennis", n.subText)
        assertEquals("Ease off in 11 min", n.title)
        assertEquals("Zone 3 · 142 bpm · 82 of 280 pts", n.text)
        assertEquals(280, n.max)
        assertEquals(82, n.progress)
        assertEquals(SessionNotice.Action.PAUSE, n.action)
        assertTrue(n.ongoing)
    }

    @Test fun theChronometerCountsFromTheSessionsActiveStart() {
        val n = SessionNotice.live(LiveDesign.story, now, dark = false)
        assertEquals(now - (14 * 60 + 35) * 1000L, n.chronometerFromMs)
        assertNull(n.chipText)
    }

    @Test fun barAddsUpToThePlanWithThePointOnTheEaseOffLine() {
        val n = SessionNotice.live(LiveDesign.story, now, dark = false)
        assertEquals(280, n.segments.sumOf { it.pts })
        // the points done, then the session's colour to the line, then amber to the plan
        assertEquals(82, n.segments.dropLast(2).sumOf { it.pts })
        assertEquals(238 - 82, n.segments[n.segments.size - 2].pts)
        assertEquals(280 - 238, n.segments.last().pts)
        assertEquals(EbColors.Light.caffeine.fill.toArgb(), n.segments.last().color)
        assertEquals(238, n.point?.pts)
        assertEquals(EbColors.Light.caffeine.ink.toArgb(), n.point?.color)
    }

    @Test fun ribbonFoldsToThreeShadesAndThinBandsJoinTheirNeighbour() {
        // 14 in zone 2 is under 6.5% of 280 (18.2) and joins the next; zone 4's 12 joins zone 3 before it
        val n = SessionNotice.live(LiveDesign.story, now, dark = false)
        val done = n.segments.dropLast(2)
        assertEquals(listOf(82), done.map { it.pts })
        assertEquals(ColorMath.ttLightRamp[2].toArgb(), done.single().color)
    }

    @Test fun bandsKeepTheirShadesWhenWideEnough() {
        val s = LiveDesign.story.copy(spentPts = 200, ribbon = listOf(RibbonSlice(2, 60f), RibbonSlice(3, 80f), RibbonSlice(5, 60f)))
        val done = SessionNotice.live(s, now, dark = false).segments.dropLast(2)
        assertEquals(listOf(60, 80, 60), done.map { it.pts })
        val ramp = ColorMath.ttLightRamp
        assertEquals(listOf(ramp[1], ramp[2], ramp[3]).map { it.toArgb() }, done.map { it.color })
    }

    @Test fun pastTheLineSaysEaseOffNowAndThePointTurnsAmber() {
        val n = SessionNotice.live(LiveDesign.pastLine, now, dark = false)
        assertEquals("Ease off now", n.title)
        assertEquals(EbColors.Light.caffeine.fill.toArgb(), n.point?.color)
        // nothing left before the line: the last stretch is amber only
        assertEquals(280, n.segments.sumOf { it.pts })
        assertEquals(28, n.segments.last().pts)
    }

    @Test fun overThePlanTheBarGrowsToWhatWasSpent() {
        val s = LiveDesign.pastLine.copy(spentPts = 300, leftPts = 0)
        val n = SessionNotice.live(s, now, dark = false)
        assertEquals(300, n.max)
        assertEquals(300, n.segments.sumOf { it.pts })
    }

    @Test fun pausedStopsTheClockAndOffersResume() {
        val n = SessionNotice.live(LiveDesign.paused, now, dark = false)
        assertEquals("Paused", n.title)
        assertEquals("Points stop while you rest · 82 of 280 pts", n.text)
        assertEquals("Table tennis · paused at 14:35", n.subText)
        assertNull(n.chronometerFromMs)
        assertEquals("Paused", n.chipText)
        assertEquals(SessionNotice.Action.RESUME, n.action)
    }

    @Test fun strapLostEstimatesAndGreysTheAccent() {
        val n = SessionNotice.live(LiveDesign.strapLost, now, dark = false)
        assertEquals("Strap lost", n.title)
        assertEquals("~82 of 280 pts, estimated", n.text)
        assertEquals(EbColors.Light.text3.toArgb(), n.accent)
    }

    @Test fun withoutAForecastItCountsThePointsToTheLine() {
        val n = SessionNotice.live(LiveDesign.story.copy(easeOffMin = null), now, dark = false)
        assertEquals("156 pts to ease off", n.title)
    }

    @Test fun noStrapSaysSoAndEstimates() {
        val s = LiveDesign.story.copy(bpm = null, zone = null, zonesPending = true, ribbon = emptyList(), easeOffMin = null)
        val n = SessionNotice.live(s, now, dark = false)
        assertEquals("No strap · ~82 of 280 pts, estimated", n.text)
        // no ribbon: one plain band in the session's colour
        assertEquals(listOf(82), n.segments.dropLast(2).map { it.pts })
        assertEquals(EbColors.Light.tableTennis.fill.toArgb(), n.segments.first().color)
    }

    @Test fun waitingForTheFirstHeartRateIsNotNoStrap() {
        val n = SessionNotice.live(LiveDesign.story.copy(bpm = null, zone = null), now, dark = false)
        assertEquals("Waiting for your heart rate · 82 of 280 pts", n.text)
    }

    @Test fun darkUsesTheDarkZoneRamp() {
        val s = LiveDesign.story.copy(spentPts = 200, ribbon = listOf(RibbonSlice(3, 200f)))
        val c = EbColors.Dark
        val ramp = ColorMath.zoneRamp(c.tableTennis.fill, c.tableTennis.ink, c.card, true)
        assertEquals(ramp[2].toArgb(), SessionNotice.live(s, now, dark = true).segments.first().color)
    }

    @Test fun endedIsAPlainPointerToTheSummary() {
        val n = SessionNotice.ended(Activity.TABLE_TENNIS, 264, 280, "20:00", "20:45", dark = false)
        assertEquals("Table tennis · 20:00–20:45", n.subText)
        assertEquals("Table tennis · 264 pts", n.title)
        assertEquals("Right on plan. See how it went.", n.text)
        assertEquals(SessionNotice.Action.SUMMARY, n.action)
        assertEquals(false, n.ongoing)
        assertNull(n.chronometerFromMs)
        assertEquals(280, n.segments.sumOf { it.pts })
    }

    @Test fun endedVerdicts() {
        assertEquals("20 pts over the plan. See how it went.", SessionNotice.ended(Activity.RUN, 300, 280, "a", "b", false).text)
        assertEquals("An easy one, under the plan. See how it went.", SessionNotice.ended(Activity.RUN, 100, 280, "a", "b", false).text)
        assertEquals("See how it went.", SessionNotice.ended(Activity.RUN, 100, null, "a", "b", false).text)
    }
}
