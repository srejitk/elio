package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.*
import java.time.*

/** One night of the Sleep chart. [detail] is the plain sentence shown when the bar is tapped; [hasData] false = nothing recorded. */
data class NightBar(val dayLabel: String, val asleepMin: Int, val napMin: Int, val needMin: Int,
    val detail: String = "", val hasData: Boolean = asleepMin + napMin > 0)

/**
 * [debtLine] is the short title ("Sleep debt 6h 55"), [debtDetail] says what it means and how to clear it.
 * [regularityLine] is a plain read of bedtime steadiness; [bedtimeNote] sums up the [breakdown] ("In bed 02:14, up by 10:06").
 */
data class SleepState(val directive: String, val nights: List<NightBar>, val debtLine: String, val regularityLine: String,
    val bedtime: String, val breakdown: List<Pair<String, String>>, val naps: List<String>,
    val debtDetail: String = "", val bedtimeNote: String = "",
    /** [avgLine] average sleep against need and the previous 7 nights; [typicalLine] usual bed and wake as median ± spread. Empty = hide. */
    val avgLine: String = "", val typicalLine: String = "",
    /** For "Is it getting better?": [debtTrend] debt now against a week ago ("Debt down 25 min since last week"), [bedTrend] bedtime against last week and the target. Empty = no line. */
    val debtTrend: String = "", val bedTrend: List<String> = emptyList(),
    /** The steady-bedtime cue under the directive ("Aim for 22:45. Within 30 min either way keeps your rhythm steady."). Empty = hide. */
    val bedWindow: String = "",
    /**
     * Scene marks, all "HH:mm" (null/empty = not drawn): [target] the ideal bedtime while tonight is still short of it,
     * [windDown] when the reminder rings, [wake] the usual wake. [asleepLabel] reads "7h 22 asleep · up 09:47"; [prior] are
     * recent bedtimes newest first as (label, bed); [reminderOn] is whether the wind-down reminder is scheduled.
     */
    val target: String? = null, val windDown: String? = null, val wake: String? = null, val asleepLabel: String = "",
    val prior: List<Pair<String, String>> = emptyList(), val reminderOn: Boolean = false,
    /** The Sleep stages row's sub line; it says so when the device records no stages. */
    val stagesSub: String = "Light, deep and REM last night",
    /** The first two weeks ([Baseline]); null once the baseline is learned. */
    val learning: LearningUi? = null,
    val hero: DetailHeroUi? = null)
data class StageUi(val stage: Stage, val minutes: Int)
data class StageSpanUi(val startX: Float, val endX: Float, val stage: Stage)

/** [startLabel]/[endLabel] are the night's bed and wake clock times under the timeline ("" when unknown). */
data class StagesState(val title: String, val stages: List<StageUi>, val spans: List<StageSpanUi>, val line: String,
    val startLabel: String = "", val endLabel: String = "", val hero: DetailHeroUi? = null)

/**
 * Last 14 nights, oldest first. Labels like "Thu 8 Oct". Bed hours are noon-split (01:00 reads 25), wake hours plain clock
 * hours. [usualBed]/[usualWake] are the windows most nights fall in, [usualBedHour] the median bed, [targetBed] tonight's
 * planned bed (same noon-split scale). [summary] is the one takeaway, [varianceLine] the night-to-night swing in words.
 */
data class RegularityState(val directive: String, val bedHours: List<Pair<String, Float?>>, val wakeHours: List<Pair<String, Float?>>, val varianceLine: String,
    val summary: String = "", val usualBed: Pair<Float, Float>? = null, val usualWake: Pair<Float, Float>? = null,
    val usualBedHour: Float? = null, val targetBed: Float? = null,
    /** The ideal bedtime (same scale as [targetBed]) while tonight's step is still short of it; drawn as a dashed "Target" line. */
    val targetIdealBed: Float? = null, val hero: DetailHeroUi? = null)
data class MetricUi(val label: String, val value: String, val unit: String, val note: String)
data class BodyState(val headline: String, val syncedLine: String, val hrv: MetricUi, val hrvSeries: List<Float>, val hrvRange: String,
    val tiles: List<MetricUi>, val stages: List<StageUi>, val stagesLine: String, val bedVariance: String,
    /** [activityLine] is the one actionable line under the bars ("Used 9% of your 7-day budget. Room for a hard session today."). */
    val activityBars: List<ActivityDayUi>, val activityLine: String,
    /** Today's budget (a dashed marker only once a day reaches it); [activityToday] the one header message ("Today 170 of 300 pts"). */
    val activityBudget: Int = 0, val activityToday: String = "",
    /** One-line HRV verdict plus action ("Steady and in your range. Fine to train hard today."); [hrvTrend] its 7-night average. */
    val hrvVerdict: String = "", val hrvTrend: List<Float> = emptyList(),
    val metrics: BodyMetricsUi? = null,
    /** [hrvSeries] is 30 nights oldest first ending today, NaN where there is no reading; [hrvDates] has one date per entry. */
    val hrvDates: List<LocalDate> = emptyList(),
    /** Mean of the readings in the last 7 entries of [hrvSeries], in ms; null when there are none. */
    val hrvWeekAvg: Int? = null,
    /** Last night's time asleep ("7h 29"); empty when no stages are recorded. */
    val sleepTotal: String = "",
    /** Last night's breathing and blood oxygen, and the VO2 max estimate; null = no reading. */
    val breathing: MetricUi? = null, val bloodOxygen: MetricUi? = null, val vo2: MetricUi? = null,
    /** Signals this device never sends (see [DeviceSignals]); their spots say so instead of "no data yet". */
    val notFromDevice: Set<DeviceSignal> = emptySet())

/** Body metrics card: [weight], [bmi] and [whtr] (waist to height) as text, [range] the healthy weight band; [outside] when BMI is outside it; [needsHeight] when height is missing. */
data class BodyMetricsUi(val weight: String, val bmi: String?, val range: String?, val whtr: String?, val outside: Boolean, val needsHeight: Boolean,
    /** The opened BMI card: where the user sits on the scale, a one-line [bmiSummary] and what would move them ([bmiAdvice]). */
    val scale: BmiScaleUi? = null, val bmiSummary: String? = null, val bmiAdvice: List<String> = emptyList())

/** BMI on a bar from [axisMin] to [axisMax], the healthy band [healthyLow]..[healthyHigh] shaded and the user's [bmi] marked. */
data class BmiScaleUi(val bmi: Float, val healthyLow: Float, val healthyHigh: Float, val axisMin: Float = 15f, val axisMax: Float = 35f)

/**
 * A vitals detail (HRV, VO2 max). [headline] is the verdict plus action, from the data. [series] oldest first with one
 * [dates] entry per point (empty in old samples) and [trend] its 7-night average. [rangeLine] explains the personal
 * band ("Your usual: 52–66 ms, from the 23 nights before this week."). [stats] are label/value rows, [movers] the
 * "What moves it" list ([moversTitle]) tied to the user's own nights where possible, [explainer] a closing note.
 */
data class SeriesDetailState(val title: String, val headline: String, val value: MetricUi, val series: List<Float>,
    val bandLow: Float?, val bandHigh: Float?, val explainer: String,
    val dates: List<LocalDate> = emptyList(), val trend: List<Float> = emptyList(), val rangeLine: String? = null,
    val stats: List<Pair<String, String>> = emptyList(), val moversTitle: String = "What moves it",
    val movers: List<MoverUi> = emptyList(), val today: LocalDate? = null, val hero: DetailHeroUi? = null)

/** One "What moves it" row: a cause ("Short nights") and what it did for this user ("Lowest after your 5h 38 night on Wed"). */
data class MoverUi(val title: String, val line: String, val direction: MoverDirection? = null)

/** Which way a mover pushes the number: [UP] raises it, [DOWN] lowers it. */
enum class MoverDirection { UP, DOWN }
