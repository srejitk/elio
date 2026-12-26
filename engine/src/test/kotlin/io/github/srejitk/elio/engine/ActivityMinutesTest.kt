package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivityMinutesTest {
    @Test fun lightModerateVigorousByPointsPerMinute() {
        assertEquals(0, ActivityMinutes.moderateEquivalent(40, 40)) // 1 pt/min: a stroll
        assertEquals(30, ActivityMinutes.moderateEquivalent(30, 90)) // 3 pts/min: moderate counts once
        assertEquals(90, ActivityMinutes.moderateEquivalent(45, 270)) // 6 pts/min: vigorous counts double
    }

    @Test fun edgesAndEmpty() {
        assertEquals(20, ActivityMinutes.moderateEquivalent(20, 50)) // exactly 2.5 pts/min
        assertEquals(40, ActivityMinutes.moderateEquivalent(20, 100)) // exactly 5 pts/min
        assertEquals(0, ActivityMinutes.moderateEquivalent(0, 100))
        assertEquals(0, ActivityMinutes.moderateEquivalent(-5, 100))
    }

    @Test fun perDayToGo() {
        assertEquals(19, ActivityMinutes.perDayToGo(94, 3)) // 56 left over 3 days
        assertNull(ActivityMinutes.perDayToGo(150, 3))
        assertNull(ActivityMinutes.perDayToGo(10, 0))
    }
}
