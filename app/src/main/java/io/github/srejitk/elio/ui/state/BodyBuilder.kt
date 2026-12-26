package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.WindDownCue
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.ui.theme.Format
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Pure mapping from a DayModel to the Sleep, Stages, Regularity, Body, HRV and VO2 screen states. */
object BodyBuilder {
    private const val DASH = "–"
    private const val HERO_DASH = "\u2014"
    private const val NO_DATA = "no data yet"
    private val STAGE_ORDER = listOf(Stage.LIGHT, Stage.DEEP, Stage.REM)

    /** Matches the 15 min the engine allows to fall asleep when it sets lights out. */
    private const val FALL_ASLEEP_MIN = 15

    /** Tonight's bed is shown against the target only when they are this far apart. */
    private const val TARGET_GAP_MIN = 15

    /** Matches the 45 min the engine moves bedtime earlier per night ([SleepProcessor.lightsOut]'s floor). */
    private const val BED_STEP_MIN = 45

    private fun dayLabel(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    private fun dateLabel(d: LocalDate) = "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
    private fun minutesOf(h: Double) = (h * 60).roundToInt()

    private fun sdMin(values: List<Float>): Float? {
        if (values.size < 3) return null
        val mean = values.average()
        return (sqrt(values.sumOf { (it - mean) * (it - mean) / values.size }) * 60).toFloat()
    }

    /** Hour of day for a clock time; times before noon count as next-day so late beds sit above midnight. */
    private fun bedHour(t: ZonedDateTime): Float {
        val h = t.hour + t.minute / 60f
        return if (h < 12f) h + 24f else h
    }

    private fun wakeHour(t: ZonedDateTime): Float = t.hour + t.minute / 60f

    /** When [r] began and ended, on the clock it was slept on. */
    private fun bedOf(r: SleepRecord, m: DayModel): ZonedDateTime = r.startIn(m.snapshot.zone)
    private fun wakeOf(r: SleepRecord, m: DayModel): ZonedDateTime = r.endIn(m.snapshot.zone)

    private fun lastDays(m: DayModel, n: Int): List<LocalDate> =
        (n - 1 downTo 0).map { m.snapshot.date.minusDays(it.toLong()) }

    // ---------------------------------------------------------------- sleep

    private fun fullDate(d: LocalDate) = "${dayLabel(d)} ${dateLabel(d)}"

    /** Minutes rounded to the nearest [step]. */
    private fun roundTo(min: Int, step: Int) = ((min + step / 2) / step) * step

    /** "±40 min", "±1 h" or "±1h 45" (rounded to 5 min under the hour, 15 min from 53 min up). */
    internal fun swingText(sdMin: Int): String {
        val r = if (sdMin < 53) roundTo(sdMin, 5).coerceAtLeast(5) else roundTo(sdMin, 15)
        return when {
            r < 60 -> "±$r min"
            r % 60 == 0 -> "±${r / 60} h"
            else -> "±${Format.duration(r)}"
        }
    }

    /** Clock text for an hour on any scale (25.5 -> "01:30"), rounded down to [stepMin], or up when [up]. */
    internal fun clock(h: Float, stepMin: Int = 15, up: Boolean = false): String {
        val raw = Math.round(h * 60f).toDouble()
        val q = (if (up) kotlin.math.ceil(raw / stepMin) else kotlin.math.floor(raw / stepMin)).toInt() * stepMin
        val m = ((q % 1440) + 1440) % 1440
        return "%02d:%02d".format(Locale.US, m / 60, m % 60)
    }

    /** The window "most nights" fall in: drops the earliest and latest sixth. Null under 3 values. */
    internal fun usualWindow(values: List<Float>): Pair<Float, Float>? {
        if (values.size < 3) return null
        val s = values.sorted()
        val k = s.size / 6
        return s[k] to s[s.size - 1 - k]
    }

    /** "23:00–23:45" (or "between 23:00 and 23:45" with [words]); "around 23:00" when both ends round the same. */
    internal fun span(w: Pair<Float, Float>, words: Boolean = false): String {
        val a = clock(w.first)
        val b = clock(w.second, up = true)
        return when {
            a == b -> "around $a"
            words -> "between $a and $b"
            else -> "$a–$b"
        }
    }

    private class BedRead(val sdMin: Int, val window: Pair<Float, Float>)

    /** Bedtimes (noon-split) of the last 14 calendar nights: spread and usual window; null under 3 nights. */
    private fun bedRead(m: DayModel): BedRead? {
        val byDate = m.sleepDays.associateBy { it.date }
        val beds = lastDays(m, 14).mapNotNull { byDate[it]?.main?.let { r -> bedHour(bedOf(r, m)) } }
        val sd = sdMin(beds) ?: return null
        return BedRead(sd.roundToInt(), usualWindow(beds) ?: return null)
    }

    private const val STEADY_MIN = 25

    /** Clock minutes since midnight (not noon-split) of [t], for medians and spreads. */
    private fun clockMin(t: ZonedDateTime): Double = t.hour * 60.0 + t.minute

    /** Tonight's planned bed (this step toward the target, not the target itself) as "23:00", to the nearest 5 min. */
    private fun tonightBed(m: DayModel): String {
        val z = m.lightsOut.atZone(m.snapshot.zone)
        val min = ((z.hour * 60 + z.minute + 2) / 5 * 5) % 1440
        return "%02d:%02d".format(Locale.US, min / 60, min % 60)
    }

    /** "5h 05" or "55 min": a swing rounded to 5 min. */
    private fun shift(sdMin: Int): String = Format.duration(roundTo(sdMin, 5).coerceAtLeast(5))

    /** Plain verdict on bedtime steadiness with a target: "Steady · usually in bed 23:10 ± 15 min" or "Shifting by 55 min · pick 23:00". */
    private fun regularityVerdict(m: DayModel): String? {
        val r = bedRead(m) ?: return null
        if (r.sdMin <= STEADY_MIN) {
            val beds = lastDays(m, 14).mapNotNull { d -> m.sleepDays.firstOrNull { it.date == d }?.main?.let { clockMin(bedOf(it, m)) } }
            val t = WeeklyCoach.typical(beds) ?: return null
            return "Steady \u00b7 usually in bed ${WeekBuilder.typicalText(t.medianMin, t.spreadMin)}, last 14 nights"
        }
        return "Shifting by ${shift(r.sdMin)} \u00b7 pick ${tonightBed(m)}"
    }

    /** Short plain read of bedtime steadiness, for the Body card. */
    internal fun regularityTeaser(m: DayModel): String = regularityVerdict(m) ?: "A few more nights to learn your bedtime"

    private fun regularityLine(m: DayModel): String =
        regularityVerdict(m) ?: "A few more nights and this shows how steady your bedtime is."

    /** Average night against need, and against the 7 nights before when both have 3+ nights. Empty with no nights. */
    private fun avgLine(m: DayModel, needMin: Int): String {
        val byDate = m.sleepDays.associateBy { it.date }
        fun nights(range: IntRange) = range.mapNotNull { n -> byDate[m.snapshot.date.minusDays(n.toLong())]?.tstMin?.takeIf { it > 0 } }
        val week = nights(0..6)
        if (week.isEmpty()) return ""
        val avg = week.average().roundToInt()
        if (week.size < 3) {
            return if (week.size == 1) "Slept ${Format.duration(avg)} \u00b7 need ${Format.duration(needMin)}"
            else "Averaging ${Format.duration(avg)} over ${week.size} nights \u00b7 need ${Format.duration(needMin)}"
        }
        val gap = avg - needMin
        val vs = when {
            gap < -10 -> "${Format.duration(-gap)} under your ${Format.duration(needMin)} need"
            gap > 10 -> "${Format.duration(gap)} over your ${Format.duration(needMin)} need"
            else -> "about your ${Format.duration(needMin)} need"
        }
        val prev = nights(7..13)
        val trend = if (prev.size < 3) "" else {
            val d = avg - prev.average().roundToInt()
            " \u00b7 " + if (kotlin.math.abs(d) < 5) "same as the 7 nights before"
            else (if (d > 0) "+" else "-") + Format.duration(kotlin.math.abs(d)) + " vs the 7 nights before"
        }
        return "Averaging ${Format.duration(avg)} a night, $vs$trend"
    }

    /** Usual bed and wake over the last 14 nights as median and spread; empty with no nights. */
    private fun typicalLine(m: DayModel): String {
        val mains = lastDays(m, 14).mapNotNull { d -> m.sleepDays.firstOrNull { it.date == d }?.main }
        if (mains.size == 2) return "" // the midpoint of two unlike times is neither of them
        val bed = WeeklyCoach.typical(mains.map { clockMin(bedOf(it, m)) }) ?: return ""
        val wake = WeeklyCoach.typical(mains.map { clockMin(wakeOf(it, m)) }) ?: return ""
        return if (bed.spreadMin == null) "In bed ${WeekBuilder.typicalText(bed.medianMin, null)} \u00b7 up ${WeekBuilder.typicalText(wake.medianMin, null)}"
        else "Usually in bed ${WeekBuilder.typicalText(bed.medianMin, bed.spreadMin)} \u00b7 up ${WeekBuilder.typicalText(wake.medianMin, wake.spreadMin)} \u00b7 last 14 nights"
    }

    /** Debt now against a week ago (or yesterday when that week has too few nights), judged on the nights up to each date. Empty when neither can be told. */
    private fun debtTrend(m: DayModel): String {
        fun asOf(back: Long): Double? {
            val cutoff = m.snapshot.date.minusDays(back)
            val upTo = m.sleepDays.filter { !it.date.isAfter(cutoff) }
            return if (upTo.count { it.main != null } < 3) null else SleepProcessor.debtHours(upTo, m.needH)
        }
        val (before, since) = asOf(7)?.let { it to "since last week" } ?: asOf(1)?.let { it to "since yesterday" } ?: return ""
        val d = minutesOf(m.debtH) - minutesOf(before)
        return when {
            d <= -10 -> "Debt down ${Format.duration(-d)} $since"
            d >= 10 -> "Debt up ${Format.duration(d)} $since"
            else -> "Debt about the same $since"
        }
    }

    /** Usual bedtime this week against the 7 nights before and against the target; each needs 3+ nights. */
    private fun bedTrend(m: DayModel): List<String> {
        val byDate = m.sleepDays.associateBy { it.date }
        fun median(range: IntRange): Double? {
            val beds = range.mapNotNull { n -> byDate[m.snapshot.date.minusDays(n.toLong())]?.main?.let { bedHour(bedOf(it, m)) * 60.0 } }.sorted()
            if (beds.size < 3) return null
            return if (beds.size % 2 == 1) beds[beds.size / 2] else (beds[beds.size / 2 - 1] + beds[beds.size / 2]) / 2
        }
        val now = median(0..6) ?: return emptyList()
        return listOfNotNull(
            median(7..13)?.let { prev ->
                val d = (now - prev).roundToInt()
                if (kotlin.math.abs(d) < 5) "In bed about the same time as the 7 nights before"
                else "In bed ${Format.duration(kotlin.math.abs(d))} ${if (d < 0) "earlier" else "later"} than the 7 nights before"
            },
            m.idealLightsOut?.let { ideal ->
                val d = (now - bedHour(ideal.atZone(m.snapshot.zone)) * 60.0).roundToInt()
                val usual = "Last 7 nights: usually in bed ${clock((now / 60.0).toFloat(), 5)}"
                val target = clock(bedHour(ideal.atZone(m.snapshot.zone)), 5)
                if (kotlin.math.abs(d) < 5) "$usual, on your $target target"
                else "$usual, ${Format.duration(kotlin.math.abs(d))} ${if (d < 0) "before" else "after"} your $target target"
            },
        )
    }

    private fun nightDetail(d: LocalDate, today: Boolean, s: SleepDay?, needMin: Int, m: DayModel): String {
        val day = if (today) "Last night" else fullDate(d)
        if (s == null || (s.main == null && s.naps.isEmpty() && !s.missed)) return "$day · nothing recorded"
        val zone = m.snapshot.zone
        val napMin = s.naps.sumOf { it.asleepMin }
        val total = s.tstMin + napMin
        val slept = buildString {
            append("${Format.duration(s.tstMin)} asleep")
            if (napMin > 0) append(" + ${Format.duration(napMin)} nap")
        }
        val gap = total - needMin
        val verdict = when {
            gap < -10 -> "${Format.duration(-gap)} short of your ${Format.duration(needMin)} need"
            gap > 10 -> "${Format.duration(gap)} more than your need"
            else -> "about what you need"
        }
        val times = s.main?.let { " In bed ${Format.time(it.start, it.zone ?: zone)}, up ${Format.time(it.end, it.zone ?: zone)}." } ?: ""
        if (s.missed) {
            // no sleep was recorded: Elio counts it as a night awake, or as the hours the user entered
            val head = if (s.tstMin == 0) "No sleep recorded" else "Entered by you · ${Format.duration(s.tstMin)} asleep"
            val nap = if (napMin > 0) " + ${Format.duration(napMin)} nap" else ""
            return "$day · $head$nap · $verdict."
        }
        return "$day · $slept · $verdict.$times"
    }

    /** A Detail hero from a two-line [title] ("first\nsecond"); [learning] is the baseline line while the model is still learning. */
    private fun hero(m: DayModel, eyebrow: String, key: String, unit: String?, title: String): DetailHeroUi {
        val (t1, t2) = title.split("\n", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        return DetailHeroUi(eyebrow, key, unit, t1, t2, Baseline.learning(m)?.line)
    }

    fun sleep(m: DayModel): SleepState {
        val zone = m.snapshot.zone
        val needMin = minutesOf(m.needH)
        val byDate = m.sleepDays.associateBy { it.date }
        val days = lastDays(m, 7)
        val nights = days.map { d ->
            val s = byDate[d]
            NightBar(dayLabel(d), s?.tstMin ?: 0, s?.naps?.sumOf { it.asleepMin } ?: 0, needMin,
                nightDetail(d, d == m.snapshot.date, s, needMin, m),
                // a night with no sleep is data (a bar of zero), not a gap
                hasData = s != null && (s.missed || s.tstMin + s.naps.sumOf { it.asleepMin } > 0))
        }
        val bed = Format.time(m.lightsOut, zone)
        val debtMin = minutesOf(m.debtH)
        // with no night recorded at all there is nothing to call rested or behind
        val noData = nights.none { it.hasData }
        val missed = m.missedNight
        val directive = when {
            // up all night: debt says how far behind, but the plain fact comes first
            missed != null && missed.tstMin == 0 -> "Up all night.\nBed by $bed."
            noData -> "No sleep recorded yet.\nBed by $bed."
            debtMin >= 300 -> "Well behind on sleep.\nBed by $bed."
            debtMin >= 120 -> "Behind on sleep.\nBed by $bed."
            debtMin >= 45 -> "A little behind.\nBed by $bed."
            else -> "Well rested.\nBed by $bed."
        }

        // Tonight: lights out to your usual wake, less the time to fall asleep, is your need plus any payback.
        val wakeT = m.wakeTarget
        var wake = m.lightsOut.atZone(zone).toLocalDate().atTime(wakeT).atZone(zone).toInstant()
        while (!wake.isAfter(m.lightsOut)) wake = wake.plus(Duration.ofDays(1))
        val asleepTonight = Duration.between(m.lightsOut, wake).toMinutes().toInt() - FALL_ASLEEP_MIN
        val payback = (asleepTonight - needMin).let { if (it > 0) roundTo(it, 5) else 0 }
        val breakdown = buildList {
            add("Your usual need" to Format.duration(needMin))
            if (payback > 0) add("Catching up on debt" to "+${Format.duration(payback)}")
            add("Falling asleep" to "+${Format.duration(FALL_ASLEEP_MIN)}")
        }
        // the target only shows while tonight's step is still well short of it
        val ideal = m.idealLightsOut
        val gapMin = ideal?.let { Duration.between(it, m.lightsOut).toMinutes().toInt() } ?: 0
        val targetNote = if (ideal != null && gapMin >= TARGET_GAP_MIN)
            " Your target is ${Format.time(ideal, zone)}. Move earlier by about ${min(gapMin, BED_STEP_MIN)} min a night." else ""
        val bedtimeNote = "Bed by $bed, up at ${Format.time(wake, zone)}, your usual wake time.$targetNote"

        val debtLine = if (noData) "No sleep data yet" else if (debtMin < 5) "No sleep debt" else "Sleep debt ${Format.duration(debtMin)}"
        val debtDetail = when {
            noData -> "Wear your strap to bed. After a few nights Elio can show whether you owe sleep."
            debtMin < 5 -> "Over the last 2 weeks you've slept about what you need. Keep the same bedtime."
            payback <= 0 -> "Over the last 2 weeks you've slept ${Format.duration(debtMin)} less than you need. " +
                "An earlier night or a short nap chips away at it."
            else -> {
                val n = (debtMin + payback - 1) / payback
                val span = if (n <= 7) "in about $n night${if (n == 1) "" else "s"}" else "in about ${(n + 3) / 7} weeks"
                "Over the last 2 weeks you've slept ${Format.duration(debtMin)} less than you need. " +
                    "About ${Format.duration(payback)} extra a night clears it $span."
            }
        }
        val naps = days.flatMap { d ->
            byDate[d]?.naps.orEmpty().map { "${dayLabel(d)} · ${Format.duration(it.asleepMin)} nap at ${Format.time(it.start, it.zone ?: zone)}" }
        }
        val profile = m.snapshot.profile
        val lead = WindDownCue.lead(profile.windDownLeadMin)
        val reminderOn = profile.windDownReminder && NudgeKind.WIND_DOWN.name !in profile.nudgesOff
        // last nights' bedtimes, newest first
        val prior = m.sleepDays.mapNotNull { d -> d.main?.let { d.date to it } }.sortedByDescending { it.first }
            .take(3).mapIndexed { i, (date, main) -> (if (i == 0 && date == m.snapshot.date) "Last night" else dayLabel(date)) to Format.time(main.start, main.zone ?: zone) }
        return SleepState(directive, nights, debtLine, regularityLine(m), bed, breakdown, naps, debtDetail, bedtimeNote,
            avgLine(m, needMin), typicalLine(m), debtTrend(m), bedTrend(m),
            if (noData) "" else "Aim for $bed. Within 30 min either way keeps your rhythm steady.",
            target = if (ideal != null && gapMin >= TARGET_GAP_MIN) Format.time(ideal, zone) else null,
            windDown = Format.time(m.lightsOut.minusSeconds(lead * 60L), zone),
            wake = Format.time(wake, zone),
            asleepLabel = "${Format.duration(asleepTonight.coerceAtLeast(0))} asleep \u00b7 up ${Format.time(wake, zone)}",
            stagesSub = if (DeviceSignal.STAGES in DeviceSignals.missing(m)) "Not available from your device" else "Light, deep and REM last night",
            learning = Baseline.learning(m),
            prior = prior, reminderOn = reminderOn,
            hero = hero(m, "Sleep debt", if (noData) HERO_DASH else if (debtMin < 5) "None" else Format.duration(debtMin), null, directive))
    }

    // --------------------------------------------------------------- stages

    private fun stageMinutes(r: SleepRecord, s: Stage) =
        r.stages.filter { it.stage == s }.sumOf { Duration.between(it.start, it.end).toMinutes().toInt() }

    private fun stageUis(m: DayModel): List<StageUi> {
        val main = m.lastNight?.main ?: return emptyList()
        return STAGE_ORDER.map { StageUi(it, stageMinutes(main, it)) }
    }

    fun stages(m: DayModel): StagesState {
        val s = stagesBase(m)
        val asleep = m.lastNight?.tstMin?.takeIf { it > 0 }?.let { Format.duration(it) } ?: HERO_DASH
        return s.copy(hero = hero(m, "Asleep", asleep, null, s.title))
    }

    private fun stagesBase(m: DayModel): StagesState {
        val main = m.lastNight?.main
        if (DeviceSignal.STAGES in DeviceSignals.missing(m)) {
            return StagesState("Your device doesn\u2019t record sleep stages.\nElio plans from your total sleep.", emptyList(), emptyList(), DeviceSignals.NOT_FROM_DEVICE)
        }
        if (main == null || main.stages.isEmpty()) {
            return StagesState("No stages yet.\nCheck again after tonight.", emptyList(), emptyList(), NO_DATA)
        }
        val zone = main.zone ?: m.snapshot.zone
        val total = max(1.0, Duration.between(main.start, main.end).seconds.toDouble())
        val spans = main.stages.filter { it.stage != Stage.AWAKE }.map {
            StageSpanUi(
                (Duration.between(main.start, it.start).seconds / total).toFloat(),
                (Duration.between(main.start, it.end).seconds / total).toFloat(),
                it.stage,
            )
        }
        val deepSpans = main.stages.filter { it.stage == Stage.DEEP }.sortedBy { it.start }
        val deepTotal = deepSpans.sumOf { Duration.between(it.start, it.end).seconds }
        var run = 0L
        var half = main.start
        for (s in deepSpans) {
            val len = Duration.between(s.start, s.end).seconds
            if (run + len >= deepTotal / 2.0) { half = s.start.plusSeconds((deepTotal / 2.0 - run).toLong().coerceAtLeast(0)); break }
            run += len
        }
        val early = deepTotal > 0 && Duration.between(main.start, half).seconds < total / 3.0
        val title = when {
            deepTotal == 0L -> "No deep sleep logged.\nNothing to change."
            early -> "Deep came early.\nNothing to change."
            else -> "Deep came late.\nAim for a steadier bed."
        }
        val line = if (deepTotal == 0L) "Stages come from your strap. Some nights it logs none."
        else "Half your deep sleep landed before ${Format.time(half, zone)}."
        return StagesState(title, stageUis(m), spans, line, Format.time(main.start, zone), Format.time(main.end, zone))
    }

    // ----------------------------------------------------------- regularity

    fun regularity(m: DayModel): RegularityState {
        val r = regularityBase(m)
        val bedSd = sdMin(lastDays(m, 14).mapNotNull { d -> m.sleepDays.firstOrNull { it.date == d }?.main?.let { bedHour(bedOf(it, m)) } })
        return r.copy(hero = hero(m, "Bedtime swing", bedSd?.let { swingText(it.roundToInt()) } ?: HERO_DASH, null, r.directive))
    }

    private fun regularityBase(m: DayModel): RegularityState {
        val byDate = m.sleepDays.associateBy { it.date }
        val days = lastDays(m, 14)
        val bed = days.map { fullDate(it) to byDate[it]?.main?.let { r -> bedHour(bedOf(r, m)) } }
        val wake = days.map { fullDate(it) to byDate[it]?.main?.let { r -> wakeHour(wakeOf(r, m)) } }
        val beds = bed.mapNotNull { it.second }
        val wakes = wake.mapNotNull { it.second }
        val bedSd = sdMin(beds)
        val wakeSd = sdMin(wakes)
        if (bedSd == null || wakeSd == null) {
            return RegularityState("Still learning.\nA few more nights.", bed, wake, NO_DATA,
                summary = "After 3 nights this shows the times you usually go to bed and get up.")
        }
        val steady = STEADY_MIN.toFloat()
        val directive = when {
            bedSd <= steady && wakeSd <= steady -> "Bed and wake are steady.\nKeep it up."
            bedSd > steady && wakeSd <= steady -> "Wake is steady.\nBedtime moves around."
            wakeSd > steady && bedSd <= steady -> "Bed is steady.\nWake time moves around."
            else -> "Bed and wake move around.\nPick one bedtime: ${tonightBed(m)}."
        }
        // guarded: bedSd and wakeSd are non-null, so beds and wakes hold 3+ values and these four never return null
        val bedWin = usualWindow(beds)!!
        val wakeWin = usualWindow(wakes)!!
        val usual = beds.sorted()[beds.size / 2]
        val target = bedHour(m.lightsOut.atZone(m.snapshot.zone))
        val near = beds.count { kotlin.math.abs(it - usual) <= 0.5f }
        val bedT = WeeklyCoach.typical(beds.map { (it % 24f) * 60.0 })!!
        val wakeT = WeeklyCoach.typical(wakes.map { it * 60.0 })!!
        val summary = "Usually in bed ${WeekBuilder.typicalText(bedT.medianMin, bedT.spreadMin)} and up " +
            "${WeekBuilder.typicalText(wakeT.medianMin, wakeT.spreadMin)} over the last 14 nights. " +
            "Aim for ${clock(target, 1)} ± 30 min tonight, and keep it the same each night."
        val swing = "Night to night your bedtime swings by about ${swingText(bedSd.roundToInt())} and your wake time by " +
            "about ${swingText(wakeSd.roundToInt())}. On $near of ${beds.size} nights you went to bed within 30 min of " +
            "your usual ${clock(usual, 1)}."
        val ideal = m.idealLightsOut?.takeIf { Duration.between(it, m.lightsOut).toMinutes() >= TARGET_GAP_MIN }
        return RegularityState(directive, bed, wake, swing, summary, bedWin, wakeWin, usual, target,
            targetIdealBed = ideal?.let { bedHour(it.atZone(m.snapshot.zone)) })
    }

    // ----------------------------------------------------------------- body

    private fun latestNight(m: DayModel): NightSignals? = m.snapshot.nights.maxByOrNull { it.date }

    /** The newest night's HRV, or the latest earlier one when the newest has none. */
    private fun latestHrv(m: DayModel): NightSignals? = m.snapshot.nights.filter { it.hrvMs != null }.maxByOrNull { it.date }

    /** True when the HRV on show is an earlier night's because the newest night has no reading. */
    private fun hrvIsStale(m: DayModel): Boolean = latestNight(m)?.hrvMs == null && latestHrv(m) != null

    /** "yesterday" or "3 days ago": how far back [d] is from the model's day. */
    private fun ageText(m: DayModel, d: LocalDate): String {
        val days = java.time.temporal.ChronoUnit.DAYS.between(d, m.snapshot.date).toInt()
        return if (days <= 1) "yesterday" else "$days days ago"
    }

    /** The HRV tile: the latest reading, with its age when it is not last night's; "no data yet" with none. */
    private fun hrvMetric(m: DayModel, unit: String, range: ClosedFloatingPointRange<Double>?): MetricUi {
        if (DeviceSignal.HRV in DeviceSignals.missing(m)) return MetricUi("HRV", DASH, unit, DeviceSignals.NOT_FROM_DEVICE)
        val night = latestHrv(m)
        val tile = metric("HRV", night?.hrvMs, unit, 0) { rangeNote(it, range) }
        return if (night != null && hrvIsStale(m)) tile.copy(note = "${tile.note} \u00b7 ${ageText(m, night.date)}") else tile
    }

    private fun rangeNote(v: Double, r: ClosedFloatingPointRange<Double>?) = HrvRange.band(v, r)?.phrase ?: "normal"

    private fun metric(label: String, v: Double?, unit: String, decimals: Int, note: (Double) -> String) =
        if (v == null) MetricUi(label, DASH, unit, NO_DATA)
        else MetricUi(label, if (decimals == 0) v.roundToInt().toString() else "%.${decimals}f".format(Locale.US, v), unit, note(v))

    /**
     * [history] holds each past day's merged sessions and [stored] the persisted daily points (see [activityBars]);
     * without them only today's bar has a value.
     */
    fun body(
        m: DayModel, history: Map<LocalDate, List<ActivitySession>> = emptyMap(), stored: Map<LocalDate, Int> = emptyMap(),
    ): BodyState {
        val last = latestNight(m)
        val range = m.recovery.hrvRange
        val hrv = hrvMetric(m, "ms HRV", range)
        val points = hrvPoints(m, 30)
        val series = points.map { it.second }
        // the night line: one entry per day, ending today, NaN where there is no reading
        val byDay = points.toMap()
        val days30 = (29 downTo 0).map { m.snapshot.date.minusDays(it.toLong()) }
        val padded = if (series.isEmpty()) emptyList() else days30.map { byDay[it] ?: Float.NaN }
        val weekReadings = padded.takeLast(7).filter { !it.isNaN() }
        val headline = when (m.recovery.level) {
            Level.NORMAL -> if (m.sleepDays.none { it.main != null }) "No body data yet.\nSleep with your strap on."
            else "Your body is steady."
            Level.LIGHTER -> "Your body wants a lighter day."
            Level.LIGHTER_PLUS -> "Your body needs rest."
        }
        val synced = m.snapshot.lastSyncAt?.let { "synced ${Format.time(it, m.snapshot.zone)}" } ?: "not synced yet"
        val flags = m.recovery.flags
        val missing = DeviceSignals.missing(m)
        fun device(t: MetricUi, s: DeviceSignal) = if (s in missing) t.copy(note = DeviceSignals.NOT_FROM_DEVICE) else t
        val tiles = listOf(
            metric("Resting heart", last?.rhrBpm, "bpm", 0) { if (Flag.RHR_HIGH in flags) "a little high" else "normal" },
            device(metric("Breathing, asleep", last?.respRate, "/min", 1) { if (Flag.RR_HIGH in flags) "a little high" else "normal" }, DeviceSignal.BREATHING),
            device(metric("Blood oxygen, asleep", last?.spo2, "%", 0) { if (it < 93) "a little low" else "normal" }, DeviceSignal.BLOOD_OXYGEN),
            vo2Metric(m),
        )
        val stages = stageUis(m)
        val asleep = stages.filter { it.stage != Stage.AWAKE }.sumOf { it.minutes }
        fun reading(i: Int) = tiles[i].takeIf { it.value != DASH }
        val stagesLine = m.lastNight?.main?.let { "last night · ${Format.duration(it.asleepMin)}" } ?: NO_DATA
        val bars = activityBars(m, history, stored)
        return BodyState(
            headline, "Body · last 30 days · $synced", hrv, padded,
            if (range == null) DASH else "your range ${HrvRange.text(range.start, range.endInclusive)}",
            tiles, stages, stagesLine,
            regularityTeaser(m),
            bars, activityAdvice(bars, m.budgetPts, m.spentPts), m.budgetPts,
            if (m.budgetPts > 0) "Today ${Format.count(m.spentPts)} of ${Format.count(m.budgetPts)} pts" else "Today ${Format.count(m.spentPts)} pts",
            (if (DeviceSignal.HRV in missing) NO_HRV_DEVICE else hrvVerdict(series, range, m.recovery.level, hrvIsStale(m))).line,
            rollingMean(series), metrics(m),
            hrvDates = if (padded.isEmpty()) emptyList() else days30,
            hrvWeekAvg = weekReadings.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            sleepTotal = if (asleep > 0) Format.duration(asleep) else "",
            breathing = reading(1), bloodOxygen = reading(2), vo2 = reading(3),
            notFromDevice = missing,
        )
    }

    /** Weight, BMI, healthy range and waist-to-height as text; BMI rows need a height, the waist row a waist. */
    fun metrics(m: DayModel): BodyMetricsUi {
        fun f(v: Double, d: Int) = String.format(Locale.ROOT, "%.${d}f", v)
        val h = m.heightCm
        val w = m.weightKg
        val waist = m.snapshot.profile.waistCm
        val band = h?.let { BodyMetrics.healthyWeightKg(it) }
        val bmi = h?.let { BodyMetrics.bmi(w, it) }
        return BodyMetricsUi(
            weight = "${f(w, 1)} kg",
            bmi = bmi?.let { "BMI ${f(it, 1)}" },
            range = band?.let { "Healthy weight for ${h.roundToInt()} cm: ${f(it.start, 1)}\u2013${f(it.endInclusive, 1)} kg" },
            whtr = if (h != null && waist != null) "Waist-to-height ${f(BodyMetrics.waistToHeight(waist, h), 2)} \u00b7 aim under 0.50" else null,
            outside = band != null && w !in band,
            needsHeight = h == null,
            scale = bmi?.let { BmiScaleUi(it.toFloat(), BMI_LOW.toFloat(), BMI_HIGH.toFloat()) },
            bmiSummary = bmi?.let { bmiSummary(it) },
            bmiAdvice = if (band != null && h != null) bmiAdvice(w, band, h) else emptyList(),
        )
    }

    private const val BMI_LOW = 18.5
    private const val BMI_HIGH = 24.9

    /** Where BMI sits against the healthy band, in plain words and no category labels. */
    internal fun bmiSummary(bmi: Double): String = when {
        bmi < BMI_LOW -> "Below the healthy range"
        bmi <= BMI_HIGH -> "In the healthy range"
        bmi <= BMI_HIGH + 1.0 -> "Just above the healthy range"
        else -> "Above the healthy range"
    }

    /** What to do about it: the kilos to the nearest edge of the band, a gentle pace, and the caveat that BMI is rough. */
    internal fun bmiAdvice(w: Double, band: ClosedFloatingPointRange<Double>, heightCm: Double): List<String> {
        fun kg(v: Double) = String.format(Locale.ROOT, "%.1f", v)
        val caveat = "BMI can't tell muscle from fat, so treat it as a rough guide."
        val gap = when {
            w > band.endInclusive -> w - band.endInclusive
            w < band.start -> band.start - w
            else -> 0.0
        }
        if (gap == 0.0) {
            return listOf(
                "Anything from ${kg(band.start)} to ${kg(band.endInclusive)} kg is healthy at ${heightCm.roundToInt()} cm. You are inside it.",
                caveat,
            )
        }
        val up = w < band.start
        val edge = if (up) band.start else band.endInclusive
        val verb = if (up) "gain" else "lose"
        // 0.25 to 0.5 kg a week is a steady, sustainable pace
        val fast = ceil(gap / 0.5).toInt().coerceAtLeast(1)
        val slow = ceil(gap / 0.25).toInt().coerceAtLeast(1)
        val pace = if (fast == slow) "about $fast ${if (fast == 1) "week" else "weeks"}" else "about $fast\u2013$slow weeks"
        return listOf(
            "To reach ${kg(edge)} kg, $verb ${kg(gap)} kg.",
            "A steady 0.25\u20130.5 kg a week is a gentle pace: $pace.",
            if (up) "Eating a little more, and strength sessions, help." else "Regular sessions and enough sleep both help.",
            caveat,
        )
    }

    /**
     * The last 7 days, oldest first, keyed by date (never by position: the stored history skips days with no record).
     * Today is the model's spend. A past day uses its loaded sessions when it has any, else its stored daily points
     * (an explicit 0 is a worn rest day), else null for nothing recorded.
     */
    internal fun activityBars(
        m: DayModel, history: Map<LocalDate, List<ActivitySession>>, stored: Map<LocalDate, Int>,
    ): List<ActivityDayUi> = lastDays(m, 7).map { d ->
        val today = d == m.snapshot.date
        val sessions = if (today) m.sessions else history[d].orEmpty()
        val pts = when {
            today -> m.spentPts
            sessions.isNotEmpty() -> sessions.sumOf { it.pts }
            else -> stored[d]
        }
        ActivityDayUi(dayLabel(d), d, pts, today, sessions.count { it.activity != Activity.MEDITATION && !it.isEveryday })
    }

    /**
     * The one line under the 7-day bars: how much of the week's budget went (today's budget x 7, an approximation)
     * and what to do with what is left. The total counts only days with a record.
     */
    internal fun activityAdvice(bars: List<ActivityDayUi>, budget: Int, spentToday: Int): String {
        val known = bars.mapNotNull { it.pts }
        if (known.isEmpty()) return "No activity yet. Wear your strap through the day to start counting."
        if (budget <= 0) return "Avg ${Format.count(Math.round(known.average()).toInt())} pts a day over the last 7 days."
        val pct = Math.round(100.0 * known.sum() / (budget * 7.0)).toInt()
        val used = "Used $pct% of your 7-day budget."
        val left = budget - spentToday
        return when {
            left <= 0 -> "$used Today's is spent, so keep the rest of it easy."
            pct >= 85 -> "$used Plan an easy day tomorrow."
            left >= budget / 2 -> "$used Room for a hard session today."
            else -> "$used Save the hard session for tomorrow."
        }
    }

    // ------------------------------------------------------------ detail

    private fun vo2Metric(m: DayModel) =
        metric("VO2 max", m.snapshot.vo2, "ml/kg", 0) { "1 reading" }

    private fun longDate(d: LocalDate) = "${dayLabel(d)} ${dateLabel(d)}"

    /** Last 30 nights with an HRV reading, oldest first. */
    private fun hrvPoints(m: DayModel, n: Int = 30): List<Pair<LocalDate, Float>> =
        m.snapshot.nights.sortedBy { it.date }.takeLast(n).mapNotNull { n -> n.hrvMs?.let { n.date to it.toFloat() } }

    internal enum class Trend { RISING, FALLING, STEADY }

    /** Trailing mean over up to [window] points, so one spiky night does not dominate the chart. */
    internal fun rollingMean(v: List<Float>, window: Int = 7): List<Float> =
        v.indices.map { i -> v.subList(max(0, i - window + 1), i + 1).average().toFloat() }

    /** The last 3 nights against the 7 before them; a move under max(3, 5%) is steady. */
    internal fun trendOf(v: List<Float>): Trend {
        if (v.size < 6) return Trend.STEADY
        val recent = v.takeLast(3).average()
        val prior = v.dropLast(3).takeLast(7).average()
        val threshold = max(3.0, prior * 0.05)
        return when {
            recent - prior > threshold -> Trend.RISING
            prior - recent > threshold -> Trend.FALLING
            else -> Trend.STEADY
        }
    }

    /** How many of the latest values in a row satisfy [p]. */
    private fun latestRun(v: List<Float>, p: (Float) -> Boolean) = v.asReversed().takeWhile(p).size

    /** [title] is the two-line headline; [line] the same verdict on one line for the Body card. */
    internal data class Verdict(val title: String) {
        val line: String get() = title.replace("\n", " ")
    }

    /**
     * Verdict plus action from the latest nights against the personal range and the recent trend. Training is only
     * cleared when the day's [level] is NORMAL; otherwise the range status stands and the action is to keep it light.
     * With [stale] the latest reading is an earlier night's, so it is named as the last reading, not as today's.
     */

    /** The verdict when the device never sends HRV: what Elio leans on instead. */
    internal val NO_HRV_DEVICE = Verdict("Your device doesn\u2019t record HRV.\nElio plans from your sleep and resting heart rate.")

    internal fun hrvVerdict(v: List<Float>, range: ClosedFloatingPointRange<Double>?, level: Level = Level.NORMAL, stale: Boolean = false): Verdict {
        if (v.isEmpty()) return Verdict("No reading yet.\nWear your strap overnight.")
        if (range == null) return Verdict("Still learning your normal.\nTrain as you feel for now.")
        val below = latestRun(v) { HrvRange.band(it.toDouble(), range) == HrvRange.Band.BELOW }
        val above = latestRun(v) { HrvRange.band(it.toDouble(), range) == HrvRange.Band.ABOVE }
        val light = if (level == Level.NORMAL) null else "Other signals say keep today light."
        if (stale) {
            val where = when { below > 0 -> "below your range"; above > 0 -> "above your range"; else -> "in your range" }
            return Verdict("Last reading ${v.last().roundToInt()} ms, $where." + (light?.let { "\n$it" } ?: ""))
        }
        fun status(s: String, action: String) = Verdict("$s\n${light ?: action}")
        return when {
            below >= 2 -> Verdict("Below your range $below nights running.\nKeep today easy, sleep early.")
            below == 1 -> Verdict("A little below your range.\nGo lighter today.")
            above >= 1 -> status("Above your range.", "Fine to train today.")
            else -> when (trendOf(v)) {
                Trend.FALLING -> status("In range, drifting down.", "Train, but keep it moderate.")
                Trend.RISING -> status("In range and climbing.", "Fine to train hard today.")
                Trend.STEADY -> status("Steady and in your range.", "Fine to train hard today.")
            }
        }
    }

    /** [history] holds past days' sessions so "What moves it" can name the session before the lowest night. */
    fun hrv(m: DayModel, history: Map<LocalDate, List<ActivitySession>> = emptyMap()): SeriesDetailState {
        val last = latestNight(m)
        val range = m.recovery.hrvRange
        val value = hrvMetric(m, "ms", range)
        // up to 90 nights when the store holds them (the 30/90 toggle); the numbers below stay on the last 30
        val points = hrvPoints(m, 90)
        val series = points.map { it.second }
        val recent = hrvPoints(m, 30)
        val recentSeries = recent.map { it.second }
        fun ms(x: Double) = "${x.roundToInt()} ms"
        val stats = buildList {
            if (recentSeries.isNotEmpty()) add("${min(7, recentSeries.size)}-night average" to ms(recentSeries.takeLast(7).average()))
            if (recentSeries.size > 7) add("${recentSeries.size}-night average" to ms(recentSeries.average()))
            recent.minByOrNull { it.second }?.takeIf { recentSeries.size > 1 }?.let { (d, x) -> add("Lowest, ${longDate(d)}" to ms(x.toDouble())) }
        }
        val baseNights = m.snapshot.nights.sortedBy { it.date }.dropLast(7).count { it.hrvMs != null }
        val rangeLine = when {
            range != null -> "Your usual: ${HrvRange.text(range.start, range.endInclusive)} ms, from the " +
                "$baseNights nights before this week. One night outside it is normal."
            series.isNotEmpty() -> "Elio learns your normal range after 14 nights with HRV. ${recentSeries.size} so far."
            else -> null
        }
        val verdict = if (DeviceSignal.HRV in DeviceSignals.missing(m)) NO_HRV_DEVICE else hrvVerdict(series, range, m.recovery.level, hrvIsStale(m))
        val noHrv = DeviceSignal.HRV in DeviceSignals.missing(m)
        val hrvHero = if (noHrv) hero(m, "HRV", "", null, verdict.title)
        else hero(m, "Last night", series.lastOrNull()?.roundToInt()?.toString() ?: HERO_DASH, if (series.isEmpty()) null else "ms", verdict.title)
        return SeriesDetailState("Heart rate variability", verdict.title, value, series,
            range?.start?.toFloat(), range?.endInclusive?.toFloat(), "",
            dates = points.map { it.first }, trend = rollingMean(series), rangeLine = rangeLine, stats = stats,
            movers = hrvMovers(m, recent.takeLast(14), history, range), today = m.snapshot.date, hero = hrvHero)
    }

    /** Sleep, hard sessions, alcohol and illness, each tied to the lowest recent night when the data allows. */
    private fun hrvMovers(
        m: DayModel, recent: List<Pair<LocalDate, Float>>, history: Map<LocalDate, List<ActivitySession>>,
        range: ClosedFloatingPointRange<Double>?,
    ): List<MoverUi> {
        val needMin = minutesOf(m.needH)
        val low = recent.minByOrNull { it.second }?.takeIf { recent.size > 1 }
        val lowTag = low?.let { (d, x) -> "${x.roundToInt()} ms on ${longDate(d)}" }
        val sleepMin = low?.let { (d, _) ->
            m.sleepDays.firstOrNull { it.date == d }?.tstMin?.takeIf { it > 0 }
                ?: m.snapshot.nights.firstOrNull { it.date == d }?.asleepMin
        }
        val sleep = if (lowTag != null && sleepMin != null && sleepMin < needMin - 45)
            "Your lowest lately, $lowTag, came after a ${Format.duration(sleepMin)} night."
        else "A short night pulls it down the next morning. Your need is about ${Format.duration(needMin)}."
        val hard = low?.let { (d, _) ->
            history[d.minusDays(1)].orEmpty().filter { it.activity != Activity.MEDITATION && !it.isEveryday }.maxByOrNull { it.pts }
        }
        val session = if (lowTag != null && hard != null)
            "Your lowest lately, $lowTag, followed a ${Format.activityName(hard.activity).lowercase()} (${Format.count(hard.pts)} pts) the day before."
        else "A hard day can lower it for a night or two. It should climb back after."
        val below = range?.let { r -> latestRun(recent.map { it.second }) { it < r.start } } ?: 0
        val illness = if (below >= 2 && Flag.RHR_HIGH in m.recovery.flags)
            "Low $below nights with a higher resting heart. If you feel run down, rest today."
        else "Low for 3 nights or more with a higher resting heart can be the start of a cold."
        return listOf(
            MoverUi("Sleep", sleep, MoverDirection.DOWN),
            MoverUi("Hard sessions", session, MoverDirection.DOWN),
            MoverUi("Alcohol", "Even one or two drinks lower it that night. Worth noting if a dip has no other cause.", MoverDirection.DOWN),
            MoverUi("Illness", illness, MoverDirection.DOWN),
        )
    }

    fun vo2(m: DayModel): SeriesDetailState {
        val v = m.snapshot.vo2
        val value = MetricUi("VO2 max", v?.roundToInt()?.toString() ?: DASH, "ml/kg/min",
            if (v == null) NO_DATA else "one reading so far")
        val headline = if (v == null) "No estimate yet.\nRun outdoors with the strap." else "One reading so far.\nRun outdoors to add more."
        val stats = if (v == null) emptyList() else listOf("Latest estimate" to "${v.roundToInt()} ml/kg/min")
        val movers = listOf(
            MoverUi("Outdoor runs", "Run outside with the strap and your phone's GPS for at least 10 minutes. Zepp adds an estimate after each one.", MoverDirection.UP),
            MoverUi("Steady effort", "Hold an even pace for part of the run. Stop-start sessions and treadmill runs often give no estimate.", MoverDirection.UP),
            MoverUi("Easy zone 2 runs", "These are what raise it, over weeks. It changes slowly, so look at months, not days.", MoverDirection.UP),
        )
        return SeriesDetailState("VO2 max", headline, value, listOfNotNull(v?.toFloat()), null, null, "",
            stats = stats, moversTitle = if (v == null) "How to get a reading" else "How to get more readings",
            movers = movers, today = m.snapshot.date,
            hero = hero(m, if (v == null) "Estimate" else "Latest estimate", v?.roundToInt()?.toString() ?: HERO_DASH,
                if (v == null) null else "ml/kg/min", headline))
    }
}
