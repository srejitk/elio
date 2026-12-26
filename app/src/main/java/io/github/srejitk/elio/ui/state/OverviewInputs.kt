package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DaySnapshot
import io.github.srejitk.elio.data.WindDownCue
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.engine.CaffeineEngine
import io.github.srejitk.elio.engine.LoadEngine
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.ui.theme.Format
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val EN = Locale.ENGLISH

/** The cup last call is worked out for, as on Now. */
internal const val FILTER_COFFEE_MG = 95.0

/** Falling asleep, as SleepProcessor.idealLightsOut allows for. */
private const val FALL_ASLEEP_MIN = 15

/** A cup before this hour belongs to the day before: it was drunk ahead of that night. */
private val COFFEE_DAY_START: LocalTime = LocalTime.of(4, 0)

/** The cups drunk on [date] and into its night, on the clock that evening was lived on, so one from before a flight keeps its time. */
internal fun cupsOn(date: LocalDate, s: DaySnapshot, doses: List<CaffeineDose>): List<CaffeineDose> {
    val next = date.plusDays(1)
    val from = date.atTime(COFFEE_DAY_START).atZone(s.zoneOn(date)).toInstant()
    val to = next.atTime(COFFEE_DAY_START).atZone(s.zoneOn(next)).toInstant()
    return doses.filter { !it.at.isBefore(from) && it.at.isBefore(to) }
}

/**
 * The overview's seven days up to today. [sleepMin] and [pts] are what the week and body views show for a date (null
 * when not recorded); [doses] must reach back to the morning before the first of them.
 */
fun overviewInput(m: DayModel, sleepMin: Map<LocalDate, Int?>, pts: Map<LocalDate, Int?>, doses: List<CaffeineDose>): OverviewInput {
    val s = m.snapshot
    val zone = s.zone
    val today = s.date
    val caffeine = CaffeineEngine(s.profile.caffeineHalfLifeH, s.profile.caffeineThresholdMg.toDouble())
    // one last call for the whole week, for a cup on its own: m.lastCall moves with what was drunk today
    val lastCall = caffeine.lastCall(FILTER_COFFEE_MG, m.lightsOut)
    val hrv = s.nights.associate { it.date to it.hrvMs?.roundToInt() }
    val range = m.recovery.hrvRange

    val days = (6L downTo 0L).map { back ->
        val d = today.minusDays(back)
        val before = d.minusDays(1)
        val then = s.zoneOn(before)
        val cups = cupsOn(before, s, doses)
        val last = cups.maxOfOrNull { it.at }
        // tonight's planned bedtime moved back to that night
        val bed = m.lightsOut.minus(Duration.ofDays(back + 1)).atZone(zone).withZoneSameLocal(then).toInstant()
        val late = caffeine.isLate(cups, FILTER_COFFEE_MG, bed)
        OverviewDay(
            name = "${d.dayOfWeek.getDisplayName(TextStyle.FULL, EN)} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, EN)}",
            label = d.dayOfWeek.getDisplayName(TextStyle.SHORT, EN).take(2),
            coffeeDay = before.dayOfWeek.getDisplayName(TextStyle.SHORT, EN),
            coffeeMin = last?.let { Duration.between(before.atStartOfDay(then).toInstant(), it).toMinutes().toInt() },
            lateCoffee = late, sleepMin = sleepMin[d]?.takeIf { it > 0 }, hrv = hrv[d], pts = pts[d], today = back == 0L,
        )
    }

    val target = m.idealLightsOut ?: m.lightsOut
    val wake = today.plusDays(1).atTime(m.wakeTarget).atZone(zone).toInstant()
    val p = s.profile
    val (usual, estimated) = LoadEngine.dailyBudget(s.dailyPts, 1.0, p.defaults.startPts)
    val first = today.minusDays(6)
    fun short(d: LocalDate) = "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, EN)} ${d.dayOfMonth}"
    fun month(d: LocalDate) = d.month.getDisplayName(TextStyle.SHORT, EN)
    val firstText = if (first.month == today.month) short(first) else "${short(first)} ${month(first)}"
    return OverviewInput(
        range = "$firstText – ${short(today)} ${month(today)}",
        days = days, needMin = (m.needH * 60).roundToInt(),
        hrvLow = range?.start?.roundToInt(), hrvHigh = range?.endInclusive?.roundToInt(),
        usualBudget = usual, todayBudget = m.budgetPts, budgetEstimated = estimated,
        lastCallMin = lastCall.atZone(zone).let { it.hour * 60 + it.minute },
        nightsLearned = m.nightsAvailable,
        targetBed = Format.time(target, zone), tonightBed = Format.time(m.lightsOut, zone),
        targetAsleepMin = Duration.between(target, wake).toMinutes().toInt() - FALL_ASLEEP_MIN,
        hasSleepGoal = p.goalBed != null,
        windDownAt = windDownReminderAt(m),
        lastCallNudge = NudgeKind.LAST_CALL.name !in p.nudgesOff,
    )
}

/** When tonight's wind-down reminder comes, "22:45"; null when it is off. */
internal fun windDownReminderAt(m: DayModel): String? {
    val p = m.snapshot.profile
    if (!p.windDownReminder || NudgeKind.WIND_DOWN.name in p.nudgesOff) return null
    return Format.time(m.lightsOut.minusSeconds(WindDownCue.lead(p.windDownLeadMin) * 60L), m.snapshot.zone)
}

/** What a sleep focus says once it is set, on the overview and in Your week. */
internal fun setFocusLine(windDownAt: String?): String =
    windDownAt?.let { "Set. Your wind-down reminder comes at $it." } ?: "Set. The wind-down reminder is off in You."
