package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.ui.theme.Format
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Maps the Week and Body states onto the Trends tab: sleep bars, daily points against the budget and the HRV band. */
object TrendsBuilder {
    private val EN = Locale.ENGLISH
    private val BAND = Regex("(\\d+)\\D+(\\d+)")

    fun build(week: WeekState, body: BodyState, today: LocalDate): TrendsUi {
        val card = week.sleepCard
        val need = card?.needMin ?: 0
        val nights = card?.nights.orEmpty().map { NightBarUi(it.label.take(2), it.minutes, need > 0 && it.minutes >= need, it.isToday) }
        val recorded = nights.mapNotNull { it.min }
        val avg = if (recorded.isEmpty()) null else Math.round(recorded.average()).toInt()

        val budget = body.activityBudget
        val days = body.activityBars.map {
            PointsDayUi(it.label.take(2), it.date, it.pts, budget > 0 && (it.pts ?: 0) > budget, it.date == today)
        }
        val biggest = days.filter { it.pts != null }.maxByOrNull { it.pts ?: 0 }
        val spent = days.sumOf { it.pts ?: 0 }

        val last7 = body.hrvSeries.takeLast(7).map { v -> v.takeIf { !it.isNaN() }?.let { Math.round(it) } }
        val band = BAND.find(body.hrvRange)?.destructured?.let { (lo, hi) -> lo.toInt() to hi.toInt() }

        return TrendsUi(
            range = week.range,
            reviewTitle = week.verdict?.title, reviewEyebrow = week.verdict?.let { "Last week" },
            nights = nights, needMin = need,
            sleepRight = avg?.let { "Avg ${Format.duration(it)}" } ?: "",
            sleepLine = card?.sub.orEmpty(),
            focusTitle = week.coaching?.focus?.takeIf { it.isNotBlank() },
            bedLine = listOfNotNull(card?.bedTitle, card?.usualLine).joinToString(". "),
            days = days, budget = budget,
            pointsLine = if (days.none { it.pts != null }) "" else "${Format.count(spent)} pts this week",
            bigDay = biggest?.date,
            bigDayLabel = biggest?.let { "${it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, EN)} ${Format.count(it.pts ?: 0)}" },
            hrv = last7, hrvLow = band?.first, hrvHigh = band?.second,
            activeMin = week.activity?.minutes, activeGoal = week.activity?.goal ?: 0,
        )
    }
}
