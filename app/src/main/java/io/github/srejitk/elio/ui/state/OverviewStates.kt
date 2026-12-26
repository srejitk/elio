package io.github.srejitk.elio.ui.state

/** What the overview asks for: the one signal to change, or why there is none. */
enum class OverviewKind { SLEEP, COFFEE, ACTIVITY, WATCH, STEADY, LEARNING, NO_NIGHTS }

/** What the overview's button does. */
enum class OverviewAction { SET_FOCUS, TODAY_PLAN, SLEEP_GOAL, NONE }

/** The four rows, top to bottom in the order cause leads to effect. */
enum class OverviewLane { COFFEE, SLEEP, RECOVERY, ACTIVITY }

/**
 * One column. [coffeeMin] is the last cup of the day before, in minutes after that day's midnight (past 1440 after
 * midnight); [lateCoffee] means it came after last call and left more than the sleep-safe amount at bedtime. [sleepMin],
 * [hrv] and [pts] are null when not recorded.
 */
data class OverviewDay(
    /** "Thursday 10 December" and "Th". */
    val name: String, val label: String,
    /** The day before, "Wed": the day [coffeeMin] belongs to. */
    val coffeeDay: String,
    val coffeeMin: Int?, val lateCoffee: Boolean, val sleepMin: Int?, val hrv: Int?, val pts: Int?,
    val today: Boolean = false,
)

/** Raw numbers for the overview, seven days oldest first and today last. */
data class OverviewInput(
    val range: String, val days: List<OverviewDay>, val needMin: Int, val hrvLow: Int?, val hrvHigh: Int?,
    /** A usual day's points, the line the bars are read against, and [todayBudget] after today's recovery. */
    val usualBudget: Int, val todayBudget: Int, val budgetEstimated: Boolean,
    /** Last call for one filter coffee, minutes since midnight. */
    val lastCallMin: Int,
    val nightsLearned: Int,
    /** The bedtime to aim for, tonight's bedtime on the way there, and the sleep the target leaves. */
    val targetBed: String, val tonightBed: String, val targetAsleepMin: Int,
    val hasSleepGoal: Boolean = false,
    /** When the wind-down reminder comes, null with it off; [lastCallNudge] is the coffee reminder. */
    val windDownAt: String? = null, val lastCallNudge: Boolean = true,
)

data class OverviewHeroUi(val eyebrow: String, val title: String, val why: String, val cta: String?, val action: OverviewAction,
    /** Shown in place of the button once the focus is set. */
    val setLine: String = "")

/** One row: [value] is its verdict for the week, [selected] what it says for each day, [flags] the days out of line. */
data class OverviewLaneUi(val lane: OverviewLane, val name: String, val value: String, val selected: List<String>, val flags: List<Boolean>)

/** The block that ties days and rows together: day columns [from]..[to], rows [top]..[bottom]. */
data class OverviewLinkUi(val from: Int, val to: Int, val top: OverviewLane, val bottom: OverviewLane)

data class OverviewUi(
    val kind: OverviewKind, val range: String, val hero: OverviewHeroUi, val line: String,
    val days: List<OverviewDay>, val stories: List<String>, val lanes: List<OverviewLaneUi>, val link: OverviewLinkUi?,
    val needMin: Int, val hrvLow: Int?, val hrvHigh: Int?, val budget: Int, val lastCallMin: Int,
    /** Nights learned, only while learning. */
    val nightsLearned: Int? = null,
)
