package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.SleepDay
import io.github.srejitk.elio.engine.WeeklyCoach
import io.github.srejitk.elio.engine.isEveryday
import io.github.srejitk.elio.notify.NudgePlanner
import io.github.srejitk.elio.ui.theme.Format
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val EN = Locale.ENGLISH
private const val MIN_AVG_NIGHTS = 3

/**
 * The Your week input for the last complete Mon-Sun before [weekOf]'s week. Sleep, bedtimes and resting heart come from
 * [WeeklyCoach.review]; active minutes and strength days from [WeekBuilder.activityMeter]; the budget is the model's.
 * What was not recorded is null, never 0.
 */
fun yourWeekInput(
    m: DayModel, history: Map<LocalDate, List<ActivitySession>>, weekOf: LocalDate,
    extras: Map<LocalDate, DayExtras>, dailyPts: Map<LocalDate, Int>,
): YourWeekInput {
    val zone = m.snapshot.zone
    val monday = weekOf.with(DayOfWeek.MONDAY).minusWeeks(1)
    val sunday = monday.plusDays(6)
    val week = (0L..6L).map { monday.plusDays(it) }

    fun nightOf(d: LocalDate): SleepDay? =
        (extras[d]?.sleep ?: m.sleepDays.firstOrNull { it.date == d })?.takeIf { it.tstMin > 0 }

    val nightsMin = week.map { nightOf(it)?.tstMin }
    val prev = (1L..7L).mapNotNull { nightOf(monday.minusDays(it))?.tstMin }
    val lastWeekAvg = if (prev.size < MIN_AVG_NIGHTS) null else prev.average().roundToInt()

    val target: LocalTime = (m.idealLightsOut ?: m.lightsOut).atZone(zone).toLocalTime()
    val sessions = week.flatMap { history[it].orEmpty() }
    val workouts = sessions.count { it.activity != Activity.MEDITATION && !it.isEveryday }
    val days = ((-7L..6L).mapNotNull { nightOf(monday.plusDays(it)) })
    val review = WeeklyCoach.review(days, m.snapshot.nights, m.needH, target, workouts, sunday, zone)
    val meter = WeekBuilder.activityMeter(sessions, m.snapshot.now, zone, false, 0)

    val dayPts = week.map { d -> dailyPts[d] ?: history[d]?.sumOf { it.pts } }
    return YourWeekInput(
        range = "${label(monday)} – ${label(sunday)} ${sunday.month.getDisplayName(TextStyle.SHORT, EN)}"
            .let { if (monday.month == sunday.month) it else "${label(monday)} ${monday.month.getDisplayName(TextStyle.SHORT, EN)} – ${label(sunday)} ${sunday.month.getDisplayName(TextStyle.SHORT, EN)}" },
        nightsMin = nightsMin,
        needMin = review.needMin,
        lastWeekAvgMin = lastWeekAvg,
        onTargetNights = review.bedOnTarget ?: 0,
        bedSdMin = review.bedSdMin,
        rhrDelta = review.rhrDelta?.roundToInt(),
        workouts = workouts,
        activeMin = meter.minutes,
        strengthDays = meter.strengthDays,
        dayPts = dayPts,
        budget = m.budgetPts,
        usualWeekPts = WeekBuilder.usualPts(monday, 7, dailyPts),
        numbers = WeekBuilder.coachingRows(review, target),
        targetBed = "%02d:%02d".format(target.hour, target.minute),
        strapAt = Format.time(m.lightsOut.minusSeconds(NudgePlanner.STRAP_LEAD_MIN * 60L), zone),
        windDownAt = windDownReminderAt(m),
    )
}

private fun label(d: LocalDate) = "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, EN)} ${d.dayOfMonth}"
