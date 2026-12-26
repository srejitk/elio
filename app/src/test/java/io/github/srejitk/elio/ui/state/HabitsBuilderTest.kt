package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitDay
import io.github.srejitk.elio.ui.screens.habits.HabitSamples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HabitsBuilderTest {
    @Test fun aClearLossNamesTheHabitTheGapAndWhatToTry() {
        val s = HabitSamples.worse
        assertEquals(HabitsKind.WORSE, s.kind)
        assertEquals("Your nights look worse after alcohol", s.title)
        assertTrue(s.line, s.line.startsWith("On nights after alcohol, you slept ") && "HRV was" in s.line)
        assertEquals("Worth a try: an alcohol-free evening.", s.next)
        assertNull(s.reads.first { it.habit == Habit.ALCOHOL }.aside)
    }

    @Test fun whatElseCouldExplainAGapIsSaidBesideIt() {
        val aside = HabitSamples.weekend.reads.first { it.habit == Habit.ALCOHOL }.aside!!
        assertTrue(aside, "late meal" in aside && "weekend" in aside)
    }

    @Test fun thinDataSaysHowManyNightsThereAreAndClaimsNothing() {
        val s = HabitSamples.early
        assertEquals("Too early to say", s.title)
        assertNull(s.next)
        assertTrue(s.reads.all { it.rows.isEmpty() })
        assertTrue(s.line, s.line.endsWith("so far. Elio compares them at 5 of each."))
    }

    @Test fun daysWithNoneAreNotCalledUnclear() = assertEquals(HabitsKind.EARLY, HabitSamples.noneYet.kind)

    @Test fun noDifferenceAsksForNothing() {
        assertEquals(HabitsKind.UNCLEAR, HabitSamples.unclear.kind)
        assertNull(HabitSamples.unclear.next)
        assertTrue(HabitSamples.unclear.notes.any { "small effect can stay hidden" in it })
    }

    @Test fun aDayWithNoneReadsApartFromOneNotLogged() {
        val today = LocalDate.of(2026, 12, 14)
        val s = HabitsBuilder.build(HabitsInput(today, listOf(HabitDay(today.minusDays(1), emptySet()), HabitDay(today.minusDays(2), setOf(Habit.LATE_MEAL, Habit.ALCOHOL))), emptyList()))
        assertEquals("Yesterday: none of these", s.yesterday.line)
        assertEquals("Saturday 12 December: alcohol, late meal", s.days[4].line)
        assertEquals("Friday 11 December: not logged", s.days[3].line)
        assertFalse("today is not over", s.days.last().canBeNone)
    }
}
