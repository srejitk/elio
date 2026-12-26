package io.github.srejitk.elio.ui.state

/** Raw inputs for the Your week screen, filled by a builder. Minutes are asleep minutes; points are per day. */
data class YourWeekInput(
    val range: String,
    val nightsMin: List<Int?>,
    val needMin: Int,
    val lastWeekAvgMin: Int?,
    val onTargetNights: Int,
    val bedSdMin: Int?,
    val rhrDelta: Int?,
    val workouts: Int,
    val activeMin: Int,
    val strengthDays: Int,
    val dayPts: List<Int?>,
    val budget: Int,
    val usualWeekPts: Int?,
    val numbers: List<Pair<String, String>>,
    val targetBed: String,
    /** When tonight's strap reminder would come. */
    val strapAt: String,
    /** When tonight's wind-down reminder comes; null when it is off. */
    val windDownAt: String?,
)

/** Rendered Your week screen state. [nights] reuses the Trends night bar type. */
data class YourWeekUi(
    val range: String,
    val eyebrow: String,
    val headline: String,
    val nights: List<NightBarUi>,
    val needMin: Int,
    val subline: String,
    val wentWell: String?,
    val focus: FocusUi,
    val activeMin: Int,
    val activeGoal: Int,
    val strengthDays: Int,
    val hint: String,
    val dayPts: List<Int?>,
    val budget: Int,
    val pointsLine: String,
    val numbers: List<Pair<String, String>>,
)

/** The one thing to focus on this week: [button] and [setLine]/[trackLine] are optional copy, [filled] counts progress. */
data class FocusUi(
    val kind: FocusKind,
    val text: String,
    val button: String?,
    val setLine: String?,
    val trackLine: String?,
    val filled: Int,
)

enum class FocusKind { STRAP, MORE, HIT, KEEP }
