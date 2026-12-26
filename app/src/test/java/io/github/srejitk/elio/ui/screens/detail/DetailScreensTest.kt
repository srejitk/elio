package io.github.srejitk.elio.ui.screens.detail

import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DetailScreensTest {
    @get:Rule val rule = createComposeRule()

    @Test fun stagesShowsLegendAndBack() {
        var backs = 0
        rule.setContent { ElioTheme(false) { StagesScreen(DetailSamples.stages) { backs++ } } }
        rule.onNodeWithText("Sleep stages").assertIsDisplayed()
        rule.onNodeWithText("Last night").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("23:20 \u2013 06:55").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backs)
    }

    /** Bodies are content below a hero; the screen scrolls them, so the tests give them the same scroll parent. */
    private fun setBody(dark: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) = rule.setContent {
        ElioTheme(dark) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { content() }
        }
    }

    @Test fun regularityNullNightsGapStillRenders() {
        var backs = 0
        rule.setContent { ElioTheme(false) { RegularityScreen(DetailSamples.regularityWithGaps) { backs++ } } }
        rule.onNodeWithText("Bed and wake move around.").assertIsDisplayed()
        rule.onNodeWithText("Night to night your bedtime swings", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Tap a night", substring = true).assertExists()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backs)
    }

    @Test fun regularityTapARowShowsThatNight() {
        rule.setContent { ElioTheme(false) { RegularityScreen(DetailSamples.regularity) {} } }
        rule.onNodeWithTag("reg-night-0").performScrollTo().performClick()
        rule.onNodeWithText("Tue 1 Dec \u00B7 in bed 23:33, up 06:51 \u00B7 close to your usual").performScrollTo().assertIsDisplayed()
    }

    @Test fun regularityAmberNights() {
        // window bed 23:24-00:12, wake 06:45-07:30: nights 4, 6, 8, 9 and 12 fall outside it, the gap never does
        val amber = regularityAmber(DetailSamples.regularity)
        assertEquals(listOf(4, 6, 8, 9, 12), amber.indices.filter { amber[it] })
        assertEquals(false, regularityAmber(DetailSamples.regularityWithGaps)[3])
        assertEquals(List(14) { false }, regularityAmber(DetailSamples.regularity.copy(usualBed = null, usualWake = null)))
        setBody(false) { RegularityDetailBody(DetailSamples.regularity) }
        rule.onNodeWithText("Amber nights fell outside your usual bed or wake window.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("In bed, last 14 nights").assertIsDisplayed()
        rule.onNodeWithText("What it means").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Within 30 min of usual").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("reg-night-9").performScrollTo().performClick()
        rule.onNodeWithText("Thu 10 Dec \u00B7 in bed 00:36, up 04:50", substring = true).assertIsDisplayed()
    }

    @Test fun regularityDayAxisIsClockTimeFrom2130() {
        assertEquals(21.5f, regularityAxis(emptyList()).first, 0f)
        assertEquals(32.5f, regularityAxis(emptyList()).second, 0f)
        assertEquals(21f, regularityAxis(listOf(21.2f to 30f)).first, 0f)
        assertEquals(34f, regularityAxis(listOf(23f to 33.4f)).second, 0f)
        assertEquals("\u00B125 min", swingText(26f))
        assertEquals("\u00B11 h", swingText(58f))
        assertEquals("\u00B145 min", swingText(44f))
    }

    @Test fun hourTextWrapsPastMidnight() {
        assertEquals("23:15", hourText(23.25f))
        assertEquals("00:30", hourText(24.5f))
        assertEquals("06:50", hourText(6.8333f))
    }

    @Test fun nightLineSaysLaterOrEarlierThanUsual() {
        val s = DetailSamples.regularity.copy(usualBedHour = 23f)
        assertEquals("Wed 2 Dec \u00B7 in bed 23:45, up 06:54 \u00B7 45 min later than usual", nightLine(s, 1))
        assertEquals("Tue 1 Dec \u00B7 in bed 23:33, up 06:51 \u00B7 33 min later than usual", nightLine(s, 0))
        assertEquals("Tue 1 Dec \u00B7 in bed 23:33, up 06:51 \u00B7 close to your usual", nightLine(s.copy(usualBedHour = 23.55f), 0))
        assertEquals("Fri 4 Dec \u00B7 nothing recorded", nightLine(DetailSamples.regularityWithGaps, 3))
        assertTrue(nightLine(s, null).startsWith("Each bar is one night"))
    }

    @Test fun hrvScaleIs44To68AndOutsideTheBandIsAmber() {
        assertEquals(0f, hrvFrac(44f), 0f)
        assertEquals(1f, hrvFrac(68f), 0f)
        assertEquals(0.5f, hrvFrac(56f), 0.0001f)
        assertEquals(1f, hrvFrac(80f), 0f)
        assertEquals(0f, hrvFrac(30f), 0f)
        assertEquals(true, hrvOutside(49f, 55f, 64f))
        assertEquals(true, hrvOutside(65f, 55f, 64f))
        assertEquals(false, hrvOutside(55f, 55f, 64f))
        assertEquals(false, hrvOutside(49f, null, null))
        val s = DetailSamples.hrv
        assertEquals(25, hrvLowestNight(s.series))
        assertEquals("Thu 10 Dec", pointDate(s.dates[25], s.today))
        assertEquals(49f, s.series[25], 0f)
    }

    @Test fun hrvShowThatNight() {
        setBody(false) { HrvDetailBody(DetailSamples.hrv) }
        rule.onNodeWithText("Last 30 nights").assertIsDisplayed()
        rule.onNodeWithText("Your usual: 55\u201364 ms", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Outside your usual").assertIsDisplayed()
        rule.onAllNodesWithText("Show that night").assertCountEquals(2)
        rule.onAllNodesWithText("Show that night")[0].performScrollTo().performClick()
        rule.onAllNodesWithText("Shown on the chart").assertCountEquals(2)
        rule.onAllNodesWithText("Show that night").assertCountEquals(0)
        rule.onNodeWithText("Thu 10 Dec \u00B7 49 ms, below your range.", substring = true).assertIsDisplayed()
        // tapping a night reads it
        rule.onNodeWithTag("hrv-night-29").performScrollTo().performClick()
        rule.onNodeWithText("Last night \u00B7 56 ms, in your range.", substring = true).assertIsDisplayed()
        rule.onAllNodesWithText("Show that night").assertCountEquals(2)
    }

    @Test fun hrvNoDevice() {
        setBody(false) { HrvDetailBody(DetailSamples.hrvNoDevice) }
        rule.onNodeWithText("What Elio uses instead").assertIsDisplayed()
        rule.onNodeWithText("A strap that records HRV adds this chart and a personal range.").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Tap a night").assertCountEquals(0)
        rule.onAllNodesWithText("What moves it").assertCountEquals(0)
    }

    @Test fun hrvFewNightsHasNoBand() {
        val few = DetailSamples.hrv.copy(
            series = DetailSamples.hrv.series.takeLast(4), dates = DetailSamples.hrv.dates.takeLast(4),
            trend = DetailSamples.hrv.trend.takeLast(4), bandLow = null, bandHigh = null, rangeLine = null,
        )
        setBody(false) { HrvDetailBody(few) }
        rule.onNodeWithText("Elio learns your normal range after 14 nights with HRV. 4 so far.").assertIsDisplayed()
        rule.onAllNodesWithText("Outside your usual").assertCountEquals(0)
    }

    @Test fun vo2OneReading() {
        setBody(false) { Vo2DetailBody(DetailSamples.vo2) }
        rule.onNodeWithText("Last 90 days").assertIsDisplayed()
        rule.onNodeWithText("From your run on Sat 12 Dec").assertIsDisplayed()
        rule.onNodeWithText("Each outdoor run can add a dot here").assertIsDisplayed()
        rule.onNodeWithText("Sat 12 Dec \u00B7 47 ml/kg/min", substring = true).assertIsDisplayed()
        rule.onNodeWithText("How to get more readings").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Steady effort").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Start a run").assertCountEquals(0)
        // one dot near the right end of a 90-day window, a ghost line instead of a series
        assertEquals(0.978f, vo2DotFrac(java.time.LocalDate.of(2026, 12, 12), DetailSamples.today), 0.005f)
        assertEquals(1f, vo2DotFrac(DetailSamples.today, DetailSamples.today), 0f)
        assertEquals(0f, vo2DotFrac(DetailSamples.today.minusDays(200), DetailSamples.today), 0f)
    }

    @Test fun vo2NoEstimate() {
        var runs = 0
        setBody(true) { Vo2DetailBody(DetailSamples.vo2Empty, onStartRun = { runs++ }) }
        rule.onNodeWithText("Your first estimate lands here after an outdoor run").assertIsDisplayed()
        rule.onNodeWithText("VO2 max is estimated from outdoor runs with GPS. Elio has not had one yet.").assertIsDisplayed()
        rule.onNodeWithText("How to get a reading").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Start a run").performScrollTo().performClick()
        assertEquals(1, runs)
    }

    @Test fun seriesScreenShowsHeroRangeAndMovers() {
        var backs = 0
        rule.setContent { ElioTheme(false) { SeriesDetailScreen(DetailSamples.hrv) { backs++ } } }
        rule.onNodeWithText("Steady and in your range.").assertIsDisplayed()
        rule.onNodeWithText("What moves it").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Your lowest lately, 49 ms on Thu 10 Dec, came after a 3h 52 night.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backs)
    }

    @Test fun seriesWithoutBandRenders() {
        rule.setContent { ElioTheme(true) { SeriesDetailScreen(DetailSamples.vo2) {} } }
        rule.onNodeWithText("One reading so far.").assertIsDisplayed()
        rule.onNodeWithText("How to get more readings").performScrollTo().assertIsDisplayed()
    }

    @Test fun seriesTicksAreDatedWithTodayLast() {
        val t = seriesTicks(DetailSamples.hrv)
        assertEquals(4, t.size)
        assertEquals(0 to "15 Nov", t.first())
        assertEquals(29 to "Today", t.last())
        assertEquals(listOf(0 to "2 days ago", 1 to "Today"), seriesTicks(DetailSamples.hrv.copy(series = listOf(1f, 2f), dates = emptyList())))
        assertEquals(emptyList<Pair<Int, String>>(), seriesTicks(DetailSamples.vo2))
        assertEquals("Thu 10 Dec", pointDate(java.time.LocalDate.of(2026, 12, 10), DetailSamples.today))
        assertEquals("Today", shortDate(DetailSamples.today, DetailSamples.today))
    }

    @Test fun regularityUsualLabelsStayInsidePlot() {
        assertEquals(0f, usualLabelTop(true, 5f, 20f, 180f, 12f, 13f, 2f), 0.01f)
        assertEquals(168f, usualLabelTop(false, 170f, 8f, 180f, 12f, 13f, 2f), 0.01f)
    }
}
