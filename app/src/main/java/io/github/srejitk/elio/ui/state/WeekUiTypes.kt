package io.github.srejitk.elio.ui.screens.week

/** One recorded night for the Week sleep card: [label] day, [value] like "6h 54", [minutes] slept. */
data class NightUi(val label: String, val value: String, val minutes: Int, val isToday: Boolean = false)

/** Week sleep card: headline, gap line, the last 7 [nights] against [needMin], and tonight's bedtime target. */
data class WeekSleepUi(val title: String, val sub: String, val nights: List<NightUi>, val needMin: Int, val needLabel: String,
    val bedTitle: String? = null, val bedSub: String? = null, val usualLine: String? = null)

/** Verdict card: a [title] sentence and one [body] line. */
data class WeekVerdictUi(val title: String, val body: String)

/** The one ask drawn on the week line (title, sub). */
data class WeekAskUi(val title: String, val sub: String)
