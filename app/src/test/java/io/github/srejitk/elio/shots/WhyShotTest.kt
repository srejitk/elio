package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.why.WhyDesign
import io.github.srejitk.elio.ui.screens.why.WhyScreen
import io.github.srejitk.elio.ui.state.ContributorUi
import io.github.srejitk.elio.ui.state.WhyState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WhyShotTest {
    @Test fun whyDefault() = shoot("why", "default") { WhyScreen(WhyDesign.default, {}, {}, foot = WhyDesign.defaultFoot) }

    @Test fun whyNodata() = shoot("why", "nodata") { WhyScreen(WhyDesign.nodata, {}, {}, foot = WhyDesign.nodataFoot) }

    @Test fun whyLoading() = shoot("why", "loading") { WhyScreen(WhyDesign.default, {}, {}, loading = true) }

    @Test fun whyError() = shoot("why", "error") { WhyScreen(WhyDesign.default, {}, {}, error = true) }

    @Test fun whyDefaultFont130() = shoot("why", "default-font130", fontScale = 1.3f) { WhyScreen(WhyDesign.default, {}, {}, foot = WhyDesign.defaultFoot) }

    private val hardDay = WhyState(
        "Keep it steady after yesterday", "830 pts today, usual 950",
        listOf(
            ContributorUi("Sleep", "7h 29, need met", "0", "sleep"), ContributorUi("Recovery signal", "HRV 58 ms, in your range", "0", "hrv"),
            ContributorUi("Resting heart", "54 bpm, breathing normal", "0", null),
            ContributorUi("Legs", "Over budget yesterday, so ease in", "\u2212120 pts", null, -120),
        ),
        summary = "120 pts lower than usual: yesterday went over budget.", usualPts = 950, todayPts = 830, reservePts = 249,
        foot = "Your budget goes back to usual tomorrow if today stays inside it.",
    )

    @Test fun whyHardDay() = shoot("why", "hard-day") { WhyScreen(hardDay, {}, {}) }

    @Test fun whyHardDayFont130() = shoot("why", "hard-day-font130", fontScale = 1.3f) { WhyScreen(hardDay, {}, {}) }

    private val shortNights = hardDay.copy(
        directive = "Keep it easy after short nights", budgetLine = "740 pts today, usual 920",
        contributors = listOf(
            ContributorUi("Sleep", "5h 30, 2h 10 short of need. Your last 4 nights were all short", "\u2212180 pts", "sleep", -180),
            ContributorUi("Recovery signal", "HRV 58 ms, in your range", "0", "hrv"),
            ContributorUi("Resting heart", "54 bpm, breathing normal", "0", null),
            ContributorUi("Legs", "Fresh", "", null),
        ),
        summary = "180 pts lower than usual: your last 4 nights were all short.", usualPts = 920, todayPts = 740,
        foot = "Two nights in a row within an hour of your need bring your budget back to usual.",
    )

    @Test fun whyShortNights() = shoot("why", "short-nights") { WhyScreen(shortNights, {}, {}) }

    @Test fun whyShortNightsFont130() = shoot("why", "short-nights-font130", fontScale = 1.3f) { WhyScreen(shortNights, {}, {}) }
}
