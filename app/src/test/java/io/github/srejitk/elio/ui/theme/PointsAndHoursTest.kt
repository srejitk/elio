package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.srejitk.elio.ui.screens.detail.shiftText
import io.github.srejitk.elio.ui.screens.why.WhyScreen
import io.github.srejitk.elio.ui.screens.why.budgetLinePts
import io.github.srejitk.elio.ui.state.WeekBuilder
import io.github.srejitk.elio.ui.state.WhyState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Decisions from 2026-11-17: points always carry the thousands comma, and whole hours keep the space ("2 h"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PointsAndHoursTest {
    @get:Rule val rule = createComposeRule()

    @Test fun wholeHourShiftsKeepTheSpace() {
        assertEquals("2 h", shiftText(120))
        assertEquals("1 h", shiftText(58 + 2))
        assertEquals("1h 25", shiftText(85))
        assertEquals("45 min", shiftText(45))
    }

    @Test fun pointLinesUseTheComma() {
        assertEquals("1,240 left today", WeekBuilder.leftLine(1240, 0))
        assertEquals("1,050 past today", WeekBuilder.leftLine(0, 1050))
        assertEquals("Ease off now. 1,200 pts past the plan for this session.", WeekBuilder.liveGuidance("", 3, null, false, overPlan = 1200))
    }

    @Test fun whyReadsABudgetLineWithCommas() {
        val st = WhyState("Your usual budget today.", "1,240 pts today, usual 1,300", emptyList())
        // the screen still draws with the comma'd line
        rule.setContent { ElioTheme(false) { WhyScreen(st, {}, {}) } }
        rule.onNodeWithText("Your usual budget today.").assertExists()
        assertEquals(1240, budgetLinePts(st.budgetLine, 1))
        assertEquals(1300, budgetLinePts(st.budgetLine, 2))
        assertEquals(900, budgetLinePts("900 pts today, usual 940", 1))
    }
}
