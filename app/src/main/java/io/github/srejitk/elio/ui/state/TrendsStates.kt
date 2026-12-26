package io.github.srejitk.elio.ui.state

import java.time.LocalDate

/** One night's bar on Trends: [min] asleep (null when not recorded), [met] the need, [today] the latest night. */
data class NightBarUi(val label: String, val min: Int?, val met: Boolean, val today: Boolean)

/** One bedtime dot: [minAfter22] minutes after 22:00 (null with none), [onTarget] near the target. */
data class BedDotUi(val label: String, val minAfter22: Int?, val onTarget: Boolean)

data class PointsDayUi(val label: String, val date: LocalDate, val pts: Int?, val over: Boolean, val today: Boolean)

data class TrendsUi(
    val range: String, val reviewEyebrow: String? = null, val reviewTitle: String? = null,
    val nights: List<NightBarUi> = emptyList(), val needMin: Int = 0, val sleepRight: String = "", val sleepLine: String = "",
    val bedtimes: List<BedDotUi> = emptyList(), val focusTitle: String? = null, val bedLine: String = "",
    val days: List<PointsDayUi> = emptyList(), val budget: Int = 0, val pointsLine: String = "",
    val bigDay: LocalDate? = null, val bigDayLabel: String? = null,
    val hrv: List<Int?> = emptyList(), val hrvLow: Int? = null, val hrvHigh: Int? = null,
    val activeMin: Int? = null, val activeGoal: Int = 0)
