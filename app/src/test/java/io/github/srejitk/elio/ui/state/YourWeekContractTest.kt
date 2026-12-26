package io.github.srejitk.elio.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YourWeekContractTest {
    @Test fun defaultsConstruct() {
        val nights = listOf(
            NightBarUi("Tue", 405, true, false),
            NightBarUi("Wed", 380, false, false),
            NightBarUi("Thu", 418, true, false),
            NightBarUi("Fri", 372, false, false),
            NightBarUi("Sat", 395, false, false),
            NightBarUi("Sun", 381, false, false),
            NightBarUi("Mon", 414, true, true),
        )
        val input = YourWeekInput(
            range = "7 days",
            nightsMin = nights.map { it.min },
            needMin = 442,
            lastWeekAvgMin = 362,
            onTargetNights = 3,
            bedSdMin = 25,
            rhrDelta = -2,
            workouts = 3,
            activeMin = 150,
            strengthDays = 2,
            dayPts = listOf(820, 640, 910, 700, 1020, 560, null),
            budget = 900,
            usualWeekPts = 4800,
            numbers = listOf(Pair("Sleep", "6h 58")),
            targetBed = "23:30",
            strapAt = "23:15",
            windDownAt = null,
        )
        assertEquals(7, input.nightsMin.size)
        assertEquals(4800, input.usualWeekPts)

        val focus = FocusUi(FocusKind.KEEP, "Good week. Keep your routine.", null, null, null, 0)
        assertNull(focus.button)
        assertEquals(0, focus.filled)

        val ui = YourWeekUi(
            range = "7 days",
            eyebrow = "Your week",
            headline = "A solid week",
            nights = nights,
            needMin = 442,
            subline = "Sleep held steady.",
            wentWell = null,
            focus = focus,
            activeMin = 150,
            activeGoal = 180,
            strengthDays = 2,
            hint = "Add one more strength day.",
            dayPts = listOf(820, 640, 910, 700, 1020, 560, null),
            budget = 900,
            pointsLine = "4,650 of 6,300 pts",
            numbers = listOf(Pair("Sleep", "6h 58")),
        )
        assertEquals(7, ui.nights.size)
        assertEquals(FocusKind.KEEP, ui.focus.kind)
        assertEquals(4, FocusKind.values().size)
    }
}
