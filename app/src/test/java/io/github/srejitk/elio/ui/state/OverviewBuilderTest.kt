package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.ui.screens.trends.OverviewSamples
import org.junit.Assert.*
import org.junit.Test

class OverviewBuilderTest {
    private fun build(i: OverviewInput) = OverviewBuilder.build(i)
    private fun OverviewUi.value(l: OverviewLane) = lanes[l.ordinal].value
    private fun OverviewUi.flagged(l: OverviewLane) = lanes[l.ordinal].flags.indices.filter { lanes[l.ordinal].flags[it] }
    private val fine = listOf(440, 446, 438, 451, 444, 436, 447)

    @Test fun shortSleepAsksForTheBedtime() {
        val u = build(OverviewSamples.shortSleep)
        assertEquals(OverviewKind.SLEEP, u.kind)
        assertEquals("Lights out by 23:30", u.hero.title)
        assertEquals("That gives you about 7h 05 asleep, an hour more than you get now. Your coffee times are already fine.", u.hero.why)
        assertEquals("Recovery dipped with your two shortest nights.", u.line)
        assertEquals("6h 02 a night, need 7h 22", u.value(OverviewLane.SLEEP))
        assertEquals("All before 14:20", u.value(OverviewLane.COFFEE))
        assertEquals("Dipped, now back to usual", u.value(OverviewLane.RECOVERY))
        assertEquals("Over 900 on Thu and Sat", u.value(OverviewLane.ACTIVITY))
        assertEquals(listOf(1, 2), u.flagged(OverviewLane.SLEEP))
        assertEquals(OverviewLinkUi(1, 2, OverviewLane.SLEEP, OverviewLane.RECOVERY), u.link)
        assertEquals("A big day on a short night.", u.stories[2])
        assertEquals("3h 52 asleep, 3h 30 short", u.lanes[1].selected[2])
    }

    @Test fun lateCoffeeWinsOverShortSleepWhenThoseNightsAreShorter() {
        val u = build(OverviewSamples.lateCoffee)
        assertEquals(OverviewKind.COFFEE, u.kind)
        assertEquals("Last coffee by 14:20", u.hero.title)
        assertEquals("You slept 3h 39 after the two later cups, and 7h 00 on other nights. Two nights isn’t proof, so Elio keeps checking.", u.hero.why)
        assertEquals("Past 14:20 on 2 days", u.value(OverviewLane.COFFEE))
        assertEquals(OverviewLinkUi(1, 2, OverviewLane.COFFEE, OverviewLane.RECOVERY), u.link)
    }

    @Test fun oneLateCupOrNoDifferenceIsNotBlamed() {
        assertEquals(OverviewKind.SLEEP, build(OverviewSamples.input(late = setOf(1))).kind)
        // late on two days whose nights were as long as the rest
        val u = build(OverviewSamples.input(sleep = fine, hrv = List(7) { 58 }, pts = List(7) { 500 }, late = setOf(1, 2)))
        assertEquals(OverviewKind.STEADY, u.kind)
        assertEquals("The odd day stood out, but it isn’t a pattern. Keep your routine.", u.hero.why)
    }

    @Test fun lateCoffeeIsNeverCalledFine() =
        assertFalse(build(OverviewSamples.input(late = setOf(1))).hero.why.contains("coffee times"))

    @Test fun overBudgetBeforeLowRecoveryAsksForAnEasyDay() {
        val u = build(OverviewSamples.overBudget)
        assertEquals(OverviewKind.ACTIVITY, u.kind)
        assertEquals("Keep today under 810 pts", u.hero.title)
        assertTrue(u.hero.why, u.hero.why.startsWith("Saturday and Sunday both went over budget, and recovery"))
        assertEquals("Below usual for 2 mornings", u.value(OverviewLane.RECOVERY))
        assertEquals("210 of 810 pts so far", u.lanes[3].selected[6])
        assertEquals(OverviewLinkUi(4, 6, OverviewLane.RECOVERY, OverviewLane.ACTIVITY), u.link)
    }

    @Test fun aSpentBudgetIsNotAskedToStayUnder() {
        val u = build(OverviewSamples.input(fine, listOf(59, 58, 60, 57, 58, 50, 49), listOf(620, 700, 680, 760, 1180, 1240, 850), todayBudget = 810))
        assertEquals("Rest for the rest of today", u.hero.title)
    }

    @Test fun lowRecoveryWithNoCauseSaysSo() {
        val u = build(OverviewSamples.lowForNoReason)
        assertEquals(OverviewKind.WATCH, u.kind)
        assertNull(u.link)
        assertTrue(u.hero.why.contains("don’t explain it"))
    }

    @Test fun oldLowReadingsDoNotCountAsNow() {
        val u = build(OverviewSamples.input(fine, listOf(59, 58, 50, 49, null, null, null), List(7) { 500 }))
        assertEquals(OverviewKind.STEADY, u.kind)
    }

    @Test fun steadyWeekNamesOnlyWhatItHas() {
        val all = build(OverviewSamples.steady)
        assertEquals(OverviewKind.STEADY, all.kind)
        assertEquals("Sleep, recovery, activity and coffee all sit where they should. Keep your routine.", all.hero.why)
        assertNull(all.hero.cta)
        val some = build(OverviewSamples.input(fine, List(7) { null }, List(7) { 500 }, List(7) { null }))
        assertEquals("Sleep and activity both sit where they should. Keep your routine.", some.hero.why)
        assertEquals("None logged", some.value(OverviewLane.COFFEE))
        assertEquals("No HRV recorded", some.value(OverviewLane.RECOVERY))
    }

    @Test fun firstWeekFlagsNothing() {
        val u = build(OverviewSamples.firstWeek)
        assertEquals(OverviewKind.LEARNING, u.kind)
        assertEquals(4, u.nightsLearned)
        assertTrue(u.lanes.all { l -> l.flags.none { it } })
        assertEquals("Usual range from night 14", u.value(OverviewLane.RECOVERY))
        assertEquals("Budget is an estimate, ~900", u.value(OverviewLane.ACTIVITY))
    }

    @Test fun tooFewNightsAsksForTheStrap() {
        assertEquals("Only 2 nights were recorded this week. Elio needs 3 to see how your days fit together.", build(OverviewSamples.twoNights).hero.why)
        val none = build(OverviewSamples.nothing)
        assertEquals(OverviewKind.NO_NIGHTS, none.kind)
        assertTrue(none.stories.all { it == "Nothing recorded." })
    }

    @Test fun aSleepGoalThatIsTooShortIsTheThingToChange() {
        val u = build(OverviewSamples.shortSleep.copy(hasSleepGoal = true, targetAsleepMin = 370))
        assertEquals("Make room for more sleep", u.hero.title)
        assertEquals(OverviewAction.SLEEP_GOAL, u.hero.action)
    }

    @Test fun easingTowardTheTargetNamesTonight() {
        assertTrue(build(OverviewSamples.shortSleep.copy(tonightBed = "00:15")).hero.why.endsWith("Start with 00:15 tonight."))
    }

    @Test fun theSetLineIsHonestAboutReminders() {
        assertEquals("Set. Your wind-down reminder comes at 22:45.", build(OverviewSamples.shortSleep).hero.setLine)
        assertEquals("Set. The wind-down reminder is off in You.", build(OverviewSamples.shortSleep.copy(windDownAt = null)).hero.setLine)
        assertEquals("Set. The last call reminder is off in You.", build(OverviewSamples.lateCoffee.copy(lastCallNudge = false)).hero.setLine)
    }
}
