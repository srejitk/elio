package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.ui.theme.Format
import kotlin.math.abs
import kotlin.math.roundToInt

/** Fills the Your week screen from raw numbers, with the rules and strings of the Review board. */
object YourWeekBuilder {
    private val days = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    private const val ACTIVE_GOAL = 150

    /** "7h 22", always hours and minutes. */
    private fun dur(min: Double): String {
        val m = abs(min).roundToInt()
        return "${m / 60}h ${(m % 60).toString().padStart(2, '0')}"
    }

    /** "12 min" under an hour, else "1h 05". */
    private fun short(min: Double): String {
        val m = abs(min).roundToInt()
        return if (m < 60) "$m min" else dur(m.toDouble())
    }

    fun build(input: YourWeekInput): YourWeekUi {
        val need = input.needMin
        val rec = input.nightsMin.filterNotNull()
        val counted = rec.size
        val avg = if (counted > 0) rec.sum().toDouble() / counted else null
        val gap = if (avg == null) 0.0 else avg - need
        val delta = if (input.lastWeekAvgMin != null && avg != null) avg - input.lastWeekAvgMin else null

        val headline = when {
            avg == null -> "No sleep recorded in the last 7 days"
            counted < 3 -> "Only $counted nights recorded so far"
            gap < -30 -> "Sleep averages ${dur(-gap)} under your need"
            gap > 30 -> "Sleep averages ${dur(gap)} over your need"
            else -> "Sleep averages about what you need"
        }
        val subline = if (avg == null || counted < 3) "Elio needs 3 nights before it can call a trend." else {
            val trend = when {
                delta == null -> ""
                abs(delta) < 5 -> "Same as last week."
                else -> (if (delta < 0) "Down " else "Up ") + short(delta) + " on last week."
            }
            "${dur(avg)} a night against ${dur(need.toDouble())}. $trend".trimEnd()
        }

        val wentWell: String? = when {
            avg == null || counted < 3 -> null
            avg >= need - 30 -> "Sleep averaged ${dur(avg)} against a need of ${dur(need.toDouble())}" +
                (if (delta != null && delta >= 5) ", up ${short(delta)} on last week" else "")
            input.onTargetNights >= 5 -> "Within 15 min of your ${input.targetBed} target bedtime on ${input.onTargetNights} of $counted nights"
            input.bedSdMin != null && input.bedSdMin <= 25 -> "Bedtime held within ${short(input.bedSdMin.toDouble())}"
            input.rhrDelta != null && input.rhrDelta <= -1 -> "Resting heart rate is ${-input.rhrDelta} bpm lower than last week"
            input.workouts >= 3 -> "${input.workouts} sessions this week"
            else -> "$counted nights recorded"
        }

        val kind = when {
            avg == null || counted < 3 -> FocusKind.STRAP
            avg < need - 30 -> FocusKind.MORE
            input.onTargetNights < 4 -> FocusKind.HIT
            else -> FocusKind.KEEP
        }
        val text = when (kind) {
            FocusKind.STRAP -> "Wear your strap for 3 nights to see a trend."
            FocusKind.MORE -> "Add ${dur(need - avg!!)} a night: aim for your ${input.targetBed} target bedtime on 5 of 7 nights."
            FocusKind.HIT -> "Aim for your ${input.targetBed} target bedtime on 5 of 7 nights. You made it on ${input.onTargetNights}."
            FocusKind.KEEP -> "Good week. Keep your routine."
        }
        val focus = FocusUi(
            kind = kind,
            text = text,
            button = when (kind) {
                FocusKind.STRAP -> "Remind me at bedtime"
                FocusKind.KEEP -> null
                else -> "Make it this week’s focus"
            },
            setLine = when (kind) {
                FocusKind.STRAP -> "Elio will remind you at ${input.strapAt} each night this week to put your strap on."
                FocusKind.KEEP -> null
                else -> setFocusLine(input.windDownAt)
            },
            trackLine = if (kind == FocusKind.MORE || kind == FocusKind.HIT) "Each night you make it will fill a day. 5 of 7 is a win." else null,
            filled = 0,
        )

        val nights = input.nightsMin.mapIndexed { i, m ->
            NightBarUi(
                label = if (m == null) "" else dur(m.toDouble()).replace("h ", "h"),
                min = m,
                met = m != null && m >= need,
                today = false,
            )
        }

        val actHint = if (input.activeMin >= ACTIVE_GOAL) {
            if (input.strengthDays >= 2) "Both targets met. Anything more is a bonus."
            else "Minutes target met. Two short strength sessions would complete the week."
        } else {
            "${ACTIVE_GOAL - input.activeMin} min to go. " +
                (if (input.strengthDays >= 2) "Strength target met." else "Add two short strength sessions too.")
        }

        val total = input.dayPts.sumOf { it ?: 0 }
        val usual = input.usualWeekPts
        val pts = if (usual == null) "Not enough history yet to compare with your usual." else {
            val u = Format.count(usual)
            when {
                abs(total - usual) <= usual * 0.08 -> "About your usual week ($u)."
                total > usual -> "${((total.toDouble() / usual - 1) * 100).roundToInt()}% above your usual week ($u)."
                else -> "${((1 - total.toDouble() / usual) * 100).roundToInt()}% below your usual week ($u)."
            }
        }
        val over = input.dayPts.count { (it ?: 0) > input.budget }
        val pointsLine = pts + if (over > 0) " $over ${if (over > 1) "days" else "day"} over budget." else ""

        return YourWeekUi(
            range = input.range,
            eyebrow = "Sleep · $counted of 7 nights",
            headline = headline,
            nights = nights,
            needMin = need,
            subline = subline,
            wentWell = wentWell,
            focus = focus,
            activeMin = input.activeMin,
            activeGoal = ACTIVE_GOAL,
            strengthDays = input.strengthDays,
            hint = actHint,
            dayPts = input.dayPts,
            budget = input.budget,
            pointsLine = pointsLine,
            numbers = input.numbers,
        )
    }
}
