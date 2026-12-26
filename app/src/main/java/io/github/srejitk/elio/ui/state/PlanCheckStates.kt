package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.Effect
import io.github.srejitk.elio.engine.PlanDay
import io.github.srejitk.elio.engine.PlanPart

/** Whether following the plan went with better nights and mornings, over all its parts. */
enum class PlanCheckKind { HELPS, MIXED, WORSE, UNCLEAR, EARLY }

/** Past days oldest first, one entry a day, yesterday last. [latest] says how yesterday went and [next] what the part asks for now. */
data class PlanCheckInput(
    val days: List<PlanDay>, val latest: Map<PlanPart, String>, val next: Map<PlanPart, String>,
    /** Judged days whose plan Elio had not kept and worked out from the history instead. */
    val workedOut: Int,
)

/** One line of the comparison, "Sleep 7h 12 / 6h 24"; [effect] marks the clear ones. */
data class PlanRowUi(val label: String, val kept: String, val other: String, val effect: Effect)

/** [recent] is the last two weeks, null where there was nothing to judge the day by. [rows] is empty until there is enough to compare. */
data class PlanPartUi(
    val part: PlanPart, val name: String, val count: String, val verdict: String, val rows: List<PlanRowUi>,
    val keptDays: Int, val otherDays: Int, val recent: List<Boolean?>, val latest: String?,
)

data class PlanCheckUi(
    val kind: PlanCheckKind, val title: String, val line: String,
    /** What to do about it today; null when the comparison asks for nothing. */
    val next: String?,
    val parts: List<PlanPartUi>, val notes: List<String>,
)
