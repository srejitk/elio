package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.Compared
import io.github.srejitk.elio.engine.Effect
import io.github.srejitk.elio.engine.Outcome
import io.github.srejitk.elio.engine.PartEffect
import io.github.srejitk.elio.engine.PlanEffect
import io.github.srejitk.elio.engine.PlanPart
import io.github.srejitk.elio.ui.theme.Format
import kotlin.math.abs
import kotlin.math.roundToInt

/** Says whether the days that followed the plan were followed by better nights and mornings. */
object PlanCheckBuilder {
    private const val NEED = PlanEffect.MIN_DAYS
    private const val RECENT = 14

    fun build(i: PlanCheckInput): PlanCheckUi {
        val parts = PlanPart.entries.map { PlanEffect.read(i.days, it) }
        val better = parts.filter { it.has(Effect.BETTER) }
        val worse = parts.filter { it.has(Effect.WORSE) }
        val kind = when {
            better.isNotEmpty() && worse.isNotEmpty() -> PlanCheckKind.MIXED
            better.isNotEmpty() -> PlanCheckKind.HELPS
            worse.isNotEmpty() -> PlanCheckKind.WORSE
            parts.any { it.enough } -> PlanCheckKind.UNCLEAR
            else -> PlanCheckKind.EARLY
        }
        // the part the summary speaks about: the first with something to say, or the one nearest to it
        val lead = better.firstOrNull() ?: worse.firstOrNull() ?: parts.firstOrNull { it.enough }
            ?: parts.maxBy { minOf(it.keptDays, NEED) + minOf(it.otherDays, NEED) }
        return PlanCheckUi(
            kind = kind,
            title = when (kind) {
                PlanCheckKind.HELPS -> "The plan seems to help"
                PlanCheckKind.MIXED -> "Some of the plan seems to help"
                PlanCheckKind.WORSE -> "Part of the plan isn’t helping"
                PlanCheckKind.UNCLEAR -> "No clear difference yet"
                PlanCheckKind.EARLY -> "Too early to say"
            },
            line = when (kind) {
                PlanCheckKind.UNCLEAR -> "Days on plan and other days were followed by much the same nights and mornings."
                PlanCheckKind.EARLY -> if (lead.keptDays + lead.otherDays == 0) "Elio compares days on plan with your other days once it has $NEED of each."
                else "${name(lead.part)}: ${verdict(lead).replaceFirstChar(Char::lowercase)}"
                // the summary must not hide the part that went the other way
                PlanCheckKind.MIXED -> verdict(lead) + (worse.firstOrNull { it.part != lead.part }?.let { " ${name(it.part)} went the other way." } ?: "")
                else -> verdict(lead)
            },
            next = i.next[lead.part].takeIf { lead.has(Effect.BETTER) },
            parts = parts.map { p ->
                PlanPartUi(
                    p.part, name(p.part), count(p), verdict(p), p.compared.map(::row), p.keptDays, p.otherDays,
                    i.days.takeLast(RECENT).map { it.kept[p.part] }, i.latest[p.part],
                )
            },
            notes = listOfNotNull(
                if (parts.all { it.keptDays + it.otherDays == 0 }) null else "A filled dot is a day on plan, a ring is another day, and a small dot is a day with nothing recorded.",
                "This compares your own days, so it shows what went together, not proof of the cause. A gap is only called clear when it is well outside your usual swings.",
                if (i.workedOut == 0) null else "Elio didn’t keep the plan for ${i.workedOut} of these days. It worked out what it would have asked from your history and today’s settings.",
            ),
        )
    }

    private fun name(p: PlanPart) = when (p) {
        PlanPart.BED -> "Bedtime"
        PlanPart.COFFEE -> "Last call for coffee"
        PlanPart.BUDGET -> "Points budget"
    }

    private fun count(p: PartEffect): String {
        val total = p.keptDays + p.otherDays
        val unit = if (p.part == PlanPart.BED) "night" else "day"
        return if (total == 0) "Nothing recorded yet" else "On plan ${p.keptDays} of $total ${unit}s".let { if (total == 1) it.dropLast(1) else it }
    }

    private fun verdict(p: PartEffect): String {
        val clear = p.compared.filter { it.effect != Effect.UNCLEAR }
        val after = when (p.part) {
            PlanPart.BED -> "On nights you were in bed by the plan"
            PlanPart.COFFEE -> "On days you kept last call"
            PlanPart.BUDGET -> "After days inside your budget"
        }
        return when {
            clear.isNotEmpty() -> {
                val good = clear.filter { it.effect == Effect.BETTER }.map(::said)
                val bad = clear.filter { it.effect == Effect.WORSE }.map(::said)
                "$after, " + listOf(join(good), join(bad)).filter { it.isNotEmpty() }.joinToString(", but ") + "."
            }
            p.enough -> "No clear difference. The gap is within your usual swings."
            p.keptDays + p.otherDays == 0 -> when (p.part) {
                PlanPart.BED -> "Wear your strap to bed to see this."
                PlanPart.COFFEE -> "Log your coffees to see this."
                PlanPart.BUDGET -> "Wear your strap through the day to see this."
            }
            p.keptDays >= NEED && p.otherDays == 0 -> "On plan every time, so there is nothing to compare it with."
            p.keptDays < NEED || p.otherDays < NEED -> "${p.keptDays} on plan and ${p.otherDays} not. Elio needs $NEED of each to compare."
            else -> "Not enough mornings with HRV or resting heart rate to compare."
        }
    }

    /** "you slept 48 min longer", "HRV was 5 ms higher". */
    private fun said(c: Compared): String {
        val more = c.kept > c.other
        val gap = abs(c.kept.roundToInt() - c.other.roundToInt()).coerceAtLeast(1)
        return when (c.outcome) {
            Outcome.SLEEP -> "you slept ${Format.duration(gap)} ${if (more) "longer" else "less"}"
            Outcome.HRV -> "HRV was $gap ms ${if (more) "higher" else "lower"}"
            Outcome.RHR -> "resting heart rate was $gap bpm ${if (more) "higher" else "lower"}"
        }
    }

    private fun join(v: List<String>) = when (v.size) { 0 -> ""; 1 -> v[0]; else -> v.dropLast(1).joinToString(", ") + " and " + v.last() }

    private fun row(c: Compared): PlanRowUi {
        fun text(v: Double) = when (c.outcome) {
            Outcome.SLEEP -> Format.duration(v.roundToInt())
            Outcome.HRV -> "${v.roundToInt()} ms"
            Outcome.RHR -> "${v.roundToInt()} bpm"
        }
        val label = when (c.outcome) { Outcome.SLEEP -> "Sleep"; Outcome.HRV -> "HRV"; Outcome.RHR -> "Resting heart rate" }
        return PlanRowUi(label, text(c.kept), text(c.other), c.effect)
    }
}
