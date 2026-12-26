package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.data.PlannedDay
import io.github.srejitk.elio.engine.CaffeineDose
import io.github.srejitk.elio.engine.CaffeineEngine
import io.github.srejitk.elio.engine.LoadEngine
import io.github.srejitk.elio.engine.PlanDay
import io.github.srejitk.elio.engine.PlanPart
import io.github.srejitk.elio.engine.RecoveryEngine
import io.github.srejitk.elio.engine.SleepProcessor
import io.github.srejitk.elio.ui.theme.Format
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Days before today that are compared: enough for both sides to fill, recent enough to still be you. */
const val PLAN_CHECK_DAYS = 42L

/** In bed this long after the planned time still counts, as in WeeklyCoach. */
private val BED_SLACK: Duration = Duration.ofMinutes(15)

/** Nights Elio must have seen before a day for the plan it would have given then to mean anything. */
private const val MIN_HISTORY = 7

/** What a day asked for. [budgetPts] is null when there was too little history for a real one. */
private class Asked(val bed: Instant, val budgetPts: Int?, val kept: Boolean)

/**
 * The last [PLAN_CHECK_DAYS] days before today, each against its own plan: the one Elio kept ([plans]), or for a day from
 * before it kept them, the one it would have given from the history up to that day and today's settings.
 */
fun planCheckInput(m: DayModel, pts: Map<LocalDate, Int>, doses: List<CaffeineDose>, plans: List<PlannedDay>): PlanCheckInput {
    val s = m.snapshot
    val byDate = plans.associateBy { it.date }
    val sleep = m.sleepDays.associateBy { it.date }
    val signals = s.nights.associateBy { it.date }
    val caffeine = CaffeineEngine(s.profile.caffeineHalfLifeH, s.profile.caffeineThresholdMg.toDouble())

    fun asked(date: LocalDate): Asked? {
        byDate[date]?.let { return Asked(it.bed, it.budgetPts, true) }
        val before = m.sleepDays.filter { !it.date.isAfter(date) }
        if (before.count { it.main != null } < MIN_HISTORY) return null
        val need = SleepProcessor.needHours(before)
        val bed = DayModelFactory.lightsOut(s.profile, before, date, s.zoneOn(date), need, SleepProcessor.debtHours(before, need))
        val budget = LoadEngine.budgetOn(date, LoadEngine.baseline(date, pts), pts, s.profile.defaults.startPts) { d ->
            RecoveryEngine.read(s.nights.filter { !it.date.isAfter(d) }, (need * 60).toInt(), before, d).multiplier
        }
        return Asked(bed, budget.pts.takeIf { !budget.estimated }, false)
    }

    val latest = mutableMapOf<PlanPart, String>()
    var workedOut = 0
    val days = (PLAN_CHECK_DAYS downTo 1L).map { back ->
        val date = s.date.minusDays(back)
        val night = sleep[date.plusDays(1)]?.takeIf { it.main != null }
        val morning = signals[date.plusDays(1)]
        val plan = asked(date)
        val kept = mutableMapOf<PlanPart, Boolean>()
        if (plan != null) {
            val zone = s.zoneOn(date)
            val yesterday = back == 1L
            night?.main?.let { main ->
                kept[PlanPart.BED] = !main.start.isAfter(plan.bed.plus(BED_SLACK))
                if (yesterday) latest[PlanPart.BED] = "Last night: in bed ${Format.time(main.start, zone)}, plan ${Format.time(plan.bed, zone)}."
            }
            // a day with no cup logged may just be one not logged, so it says nothing either way
            val cups = cupsOn(date, s, doses)
            if (cups.isNotEmpty()) {
                kept[PlanPart.COFFEE] = !caffeine.isLate(cups, FILTER_COFFEE_MG, plan.bed)
                if (yesterday) latest[PlanPart.COFFEE] = "Yesterday: last cup ${Format.time(cups.maxOf { it.at }, zone)}, " +
                    "last call ${Format.time(caffeine.lastCall(FILTER_COFFEE_MG, plan.bed), zone)}."
            }
            val spent = pts[date]
            if (spent != null && plan.budgetPts != null) {
                kept[PlanPart.BUDGET] = spent <= plan.budgetPts
                if (yesterday) latest[PlanPart.BUDGET] = "Yesterday: ${Format.count(spent)} of ${Format.count(plan.budgetPts)} pts."
            }
            if (!plan.kept && kept.isNotEmpty()) workedOut++
        }
        PlanDay(date, kept, night?.tstMin, morning?.hrvMs, morning?.rhrBpm)
    }

    val now = s.now
    val next = buildMap {
        if (now.isBefore(m.lightsOut)) put(PlanPart.BED, "Bed by ${Format.time(m.lightsOut, s.zone)} tonight.")
        m.lastCall?.takeIf { it.isAfter(now) }?.let { put(PlanPart.COFFEE, "Last call is ${Format.time(it, s.zone)} today.") }
        if (m.plan.leftPts > 0) put(PlanPart.BUDGET, "${Format.count(m.plan.leftPts)} pts left in today’s budget.")
    }
    return PlanCheckInput(days, latest, next, workedOut)
}
