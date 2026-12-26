package io.github.srejitk.elio.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YourWeekBuilderTest {
    private fun input(
        nights: List<Int?> = listOf(449, 414, 205, 232, 402, 399, 434),
        last: Int? = 400, onTarget: Int = 4, bedSd: Int? = 35, rhr: Int? = -2, workouts: Int = 4,
        pts: List<Int?> = listOf(820, 640, 910, 700, 1020, 560, 700), usual: Int? = 5100, wind: String? = "22:30",
    ) = YourWeekInput("Mon 7 – Sun 13 Dec", nights, 442, last, onTarget, bedSd, rhr, workouts, 186, 0, pts, 900, usual, emptyList(), "23:30", "23:10", wind)

    @Test fun shortWeek() {
        val ui = YourWeekBuilder.build(input())
        assertEquals("Sleep averages 1h 20 under your need", ui.headline)
        assertEquals("Sleep · 7 of 7 nights", ui.eyebrow)
        assertEquals(FocusKind.MORE, ui.focus.kind)
        assertEquals("Add 1h 20 a night: aim for your 23:30 target bedtime on 5 of 7 nights.", ui.focus.text)
        assertEquals("7h29", ui.nights[0].label)
        assertEquals(true, ui.nights[0].met)
        assertEquals("6h 02 a night against 7h 22. Down 38 min on last week.", ui.subline)
    }

    @Test fun aSetFocusNamesTheReminderThatComes() {
        assertEquals("Set. Your wind-down reminder comes at 22:30.", YourWeekBuilder.build(input()).focus.setLine)
        assertEquals("Set. The wind-down reminder is off in You.", YourWeekBuilder.build(input(wind = null)).focus.setLine)
    }

    @Test fun goodWeek() {
        val ui = YourWeekBuilder.build(input(nights = listOf(452, 446, 461, 438, 455, 470, 441), last = 436, onTarget = 6, bedSd = 12, rhr = -1, workouts = 3))
        assertEquals("Sleep averages about what you need", ui.headline)
        assertEquals(FocusKind.KEEP, ui.focus.kind)
        assertEquals("Good week. Keep your routine.", ui.focus.text)
        assertNull(ui.focus.button)
        assertEquals("Sleep averaged 7h 32 against a need of 7h 22, up 16 min on last week", ui.wentWell)
    }

    @Test fun twoNights() {
        val ui = YourWeekBuilder.build(input(nights = listOf(null, null, null, null, null, 420, 431), last = null))
        assertEquals("Only 2 nights recorded so far", ui.headline)
        assertNull(ui.wentWell)
        assertEquals(FocusKind.STRAP, ui.focus.kind)
        assertEquals("Elio needs 3 nights before it can call a trend.", ui.subline)
        assertEquals("Remind me at bedtime", ui.focus.button)
        assertEquals("Elio will remind you at 23:10 each night this week to put your strap on.", ui.focus.setLine)
    }

    @Test fun noNights() {
        assertEquals("No sleep recorded in the last 7 days", YourWeekBuilder.build(input(nights = List(7) { null })).headline)
    }

    @Test fun sameAsLastWeek() {
        val ui = YourWeekBuilder.build(input(nights = List(7) { 440 }, last = 436))
        assertEquals("7h 20 a night against 7h 22. Same as last week.", ui.subline)
        val up = YourWeekBuilder.build(input(nights = List(7) { 440 }, last = 434))
        assertEquals("7h 20 a night against 7h 22. Up 6 min on last week.", up.subline)
    }

    @Test fun pointsAboutUsual() {
        // total 5350 vs 5100: 4.9% -> about
        val about = YourWeekBuilder.build(input(pts = listOf(800, 800, 800, 800, 800, 800, 550)))
        assertEquals("About your usual week (5,100).", about.pointsLine)
        val above = YourWeekBuilder.build(input(pts = listOf(900, 900, 900, 900, 900, 900, 900), usual = 5000))
        assertEquals("26% above your usual week (5,000).", above.pointsLine)
        val below = YourWeekBuilder.build(input(pts = listOf(500, 500, 500, 500, 500, 500, 500), usual = 5000))
        assertEquals("30% below your usual week (5,000).", below.pointsLine)
        assertEquals("Not enough history yet to compare with your usual. 2 days over budget.", YourWeekBuilder.build(input(usual = null)).pointsLine)
        assertEquals("About your usual week (5,300). 2 days over budget.", YourWeekBuilder.build(input(usual = 5300)).pointsLine)
    }

    @Test fun wentWellOrder() {
        val poor = listOf(300, 300, 300, 300, 300, 300, 300)
        assertEquals("Within 15 min of your 23:30 target bedtime on 5 of 7 nights", YourWeekBuilder.build(input(nights = poor, onTarget = 5)).wentWell)
        assertEquals("Bedtime held within 20 min", YourWeekBuilder.build(input(nights = poor, onTarget = 2, bedSd = 20)).wentWell)
        assertEquals("Resting heart rate is 2 bpm lower than last week", YourWeekBuilder.build(input(nights = poor, onTarget = 2, bedSd = 40)).wentWell)
        assertEquals("4 sessions this week", YourWeekBuilder.build(input(nights = poor, onTarget = 2, bedSd = 40, rhr = 0)).wentWell)
        assertEquals("7 nights recorded", YourWeekBuilder.build(input(nights = poor, onTarget = 2, bedSd = 40, rhr = 0, workouts = 1)).wentWell)
        val near = List(7) { 430 }
        assertEquals(FocusKind.HIT, YourWeekBuilder.build(input(nights = near, onTarget = 2)).focus.kind)
        assertEquals("Aim for your 23:30 target bedtime on 5 of 7 nights. You made it on 2.", YourWeekBuilder.build(input(nights = near, onTarget = 2)).focus.text)
    }
}
