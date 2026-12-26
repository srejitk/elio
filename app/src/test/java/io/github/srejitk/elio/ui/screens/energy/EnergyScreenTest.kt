package io.github.srejitk.elio.ui.screens.energy

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import io.github.srejitk.elio.ui.components.Feedback
import io.github.srejitk.elio.ui.components.LocalFeedback
import io.github.srejitk.elio.ui.state.LoggedDoseUi
import io.github.srejitk.elio.ui.theme.ElioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "+w411dp-h2400dp")
class EnergyScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun checkInTapCallsRating() {
        var got: Int? = null
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, { got = it }, {}) } }
        rule.onNodeWithContentDescription("Rating 4 of 5").performClick()
        assertEquals(4, got)
    }

    @Test fun callbacksAndTexts() {
        var dip: String? = null; var logged = false; var primary: String? = null
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, { logged = true }, { dip = it }, {}, { primary = it }) } }
        rule.onNodeWithText("Energy and caffeine").assertExists()
        rule.onNodeWithText("Synced 06:58").assertExists()
        rule.onNodeWithText("Log coffee").performClick(); assertEquals(true, logged)
        rule.onNodeWithText("Set 15:45 walk").performClick(); assertEquals("walk", primary)
    }

    @Test fun windowsAndCaffeineStripAreLabelled() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) } }
        listOf("Today", "Tap an hour", "Dip", "Second wind", "Wind-down", "Caffeine in you \u00b7 dashed line 40 mg, sleep-safe at bed", "Now").forEach {
            rule.onNodeWithText(it).assertExists()
        }
        // "Sharp" is also the end of the check-in scale
        rule.onAllNodesWithText("Sharp").assertCountEquals(2)
        rule.onNodeWithText("Caffeine at bed").assertExists()
        rule.onNodeWithText("In your afternoon dip until 16:30.").assertExists()
        rule.onNodeWithText("Skip coffee: last call was 14:20.").assertExists()
    }

    @Test fun defaultReadingNamesTheCoffeeAndWhatIsLeftAtBed() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Coffee at 08:30 lifted you most around 10:00 and is mostly gone. About 12 mg will be left at 23:30, under the 40 mg that starts to cost sleep.").assertExists()
    }

    @Test fun tapHourReads() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) } }
        rule.onNode(androidx.compose.ui.test.hasContentDescription("15:00\u201316:00 \u00b7 afternoon dip", substring = true)).performScrollTo().performClick()
        rule.onNode(androidx.compose.ui.test.hasText("15:00\u201316:00 \u00b7 afternoon dip. Caffeine about", substring = true)).assertExists()
        rule.onNodeWithText("Coffee at 08:30 lifted you most around 10:00", substring = true).assertDoesNotExist()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("10:00\u201311:00 \u00b7 sharp", substring = true)).performScrollTo().performClick()
        rule.onNode(androidx.compose.ui.test.hasText("10:00\u201311:00 \u00b7 sharp. Caffeine about", substring = true)).assertExists()
    }

    @Test fun noCoffeeLineWithoutCoffee() {
        val none = EnergySamples.energy.copy(coffeeLine = "")
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(none, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Coffee at 08:30 lifted you most around 10:00", substring = true).assertDoesNotExist()
    }

    @Test fun feltCardShowsHistoryLine() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("How you usually feel").assertExists()
        rule.onNodeWithText("Curve says 15:25; you usually feel it around 15:00. Plan the walk a little early.").assertExists()
    }

    @Test fun feltCardHiddenWithoutHistory() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy.copy(felt = null), {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("How you usually feel").assertDoesNotExist()
        rule.onNodeWithText("How do you feel right now?").assertExists()
    }

    @Test fun dipPickThenAct() {
        var dip: String? = null; var primary: String? = null; var acted = 0
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, { dip = it }, {}, { primary = it; acted++ }) } }
        rule.onNodeWithText("20-min nap").performScrollTo().performClick()
        assertEquals("nap", dip)
        assertEquals(0, acted)
        rule.onNodeWithText("Set 15:45 walk").assertDoesNotExist()
        rule.onNodeWithText("Set 15:45 nap").performClick()
        assertEquals("nap", primary); assertEquals(1, acted)
        rule.onNodeWithText("Set. Elio nudges you at 15:45, and wakes you at 16:05.").assertExists()
        rule.onNodeWithText("Set 15:45 nap").assertDoesNotExist()
        rule.onNodeWithText("Undo").performClick()
        rule.onNodeWithText("Set 15:45 nap").assertExists()
        rule.onNodeWithText("10-min walk").performClick()
        rule.onNodeWithText("Set 15:45 walk").performClick()
        assertEquals("walk", primary)
        rule.onNodeWithText("Set. Elio nudges you at 15:45. 20 pts come from your reserve.").assertExists()
    }

    @Config(qualifiers = "+w360dp-h2400dp")
    @Test fun allFiveRatingsVisibleOnPhoneWidth() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) } }
        (1..5).forEach { rule.onNodeWithContentDescription("Rating $it of 5").assertIsDisplayed() }
    }

    private val at1040 = { Instant.parse("2026-10-21T10:40:00Z") }

    @Test fun presetLogs95Now() {
        var mg: Int? = null; var ago: Int? = null
        rule.setContent { ElioTheme(dark = false) { LogCoffeeContent(EnergySamples.logCoffee, { m, a -> mg = m; ago = a }, at1040) } }
        rule.onNodeWithText("Now · 10:40").assertExists()
        rule.onNodeWithText("Log coffee, 95 mg").performClick()
        assertEquals(95, mg)
        assertEquals(0, ago)
    }

    @Test fun otherPresetLogsItsOwnMg() {
        var mg: Int? = null
        rule.setContent { ElioTheme(dark = false) { LogCoffeeContent(EnergySamples.logCoffee, { m, _ -> mg = m }, at1040) } }
        rule.onNode(hasText("Espresso") and hasClickAction()).performClick()
        rule.onNodeWithText("Log espresso, 65 mg").performClick()
        assertEquals(65, mg)
    }

    @Test fun earlierTimeLogsMinutesAgo() {
        var ago: Int? = null
        rule.setContent { ElioTheme(dark = false) { LogCoffeeContent(EnergySamples.logCoffee, { _, a -> ago = a }, at1040, initialAt = Instant.parse("2026-10-21T09:40:00Z")) } }
        rule.onNodeWithText("09:40").assertExists()
        rule.onNodeWithText("Log coffee, 95 mg").performClick()
        assertEquals(60, ago)
    }

    @Test fun pickableTimesStayWithinTheLogicalDay() {
        val now = Instant.parse("2026-10-21T00:45:00Z")
        val start = windowStart(EnergySamples.logCoffee.dayStartMs, now)
        assertEquals(Instant.parse("2026-10-21T00:00:00Z"), start)
        assertEquals(Pick.Ok(Instant.parse("2026-10-21T00:30:00Z")), resolvePick(0, 30, now, java.time.ZoneOffset.UTC, start))
        // 23:45 would be yesterday, before the day started; 10:00 is ahead of now
        assertEquals(Pick.Future, resolvePick(23, 45, now, java.time.ZoneOffset.UTC, start))
        assertEquals(Pick.Future, resolvePick(10, 0, now, java.time.ZoneOffset.UTC, start))
    }

    @Test fun yesterdayEveningIsOfferedBeforeTheDayRolls() {
        // 00:45 on the 22nd but the logical day (and its 00:00 start) is still the 21st
        val now = Instant.parse("2026-10-22T00:45:00Z")
        val start = windowStart(EnergySamples.logCoffee.dayStartMs, now)
        val at = (resolvePick(22, 45, now, java.time.ZoneOffset.UTC, start) as Pick.Ok).at
        var ago: Int? = null
        rule.setContent { ElioTheme(dark = false) { LogCoffeeContent(EnergySamples.logCoffee, { _, a -> ago = a }, { now }, initialAt = at) } }
        rule.onNodeWithText("22:45 yesterday").assertExists()
        rule.onNodeWithText("Log coffee, 95 mg").performClick()
        assertEquals(120, ago)
    }

    @Test fun clockIsLiveNotFromTheLastRefresh() {
        var t = Instant.parse("2026-10-21T10:40:00Z")
        var ago: Int? = null
        rule.setContent { ElioTheme(dark = false) { LogCoffeeContent(EnergySamples.logCoffee, { _, a -> ago = a }, { t }, initialAt = Instant.parse("2026-10-21T10:25:00Z")) } }
        // the sheet was open for a while: the tap reads the clock again
        t = Instant.parse("2026-10-21T10:55:00Z")
        rule.onNodeWithText("Log coffee, 95 mg").performClick()
        assertEquals(30, ago)
    }

    @Test fun doubleTapOnLogCallsOnce() {
        var calls = 0
        rule.setContent { ElioTheme(dark = false) { LogCoffeeContent(EnergySamples.logCoffee, { _, _ -> calls++ }, at1040) } }
        rule.onNodeWithText("Log coffee, 95 mg").performClick()
        rule.onNodeWithText("Log coffee, 95 mg").performClick()
        assertEquals(1, calls)
    }

    @Test fun timeRowOpensDialog() {
        rule.setContent { ElioTheme(dark = false) { LogCoffeeContent(EnergySamples.logCoffee, { _, _ -> }, at1040) } }
        rule.onNodeWithText("Time").performClick()
        rule.onNodeWithText("When did you have it?").assertIsDisplayed()
        rule.onNodeWithText("Today 10:40, just now.").assertIsDisplayed()
        rule.onNodeWithText("Set").performClick()
        rule.onNodeWithText("When did you have it?").assertDoesNotExist()
    }

    @Test fun noCaffeineShowsEmptyLine() {
        val st = EnergySamples.energy.copy(caffeine = EnergySamples.energy.caffeine.map { it.copy(mg = 0f) })
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(st, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("No caffeine logged today").assertIsDisplayed()
    }

    @Test fun otherAmountRejects0And501() {
        // Cold coffee (120 mg) starts the sheet; the stepper clamps to 5..500 instead of a typed-field error.
        rule.setContent { ElioTheme(dark = false) { LogCoffeeContent(EnergySamples.logCoffee, { _, _ -> }, at1040, initialMg = 120) } }
        rule.onNodeWithContentDescription("Decrease Cold coffee").performClick()
        repeat(22) { rule.onNodeWithContentDescription("Decrease Custom").performClick() }
        rule.onNodeWithText("5").assertExists()
        rule.onNodeWithText("Log custom, 5 mg").assertExists()
        rule.onNodeWithContentDescription("Decrease Custom").assertIsNotEnabled()
        repeat(23) { rule.onNodeWithContentDescription("Increase Custom").performClick() }
        rule.onNodeWithContentDescription("Increase Cold coffee").performClick()
        repeat(75) { rule.onNodeWithContentDescription("Increase Custom").performClick() }
        rule.onNodeWithText("500").assertExists()
        rule.onNodeWithText("Log custom, 500 mg").assertExists()
        rule.onNodeWithContentDescription("Increase Custom").assertIsNotEnabled()
    }

    @Test fun loggedDosesStillShown() {
        var removed: LoggedDoseUi? = null
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}, onDeleteDose = { removed = it }) } }
        rule.onNodeWithText("Logged today").assertExists()
        rule.onNodeWithText("08:30").assertExists()
        rule.onNodeWithText("Coffee").assertExists()
        rule.onNodeWithText("95 mg").assertExists()
        rule.onNodeWithContentDescription("Remove 95 mg at 08:30").performClick()
        assertEquals(LoggedDoseUi(1_000L, 95, "08:30", "Coffee"), removed)
    }

    @Test fun loggedTodayEmptyStateSaysSo() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy.copy(loggedToday = emptyList()), {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Nothing logged yet. Tap Log coffee when you have one.").assertExists()
    }

    @Test fun checkInExplainsWhatItDoes() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Saved.").assertExists()
    }

    @Test fun ratingTapConfirmsWithHaptic() {
        var confirms = 0; var got = 0
        val fb = object : Feedback { override fun confirm() { confirms++ } }
        rule.setContent {
            ElioTheme(dark = false) {
                CompositionLocalProvider(LocalFeedback provides fb) { EnergyScreen(EnergySamples.energy, {}, {}, {}, { got = it }, {}) }
            }
        }
        rule.onNodeWithContentDescription("Rating 5 of 5").performClick()
        assertEquals(5, got); assertEquals(1, confirms)
        // changing the answer is another tap
        rule.onNodeWithContentDescription("Rating 2 of 5").performClick()
        assertEquals(2, got); assertEquals(2, confirms)
    }

    @Test fun ratingAndDipOptionsAnnounceTheirSelection() {
        rule.setContent { ElioTheme(dark = false) { EnergyScreen(EnergySamples.energy, {}, {}, {}, {}, {}) } }
        val four = rule.onNodeWithContentDescription("Rating 4 of 5")
        four.assertIsNotSelected()
        four.performClick()
        four.assertIsSelected()
        rule.onNodeWithContentDescription("Rating 3 of 5").assertIsNotSelected()
        val dip = EnergySamples.energy.dipOptions.first()
        val row = rule.onNode(androidx.compose.ui.test.hasText(dip.title, substring = true) and androidx.compose.ui.test.isSelectable())
        row.performScrollTo().performClick()
        row.assertIsSelected()
    }
}
