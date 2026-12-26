package io.github.srejitk.elio.ui.screens.sleep

import io.github.srejitk.elio.ui.state.NightBar
import io.github.srejitk.elio.ui.state.SleepState
import io.github.srejitk.elio.ui.theme.Format

object SleepSamples {
    private fun n(d: String, a: Int, nap: Int = 0) = NightBar(d, a, nap, 465, "$d · ${a / 60}h ${(a % 60).toString().padStart(2, '0')} asleep")
    val wed21 = SleepState(
        directive = "A little behind. Bed by 22:45.",
        nights = listOf(n("Thu", 460), n("Fri", 430), n("Sat", 485, 20), n("Sun", 455), n("Mon", 470), n("Tue", 450),
            NightBar("Wed", 440, 0, 465, "Last night · 7h 20 asleep · 25 min short of your 7h 45 need. In bed 23:20, up 06:55.")),
        debtLine = "Sleep debt 1h 05",
        regularityLine = "Steady \u00b7 usually in bed 23:20 \u00b1 15 min",
        avgLine = "Averaging 7h 31 a night, 14 min under your 7h 45 need \u00b7 +18 min vs the 7 nights before",
        bedWindow = "Aim for 22:00. Within 30 min either way keeps your rhythm steady.", debtTrend = "Debt down 25 min since last week",
        bedTrend = listOf("In bed 18 min earlier than the 7 nights before", "Usually in bed 23:20, 20 min after your 23:00 target"),
        typicalLine = "Usually in bed 23:20 \u00b1 15 min \u00b7 up 06:55 \u00b1 10 min",
        bedtime = "22:00",
        breakdown = listOf("Your usual need" to "7h 45", "Catching up on debt" to "+15 min", "Falling asleep" to "+15 min"),
        naps = listOf("Sat · 20 min nap at 14:10"),
        debtDetail = "Over the last 2 weeks you've slept 1h 05 less than you need. About 15 min extra a night clears it in about 5 nights.",
        bedtimeNote = "Bed by 22:45, up at 06:55, your usual wake time.",
    )

    /** Sample story: nights Tue 1 to Mon 14 Dec 2026, need 7h 22, debt 7h 58, bed by 23:30. */
    private val mins = listOf(405, 380, 418, 372, 395, 381, 449, 414, 205, 232, 402, 399, 434, 449)
    private val days = listOf("Tue", "Wed", "Thu", "Fri", "Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun", "Mon")
    private const val NEED = 442

    private fun read(i: Int): String {
        val m = mins[i]; val g = m - NEED
        val verdict = when { g < -10 -> "${Format.duration(-g)} short of your 7h 22 need"; g > 10 -> "${Format.duration(g)} more than your need"; else -> "about what you need" }
        val day = if (i == 13) "Last night" else "${days[i]} ${i + 1} Dec"
        // only last night has bed and wake times in the story (stages board: 23:40 to 07:20)
        return "$day \u00b7 ${Format.duration(m)} asleep \u00b7 $verdict." + if (i == 13) " In bed 23:40, up 07:20." else ""
    }

    val mon14 = wed21.copy(
        directive = "Well behind on sleep. Bed by 23:30.",
        nights = mins.mapIndexed { i, m -> NightBar(days[i], m, 0, NEED, read(i)) },
        debtLine = "Sleep debt 7h 58",
        debtDetail = "Over the last 2 weeks you've slept 7h 58 less than you need. An earlier night or a short nap chips away at it.",
        debtTrend = "Debt down 25 min since last week",
        bedTrend = listOf("In bed 18 min earlier than the 7 nights before"),
        avgLine = "Averaging 6h 02 a night, 1h 20 under your 7h 22 need \u00b7 \u221238 min vs the 7 nights before",
        typicalLine = "Usually in bed 23:40 \u00b1 15 min \u00b7 up 07:20 \u00b1 10 min",
        bedtime = "23:30", wake = "06:50", asleepLabel = "7h 05 asleep \u00b7 up 06:50", windDown = "22:45", target = "23:15",
        breakdown = listOf("Your usual need" to "7h 22", "Falling asleep" to "+15 min", "Wind-down reminder" to "22:45"),
        bedtimeNote = "Lights out at 23:30 gives you about 7h 05 asleep before your 06:50 alarm, 17 min under your need.",
        naps = emptyList(),
    )
}
