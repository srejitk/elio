package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.ui.screens.week.NightUi
import io.github.srejitk.elio.ui.screens.week.WeekSleepUi
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TrendsBuilderTest {
    private val mon14 = LocalDate.of(2026, 12, 14)
    private val names = listOf("Tue", "Wed", "Thu", "Fri", "Sat", "Sun", "Mon")
    private val mins = listOf(414, 205, 232, 402, 399, 434, 449)
    private val pts = listOf(820, 640, 910, 700, 1020, 560, 577)
    private val hrv = List(23) { Float.NaN } + listOf(58f, 51f, 49f, 56f, 57f, 58f, 56f)

    private val week = WeekState("Week", "", emptyList(), range = "8–14 Dec",
        sleepCard = WeekSleepUi("Sleep averaged 5h 45", "1h 20 under your need, last 7 nights",
            names.mapIndexed { i, n -> NightUi(n, "", mins[i], i == 6) }, 442, "7h 22"))
    private val body = BodyState("", "", MetricUi("HRV", "56", "ms", ""), hrv, "your range 55–64", emptyList(), emptyList(), "", "",
        names.mapIndexed { i, n -> ActivityDayUi(n, mon14.minusDays(6L - i), pts[i], i == 6) }, "", activityBudget = 900)

    private val t = TrendsBuilder.build(week, body, mon14)

    @Test fun storyWeek() {
        assertEquals(listOf("Tu", "We", "Th", "Fr", "Sa", "Su", "Mo"), t.nights.map { it.label })
        assertEquals(442, t.needMin)
        assertEquals(listOf("Mo"), t.nights.filter { it.met }.map { it.label })
        assertTrue(t.nights.last().today)
        assertEquals("8–14 Dec", t.range)
        assertEquals("Avg 6h 02", t.sleepRight)
    }

    @Test fun overBudgetDays() {
        assertEquals(900, t.budget)
        assertEquals(listOf("Th", "Sa"), t.days.filter { it.over }.map { it.label })
        assertEquals(listOf(910, 1020), t.days.filter { it.over }.map { it.pts })
        assertTrue(t.days.last().today)
        assertEquals(LocalDate.of(2026, 12, 12), t.bigDay)
        assertEquals("Sat 1,020", t.bigDayLabel)
    }

    @Test fun hrvBand() {
        assertEquals(listOf<Int?>(58, 51, 49, 56, 57, 58, 56), t.hrv)
        assertEquals(55, t.hrvLow); assertEquals(64, t.hrvHigh)
        assertEquals(49, t.hrv.filterNotNull().min())
        assertEquals(2, t.hrv.indexOf(49))
    }

    @Test fun noDataIsQuiet() {
        val e = TrendsBuilder.build(WeekState("W", "", emptyList()), body.copy(hrvSeries = emptyList(), hrvRange = "–", activityBars = emptyList()), mon14)
        assertTrue(e.nights.isEmpty()); assertEquals("", e.sleepRight); assertNull(e.hrvLow); assertNull(e.bigDay); assertEquals("", e.pointsLine)
    }
}
