package io.github.srejitk.elio.ui.screens.yourweek

import io.github.srejitk.elio.ui.state.FocusKind
import io.github.srejitk.elio.ui.state.FocusUi
import io.github.srejitk.elio.ui.state.NightBarUi
import io.github.srejitk.elio.ui.state.YourWeekUi

/** The three board weeks (Mon 7 – Sun 13 Dec 2026) as literal states, with made-up numbers. */
object YourWeekSamples {
    private const val NEED = 442
    private val days = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    private fun nights(mins: List<Int?>) = mins.mapIndexed { i, m -> NightBarUi(days[i], m, m != null && m >= NEED, false) }

    /** Short on sleep: 7 nights, avg 6h 02 against 7h 22, two nights well under. */
    val short = YourWeekUi(
        range = "Mon 7 – Sun 13 Dec", eyebrow = "Sleep · 7 of 7 nights", headline = "Sleep averages 1h 20 under your need",
        nights = nights(listOf(449, 414, 205, 232, 402, 399, 434)), needMin = NEED,
        subline = "6h 02 a night against 7h 22. Down 38 min on last week.",
        wentWell = "Resting heart rate is 2 bpm lower than last week",
        focus = FocusUi(
            FocusKind.MORE, "Add 1h 20 a night: aim for your 23:30 target bedtime on 5 of 7 nights.", "Make it this week’s focus",
            "Set. Your wind-down reminder comes at 22:45.", "Each night you make it will fill a day. 5 of 7 is a win.", 0,
        ),
        activeMin = 186, activeGoal = 150, strengthDays = 0, hint = "Minutes target met. Two short strength sessions would complete the week.",
        dayPts = listOf(700, 820, 640, 910, 700, 1020, 560), budget = 900,
        pointsLine = "About your usual week (5,100). 2 days over budget.",
        numbers = listOf(
            "Sleep" to "6h 02 avg · need 7h 22 · −38 min", "Bedtime" to "4 of 7 within 15 min of 23:30",
            "Usually in bed, last 7 nights" to "23:41 ± 35 min", "Usually up, last 7 nights" to "06:55 ± 20 min",
            "Resting heart" to "2 bpm lower than last week", "Workouts" to "4",
        ),
    )

    /** Good week: on target, keep your routine, no track. */
    val good = YourWeekUi(
        range = "Mon 7 – Sun 13 Dec", eyebrow = "Sleep · 7 of 7 nights", headline = "Sleep averages about what you need",
        nights = nights(listOf(452, 446, 461, 438, 455, 470, 441)), needMin = NEED,
        subline = "7h 32 a night against 7h 22. Up 16 min on last week.",
        wentWell = "Sleep averaged 7h 32 against a need of 7h 22, up 16 min on last week",
        focus = FocusUi(FocusKind.KEEP, "Good week. Keep your routine.", null, null, null, 0),
        activeMin = 164, activeGoal = 150, strengthDays = 2, hint = "Both targets met. Anything more is a bonus.",
        dayPts = listOf(760, 880, 610, 900, 840, 720, 690), budget = 900, pointsLine = "About your usual week (5,300).",
        numbers = listOf(
            "Sleep" to "7h 32 avg · need 7h 22 · +16 min", "Bedtime" to "6 of 7 within 15 min of 23:30",
            "Usually in bed, last 7 nights" to "23:28 ± 12 min", "Usually up, last 7 nights" to "06:52 ± 9 min",
            "Resting heart" to "1 bpm lower than last week", "Workouts" to "3",
        ),
    )

    /** Two nights recorded: no verdict yet, strap focus, no went-well card. */
    val twoNights = YourWeekUi(
        range = "Mon 7 – Sun 13 Dec", eyebrow = "Sleep · 2 of 7 nights", headline = "Only 2 nights recorded so far",
        nights = nights(listOf(null, null, null, null, null, 420, 431)), needMin = NEED,
        subline = "Elio needs 3 nights before it can call a trend.", wentWell = null,
        focus = FocusUi(
            FocusKind.STRAP, "Wear your strap for 3 nights to see a trend.", "Remind me at bedtime",
            "Elio will remind you at 23:15 each night this week to put your strap on.", null, 0,
        ),
        activeMin = 52, activeGoal = 150, strengthDays = 0, hint = "98 min to go. Add two short strength sessions too.",
        dayPts = listOf(0, 0, 0, 0, 0, 380, 420), budget = 900, pointsLine = "Not enough history yet to compare with your usual.",
        numbers = listOf("Bedtime" to "1 of 2 within 15 min of 23:30", "Workouts" to "1"),
    )
}
