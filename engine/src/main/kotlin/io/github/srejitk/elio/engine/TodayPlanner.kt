package io.github.srejitk.elio.engine

import java.time.Duration
import java.time.Instant
import kotlin.math.floor

object TodayPlanner {
    fun plan(input: PlanInput): DayPlan {
        val left = maxOf(0, input.budgetPts - input.spentPts)
        val windDownAt = input.lightsOut.minus(Duration.ofMinutes(input.windDownLeadMin.toLong()))
        val eveningAt = input.lightsOut.minus(Duration.ofHours(2))
        val night = !input.now.isBefore(eveningAt)
        val directive = when {
            !input.now.isBefore(input.lightsOut) -> Directive.PAST_BEDTIME
            !input.now.isBefore(windDownAt) -> Directive.WIND_DOWN
            night -> Directive.EASY_EVENING
            left <= 0 -> Directive.BUDGET_SPENT
            input.level == Level.LIGHTER && input.shortNights -> Directive.STEADY_AFTER_SHORT_NIGHTS
            input.level == Level.LIGHTER_PLUS && input.shortNights -> Directive.EASY_AFTER_SHORT_NIGHTS
            input.level == Level.LIGHTER -> Directive.STEADY
            input.level == Level.LIGHTER_PLUS -> Directive.EASY
            input.afterHardDay -> Directive.STEADY_AFTER_HARD_DAY
            left * 2 >= input.budgetPts -> if (input.confident) Directive.PUSH else Directive.BY_FEEL
            else -> Directive.EASY_SESSION
        }
        return DayPlan(directive, left, if (night) emptyList() else roomFor(input, left), actions(input))
    }

    private fun roomFor(input: PlanInput, left: Int): List<RoomOption> {
        if (left <= 0) return emptyList()
        val spendable = left * 0.7
        // what the user actually does comes first; the default order only breaks ties (and decides with no history)
        val done = input.recent.groupingBy { it }.eachCount()
        val order = input.defaults.activities.sortedByDescending { done[it] ?: 0 }
        return order.mapNotNull { a ->
            val rate = input.ptsPerMin[a] ?: return@mapNotNull null
            if (rate <= 0.0) return@mapNotNull null
            val fits = (floor(spendable / rate / 5.0 + 1e-9) * 5).toInt()
            val min = if (a in done) fits else minOf(fits, input.defaults.newActivityMaxMin ?: fits)
            if (min >= 10) RoomOption(a, min) else null
        }.take(2)
    }

    private fun actions(input: PlanInput): List<TimedAction> {
        val zone = input.zone
        val today = input.now.atZone(zone).toLocalDate()
        val list = mutableListOf<Pair<Instant, TimedAction>>()
        fun add(t: Instant, kind: ActionKind) {
            if (t.isAfter(input.now)) list += t to TimedAction(t.atZone(zone).toLocalTime(), kind)
        }
        input.lastCall?.let { add(it, ActionKind.LAST_CALL) }
        input.windows.filter { it.kind == WindowKind.DIP }.minByOrNull { it.start }?.let { w ->
            val t = today.atTime(w.start).atZone(zone).toInstant()
            add(t, ActionKind.DIP)
        }
        add(input.lightsOut.minus(Duration.ofMinutes(input.windDownLeadMin.toLong())), ActionKind.WIND_DOWN)
        add(input.lightsOut, ActionKind.BED)
        return list.sortedBy { it.first }.takeLast(3).map { it.second }
    }
}
