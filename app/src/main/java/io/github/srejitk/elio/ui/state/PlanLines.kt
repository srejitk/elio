package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.WindDownCue
import io.github.srejitk.elio.engine.ActionKind
import io.github.srejitk.elio.engine.Directive
import io.github.srejitk.elio.engine.TimedAction
import io.github.srejitk.elio.ui.theme.Format
import java.time.LocalTime

/** The words for what the engine decided. The engine only names the decision, so all of Elio's text is in the app. */
internal object PlanLines {
    fun directive(m: DayModel): String = directive(m.plan.directive, Format.time(m.lightsOut, m.snapshot.zone))

    fun directive(d: Directive, bed: String): String = when (d) {
        Directive.PAST_BEDTIME -> "Past bedtime. Sleep now"
        Directive.WIND_DOWN -> "Wind down. Bed by $bed"
        Directive.EASY_EVENING -> "Easy evening. Bed by $bed"
        Directive.BUDGET_SPENT -> "Budget spent. Rest and recover"
        Directive.STEADY_AFTER_SHORT_NIGHTS -> "Keep it steady after short nights"
        Directive.EASY_AFTER_SHORT_NIGHTS -> "Keep it easy after short nights"
        Directive.STEADY -> "Keep it steady today"
        Directive.EASY -> "Keep it easy today"
        Directive.STEADY_AFTER_HARD_DAY -> "Keep it steady after yesterday"
        Directive.PUSH -> "Good day to push"
        Directive.BY_FEEL -> "Room for a session. Go by feel"
        Directive.EASY_SESSION -> "Plenty left for an easy session"
    }

    /** A row of the evening's plan. [windDownAction] is the first move the user picked ([WindDownCue.Action.id]), if any. */
    fun action(a: TimedAction, windDownAction: String?): String = when (a.kind) {
        ActionKind.LAST_CALL -> "Last call for coffee"
        ActionKind.DIP -> "Energy dip"
        ActionKind.WIND_DOWN -> WindDownCue.action(windDownAction)?.let { "Wind down: ${it.label.lowercase()}" } ?: "Start winding down"
        ActionKind.BED -> "Bed by ${hhmm(a.at)}"
        // the planner adds neither; Wind down draws its own breathing row
        ActionKind.BREATHE, ActionKind.OTHER -> ""
    }

    private fun hhmm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
}
