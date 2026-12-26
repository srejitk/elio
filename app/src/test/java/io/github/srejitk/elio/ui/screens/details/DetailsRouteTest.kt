package io.github.srejitk.elio.ui.screens.details

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.srejitk.elio.ui.screens.detail.DetailSamples
import io.github.srejitk.elio.ui.screens.energy.EnergySamples
import io.github.srejitk.elio.ui.screens.sleep.SleepSamples
import io.github.srejitk.elio.ui.state.DetailMetric
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DetailsRouteTest {
    @get:Rule val rule = createComposeRule()

    private val all = DetailsStates(
        SleepSamples.mon14, DetailSamples.stages, DetailSamples.regularity, DetailSamples.hrv, DetailSamples.vo2, EnergySamples.energy,
    )

    @Test fun nullStateDropsChip() {
        val s = all.copy(stages = null, vo2 = null)
        assertEquals(
            listOf(DetailMetric.SLEEP, DetailMetric.REGULARITY, DetailMetric.HRV, DetailMetric.ENERGY), s.available(),
        )
        assertEquals("Not from your device", all.copy(hrv = DetailSamples.hrvNoDevice).span(DetailMetric.HRV))
        assertEquals("Last 14 nights · synced 06:58", all.copy(syncedAt = "06:58").span(DetailMetric.SLEEP))
        assertEquals("Heart rate variability", detailTitle(DetailMetric.HRV))
    }

    @Test fun spanNightCountMatchesData() {
        val n = SleepSamples.mon14.nights.size
        assertEquals("Last $n nights", all.span(DetailMetric.SLEEP))
        val three = SleepSamples.mon14.copy(nights = SleepSamples.mon14.nights.takeLast(3))
        assertEquals("Last 3 nights", all.copy(sleep = three).span(DetailMetric.SLEEP))
        val reg = DetailSamples.regularity
        assertEquals("Last ${maxOf(reg.bedHours.size, reg.wakeHours.size)} nights", all.span(DetailMetric.REGULARITY))
        val h = DetailSamples.hrv
        assertEquals("Last ${minOf(30, h.series.size)} nights", all.span(DetailMetric.HRV))
    }

    @Test fun detailsHeaderSitsBelowStatusBar() {
        val bar = 80
        lateinit var host: android.view.View
        rule.setContent {
            host = androidx.compose.ui.platform.LocalView.current
            ElioTheme(false) { DetailsRoute(DetailMetric.SLEEP, all, {}, DetailsActions()) }
        }
        rule.runOnUiThread {
            val ins = androidx.core.view.WindowInsetsCompat.Builder()
                .setInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars(), androidx.core.graphics.Insets.of(0, bar, 0, 0))
                .setVisible(androidx.core.view.WindowInsetsCompat.Type.statusBars(), true).build()
            androidx.core.view.ViewCompat.dispatchApplyWindowInsets(host.rootView, ins)
        }
        rule.waitForIdle()
        val top = rule.onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot.top
        org.junit.Assert.assertTrue("header top $top must be below status bar $bar", top >= bar)
    }

    @Test fun spanWithoutSyncOmitsIt() {
        assertEquals("Last 14 nights", all.span(DetailMetric.SLEEP))
        assertEquals("Last 30 nights", all.span(DetailMetric.HRV))
        assertEquals("Last night", all.span(DetailMetric.STAGES))
        assertEquals("Today", all.span(DetailMetric.ENERGY))
        assertEquals("Today \u00b7 Mon 14 Dec \u00b7 15:30", all.copy(energyNow = "Mon 14 Dec \u00b7 15:30").span(DetailMetric.ENERGY))
    }

    @Test fun switchesSleepToHrv() {
        var backs = 0
        rule.setContent {
            ElioTheme(false) { DetailsRoute(DetailMetric.SLEEP, all, { backs++ }, DetailsActions()) }
        }
        rule.onNodeWithText("HRV").performClick()
        rule.onNodeWithText("Heart rate variability").assertIsDisplayed()
        rule.onNodeWithText("Steady and in your range.", substring = true).assertIsDisplayed()
    }

    @Test fun energyCheckInReachesActions() {
        var rated = 0
        rule.setContent {
            ElioTheme(false) { DetailsRoute(DetailMetric.ENERGY, all, {}, DetailsActions(onCheckIn = { rated = it })) }
        }
        rule.onNodeWithContentDescription("Rating 4 of 5").performScrollTo().performClick()
        assertEquals(4, rated)
    }
}
