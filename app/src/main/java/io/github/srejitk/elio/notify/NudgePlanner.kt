package io.github.srejitk.elio.notify

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.Hydration
import io.github.srejitk.elio.data.WindDownCue
import io.github.srejitk.elio.engine.WindowKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

enum class NudgeKind(val id: Int) { WIND_DOWN(2601), LAST_CALL(2602), PEAK(2603), STILL_UP(2604), MORNING_LIGHT(2605), WEEKLY(2606), LAST_NIGHT_IN(2607), HYDRATE(2608), NAP(2609), REVIEW(2610), STRAP(2611) }

data class Nudge(val kind: NudgeKind, val at: Instant, val title: String, val text: String, val route: String? = null)

object NudgePlanner {
    private val HYDRATE_SLOTS = listOf(LocalTime.of(10, 30), LocalTime.of(13, 0), LocalTime.of(15, 30), LocalTime.of(18, 0))
    private val HYDRATE_CUTOFF = LocalTime.of(20, 0)
    private const val MAX_HYDRATE = 3
    private const val REVIEW_LEAD_MIN = 90

    /** How long before lights out the strap reminder comes. */
    const val STRAP_LEAD_MIN = 15
    private val hm = DateTimeFormatter.ofPattern("HH:mm")

    fun plan(m: DayModel, now: Instant): List<Nudge> {
        val snap = m.snapshot
        val zone = snap.zone
        val off = snap.profile.nudgesOff
        val bed = m.lightsOut.atZone(zone).toLocalTime().format(hm)
        val out = mutableListOf<Nudge>()
        fun add(k: NudgeKind, at: Instant?, title: String, text: String, route: String? = null) {
            if (at != null && at.isAfter(now) && k.name !in off) out += Nudge(k, at, title, text, route)
        }
        if (snap.profile.windDownReminder) {
            val lead = WindDownCue.lead(snap.profile.windDownLeadMin)
            val first = WindDownCue.action(snap.profile.windDownAction)?.let { "${it.imperative}. " }.orEmpty()
            val at = m.lightsOut.minusSeconds(lead * 60L)
            add(NudgeKind.WIND_DOWN, at, "Start winding down", "${first}Bed by $bed", "winddown")
            // the review is its own cue, well before the wind-down, and the Evening review switch alone turns it on or off
            if (snap.profile.eveningReview) {
                add(NudgeKind.REVIEW, m.lightsOut.minusSeconds(REVIEW_LEAD_MIN * 60L), "Review today", "Label today's moments before you wind down.", "review")
            }
        }
        if (snap.strapReminder) {
            add(NudgeKind.STRAP, m.lightsOut.minusSeconds(STRAP_LEAD_MIN * 60L), "Put your strap on", "Wear it tonight so Elio can read your sleep. Bed by $bed.", "winddown")
        }
        add(NudgeKind.LAST_CALL, m.lastCall, "Last call for coffee", "Coffee after this is still in your system at bedtime, $bed.")
        val sharp = m.windows.firstOrNull { it.kind == WindowKind.SHARP }
        if (sharp != null && m.confident && m.easePts == 0 && m.budgetPts > 0 && m.plan.leftPts * 2 >= m.budgetPts) {
            add(NudgeKind.PEAK, snap.date.atTime(sharp.start).atZone(zone).toInstant(), "Sharp window now",
                "Good time for a session, ${sharp.start.format(hm)}–${sharp.end.format(hm)}.")
        }
        add(NudgeKind.STILL_UP, m.lightsOut.plusSeconds(30 * 60), "Still up?", "Bed by $bed has passed. Phone down, lights low.")
        val light = m.wakeTarget.plusMinutes(20)
        var d = snap.date
        var lightAt = d.atTime(light).atZone(zone).toInstant()
        while (!lightAt.isAfter(now)) { d = d.plusDays(1); lightAt = d.atTime(light).atZone(zone).toInstant() }
        add(NudgeKind.MORNING_LIGHT, lightAt, "Get some daylight", "Outside light in the next hour moves your body clock earlier.")
        // Water: a few daytime reminders, only at times the logged total is behind an even pace, never in the evening.
        val goal = Hydration.goalMl(snap.profile, m.weightKg)
        val drunk = snap.water.sumOf { it.ml }
        val wake = m.wake ?: snap.date.atTime(m.wakeTarget).atZone(zone).toInstant()
        val due = m.lightsOut.minus(Hydration.CUTOFF_BEFORE_BED)
        val cutoff = minOf(due, snap.date.atTime(HYDRATE_CUTOFF).atZone(zone).toInstant())
        HYDRATE_SLOTS.map { snap.date.atTime(it).atZone(zone).toInstant() }
            .filter { it.isBefore(cutoff) && drunk + Hydration.SLACK_ML <= Hydration.expectedMl(goal, wake, due, it) }
            .filter { it.isAfter(now) }.take(MAX_HYDRATE)
            .forEach { add(NudgeKind.HYDRATE, it, "Water break", "A glass now keeps you on pace.") }
        val nowLocal = now.atZone(zone)
        var mon = nowLocal.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
        if (!mon.atTime(9, 0).atZone(zone).toInstant().isAfter(now)) mon = mon.plusWeeks(1)
        add(NudgeKind.WEEKLY, mon.atTime(LocalTime.of(9, 0)).atZone(zone).toInstant(), "Your week in Elio", "One focus for this week.", "week")
        return out.sortedBy { it.at }
    }
}
