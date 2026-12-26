package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.PlanDay
import io.github.srejitk.elio.engine.PlanPart
import io.github.srejitk.elio.ui.screens.plancheck.PlanCheckSamples
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PlanCheckBuilderTest {
    private fun ui(kept: Int, other: Int, hrv: Double? = 55.0) = PlanCheckBuilder.build(PlanCheckInput(
        (0 until kept + other).map { PlanDay(LocalDate.of(2026, 11, 1).plusDays(it.toLong()), mapOf(PlanPart.BUDGET to (it < kept)), null, hrv, null) },
        emptyMap(), mapOf(PlanPart.BUDGET to "next"), 0))
    private fun PlanCheckUi.part(p: PlanPart) = parts.single { it.part == p }

    @Test fun eachAnswerHasItsOwnTitle() {
        assertEquals(PlanCheckKind.HELPS, PlanCheckSamples.helps.kind)
        assertEquals(PlanCheckKind.MIXED, PlanCheckSamples.mixed.kind)
        assertEquals(PlanCheckKind.WORSE, PlanCheckSamples.worse.kind)
        assertEquals(PlanCheckKind.UNCLEAR, PlanCheckSamples.unclear.kind)
        assertEquals(PlanCheckKind.EARLY, PlanCheckSamples.early.kind)
        assertEquals(PlanCheckKind.EARLY, PlanCheckSamples.nothing.kind)
    }

    @Test fun onlyAPartThatHelpsAsksForMoreOfIt() {
        assertEquals("Bed by 22:45 tonight.", PlanCheckSamples.helps.next)
        for (s in listOf(PlanCheckSamples.worse, PlanCheckSamples.unclear, PlanCheckSamples.early)) assertNull(s.next)
    }

    @Test fun aPartThatWentWorseIsSaidPlainly() =
        assertTrue(PlanCheckSamples.worse.line, PlanCheckSamples.worse.line.matches(Regex("After days inside your budget, HRV was \\d+ ms lower and resting heart rate was \\d+ bpm higher\\.")))

    @Test fun aMixedAnswerNamesTheOtherSideToo() =
        assertTrue(PlanCheckSamples.mixed.line, PlanCheckSamples.mixed.line.endsWith("higher. Points budget went the other way."))

    @Test fun tooFewDaysSayHowMany() {
        assertEquals("3 on plan and 2 not. Elio needs 5 of each to compare.", ui(3, 2).part(PlanPart.BUDGET).verdict)
        assertEquals("Points budget: 3 on plan and 2 not. Elio needs 5 of each to compare.", ui(3, 2).line)
        assertEquals("On plan 1 of 1 day", ui(1, 0).part(PlanPart.BUDGET).count)
        assertEquals("On plan every time, so there is nothing to compare it with.", ui(9, 0).part(PlanPart.BUDGET).verdict)
        assertEquals("Not enough mornings with HRV or resting heart rate to compare.", ui(9, 9, hrv = null).part(PlanPart.BUDGET).verdict)
        assertEquals("Wear your strap to bed to see this.", ui(9, 9).part(PlanPart.BED).verdict)
    }

    @Test fun plansWorkedOutAreOwnedUpTo() {
        assertEquals(3, PlanCheckSamples.helps.notes.size)
        assertTrue(PlanCheckSamples.helps.notes[2].startsWith("Elio didn’t keep the plan for 30 of these days."))
        assertEquals(2, PlanCheckSamples.worse.notes.size)
    }
}
