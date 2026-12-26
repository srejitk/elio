package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.HcMappers
import io.github.srejitk.elio.data.Hydration
import io.github.srejitk.elio.data.LastSync
import io.github.srejitk.elio.data.LiveSnapshot
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.SyncResult
import io.github.srejitk.elio.data.WindDownCue
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.screens.after.AfterScene
import io.github.srejitk.elio.ui.screens.week.*
import io.github.srejitk.elio.ui.theme.Format
import java.time.*
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object WeekBuilder {
    private val EN = Locale.ENGLISH

    private fun row(s: ActivitySession, zone: ZoneId): SessionRowUi {
        if (s.isEveryday) return SessionLines.everydayRow(s).copy(canOpen = false)
        val min = s.end?.let { Duration.between(s.start, it).toMinutes().toInt() }
        val parts = listOfNotNull(Format.time(s.start, zone), min?.let { Format.duration(it) }, if (s.end != null) "done" else "in progress",
            SessionLines.fromApp(s))
        return SessionRowUi(s.id, s.activity, Format.activityName(s.activity), parts.joinToString(" · "), s.pts, s.end != null, SessionLines.canOpen(s))
    }

    private fun dateTitle(d: LocalDate): String =
        "${d.dayOfWeek.getDisplayName(TextStyle.FULL, EN)} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, EN)}"

    private fun short(d: LocalDate): String = "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, EN)}"

    /** "19–25 Oct", or "28 Sep – 4 Oct" across a month. */
    private fun range(monday: LocalDate): String {
        val sunday = monday.plusDays(6)
        return if (monday.month == sunday.month) "${monday.dayOfMonth}–${short(sunday)}" else "${short(monday)} – ${short(sunday)}"
    }

    private fun pts(n: Int) = Format.count(n)

    /** Everyday activity spans its first to last bout, so its minutes are its time in zone 2+, not the span. */
    private fun minutes(s: ActivitySession, now: Instant): Int =
        if (s.isEveryday) (s.activeSec ?: 0) / 60
        else Duration.between(s.start, minOf(s.end ?: now, now)).toMinutes().toInt().coerceAtLeast(0)

    /** Sessions as spent segments, then the unspent budget as reserve. */
    private fun segments(sessions: List<ActivitySession>, budget: Int?): List<Segment> {
        val spent = sessions.filter { it.pts > 0 }.map { Segment(it.activity, it.pts, false) }
        val left = (budget ?: 0) - sessions.sumOf { it.pts }
        return if (left > 0) spent + Segment(null, left, false) else spent
    }

    private fun workout(s: ActivitySession, now: Instant) =
        WorkoutUi(s.activity, "${Format.activityName(s.activity)} ${Format.duration(minutes(s, now))}")

    /** Meditation is a rest block, not a workout: it shows in the rows but not in workout counts or active minutes. */
    private fun isWorkout(s: ActivitySession) = s.activity != Activity.MEDITATION && !s.isEveryday

    private fun night(m: DayModel, d: LocalDate, extras: Map<LocalDate, DayExtras>): SleepDay? =
        (extras[d]?.sleep ?: m.sleepDays.firstOrNull { it.date == d })?.takeIf { it.tstMin > 0 }

    private fun signals(m: DayModel, d: LocalDate): NightSignals? = m.snapshot.nights.firstOrNull { it.date == d }

    private fun steps(m: DayModel, d: LocalDate, extras: Map<LocalDate, DayExtras>): Int? =
        extras[d]?.steps ?: if (d == m.snapshot.date) m.snapshot.stepsToday else null

    private fun budget(m: DayModel, d: LocalDate, extras: Map<LocalDate, DayExtras>): Int? =
        if (d == m.snapshot.date) m.budgetPts else extras[d]?.budgetPts

    /** "Slept 7h 10 · bed 23:40 · up 07:05", or just the duration when the strap logged no main sleep. */
    private fun sleepLine(n: SleepDay, zone: ZoneId): String {
        val main = n.main ?: return "Slept ${Format.duration(n.tstMin)}"
        return "Slept ${Format.duration(n.tstMin)} · bed ${Format.time(main.start, main.zone ?: zone)} · up ${Format.time(main.end, main.zone ?: zone)}"
    }

    /** ", above your range" and the like, from the shared [HrvRange]; nothing with no range yet. */
    private fun hrvNote(m: DayModel, v: Double): String = HrvRange.band(v, m.recovery.hrvRange)?.let { ", ${it.phrase}" }.orEmpty()

    private fun hhmm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

    private fun clockText(min: Int) = "%02d:%02d".format((min / 60) % 24, min % 60)

    /** "± 25 min" (rounded to 5), or "± 1h 05" from an hour up. */
    private fun plusMinus(sd: Int): String {
        val r = (((sd + 2) / 5) * 5).coerceAtLeast(5)
        return "\u00b1 ${Format.duration(r)}"
    }

    /** "23:10 ± 25 min", or just "23:10" when under 3 nights give no spread. */
    internal fun typicalText(median: Int, spread: Int?) = clockText(median) + (spread?.takeIf { it >= 3 }?.let { " ${plusMinus(it)}" } ?: "")

    /** "+18 min vs last week", "-1h 05 vs last week", or "same as last week" within 5 min. */
    internal fun deltaText(min: Int): String {
        if (kotlin.math.abs(min) < 5) return "same as last week"
        return (if (min > 0) "+" else "-") + Format.duration(kotlin.math.abs(min)) + " vs last week"
    }

    /** Label/value rows for the coaching card's Details; rows with no data are left out. */
    internal fun coachingRows(r: WeekReview, idealBed: LocalTime?): List<Pair<String, String>> = listOfNotNull(
        r.avgSleepMin?.let {
            "Sleep" to "${Format.duration(it)} avg \u00b7 need ${Format.duration(r.needMin)}" +
                (r.avgDeltaMin?.let { d -> " \u00b7 ${deltaText(d)}" } ?: "")
        },
        if (idealBed != null && r.bedOnTarget != null) "Bedtime" to "${r.bedOnTarget} of ${r.nightsCounted} within 15 min of your ${hhmm(idealBed)} target" else null,
        r.bedMedianMin?.let { "Usually in bed, last 7 nights" to typicalText(it, r.bedSdMin) }
            ?: r.bedSdMin?.let { "Bedtime spread, last 7 nights" to plusMinus(it) },
        r.wakeMedianMin?.let { "Usually up, last 7 nights" to typicalText(it, r.wakeSdMin) },
        r.rhrDelta?.let {
            val n = Math.round(Math.abs(it)).toInt()
            "Resting heart" to when {
                n == 0 -> "Same as last week"
                it < 0 -> "$n bpm lower than last week"
                else -> "$n bpm higher than last week"
            }
        },
        "Workouts" to r.workouts.toString(),
    )

    private fun nights(n: Int) = if (n == 1) "1 night" else "$n nights"

    /** The verdict sentence: how the average night compares with the need. */
    internal fun headline(r: WeekReview): String {
        val avg = r.avgSleepMin ?: return "No sleep recorded in the last 7 days"
        if (r.nightsCounted < 3) return "Only ${nights(r.nightsCounted)} recorded so far"
        val gap = avg - r.needMin
        return when {
            gap < -30 -> "Sleep averages ${Format.duration(-gap)} under your need"
            gap > 30 -> "Sleep averages ${Format.duration(gap)} over your need"
            else -> "Sleep averages about what you need"
        }
    }

    /** One specific positive from the week, or empty when there is no data to praise. */
    internal fun wentWell(r: WeekReview, idealBed: LocalTime?): String {
        val avg = r.avgSleepMin
        if (avg == null) return if (r.workouts >= 3) "${r.workouts} sessions this week" else ""
        if (r.nightsCounted < 3) return "${nights(r.nightsCounted)} recorded"
        val onTarget = r.bedOnTarget
        val sd = r.bedSdMin
        val rhr = r.rhrDelta
        val hrv = r.hrvDelta
        val delta = r.avgDeltaMin
        return when {
            avg >= r.needMin - 30 ->
                "Sleep averaged ${Format.duration(avg)} against a need of ${Format.duration(r.needMin)}" +
                    (delta?.takeIf { it >= 5 }?.let { ", up ${Format.duration(it)} on last week" } ?: "")
            idealBed != null && onTarget != null && onTarget >= 5 -> "Within 15 min of your ${hhmm(idealBed)} target bedtime on $onTarget of ${r.nightsCounted} nights"
            sd != null && sd <= 25 -> "Bedtime held within ${Format.duration(sd)}"
            rhr != null && rhr <= -1.0 -> "Resting heart rate is ${Math.round(-rhr)} bpm lower than last week"
            hrv != null && hrv >= 2.0 -> "HRV is up ${Math.round(hrv)} ms on last week"
            r.workouts >= 3 -> "${r.workouts} sessions this week"
            delta != null && delta >= 15 -> "Sleep is up ${Format.duration(delta)} on last week"
            else -> "${nights(r.nightsCounted)} recorded"
        }
    }

    /** The one concrete action for the coming week, with a number in it. */
    internal fun toImprove(r: WeekReview, idealBed: LocalTime?, lightsOut: LocalTime): String {
        val avg = r.avgSleepMin ?: return "Wear your strap to bed so Elio can read your sleep."
        if (r.nightsCounted < 3) return "Wear your strap for 3 nights to see a trend."
        // nights are counted against the target (idealBed), so name it as the target; without one, tonight's step stands in
        val aim = if (idealBed != null) "your ${hhmm(idealBed)} target bedtime" else "bed by ${hhmm(lightsOut)}"
        return when (r.focus) {
            Focus.SLEEP_MORE -> "Add ${Format.duration(r.needMin - avg)} a night: aim for $aim on 5 of 7 nights."
            Focus.HIT_BEDTIME -> "Aim for $aim on 5 of 7 nights." + (r.bedOnTarget?.let { " You made it on $it." } ?: "")
            Focus.STEADY_BEDTIME -> "Keep bedtime within 30 min of ${hhmm(lightsOut)} on 5 of 7 nights. It moved ${plusMinus(r.bedSdMin ?: 0)}."
            Focus.MOVE_MORE -> "Fit in 3 sessions. You did ${if (r.workouts == 0) "none" else r.workouts.toString()}."
            Focus.KEEP_GOING -> "Good week. Keep your routine."
        }
    }

    internal fun coachingUi(r: WeekReview, idealBed: LocalTime?, lightsOut: LocalTime): CoachingUi =
        CoachingUi(headline(r), coachingRows(r, idealBed), toImprove(r, idealBed, lightsOut), wentWell(r, idealBed))

    private const val USUAL_WEEKS = 4
    private const val MIN_USUAL_WEEKS = 2

    /**
     * What the first [days] days of this week usually total, from the same days of the 4 weeks before. Only weeks with
     * every one of those days stored count, and at least 2 such weeks are needed; otherwise null.
     */
    internal fun usualPts(monday: LocalDate, days: Int, stored: Map<LocalDate, Int>): Int? {
        if (days <= 0) return null
        val sums = (1..USUAL_WEEKS).mapNotNull { w ->
            val vals = (0 until days).map { stored[monday.minusWeeks(w.toLong()).plusDays(it.toLong())] }
            if (null in vals) null else vals.filterNotNull().sum()
        }
        return if (sums.size < MIN_USUAL_WEEKS) null else sums.average().roundToInt()
    }

    /**
     * One plain verdict on the points: against the user's usual for the same days, else the pace of their budget through
     * the day, else "Not enough history yet". [spent] is what the first finished days total, comparable with [usual];
     * [pace] is what the budget expects by now, compared with [total]. Never a grade.
     */
    internal fun ptsVerdict(spent: Int, usual: Int?, pace: Int?, total: Int, current: Boolean): String {
        if (usual != null) {
            val diff = spent - usual
            return when {
                abs(diff) <= maxOf(30, usual / 10) -> if (current) "on your usual pace" else "about your usual"
                diff > 0 -> "ahead of your usual by ${pts(diff)} pts"
                else -> "behind your usual by ${pts(-diff)} pts"
            }
        }
        if (pace != null && pace >= 50) {
            val diff = total - pace
            return when {
                abs(diff) <= maxOf(30, pace / 10) -> "on pace"
                diff > 0 -> "ahead of pace by ${pts(diff)} pts"
                else -> "behind pace by ${pts(-diff)} pts"
            }
        }
        return "Not enough history yet"
    }

    /** Lines for the week's sleep: average against need (and last week), then the usual bed as median and spread. */
    private fun sleepSummary(m: DayModel, nights: List<SleepDay>, prev: List<SleepDay>, zone: ZoneId): List<String> {
        if (nights.isEmpty()) return listOf("No sleep recorded")
        val avg = Math.round(nights.map { it.tstMin }.average()).toInt()
        val need = Math.round(m.needH * 60).toInt()
        val first = StringBuilder("Avg sleep ${Format.duration(avg)}")
        if (nights.size >= 3) {
            val gap = avg - need
            first.append(when {
                gap < -10 -> ", ${Format.duration(-gap)} under your need"
                gap > 10 -> ", ${Format.duration(gap)} over your need"
                else -> ", about your need"
            })
            if (prev.size >= 3) first.append(" \u00b7 ${deltaText(avg - Math.round(prev.map { it.tstMin }.average()).toInt())}")
        }
        val beds = nights.mapNotNull { it.main?.startIn(zone) }.map { it.hour * 60.0 + it.minute }
        // 2 nights give no honest "usual": the midpoint of two unlike times is neither of them
        if (beds.size == 2) return listOf(first.toString())
        val t = WeeklyCoach.typical(beds) ?: return listOf(first.toString())
        val bed = if (t.spreadMin != null) "Usually in bed ${typicalText(t.medianMin, t.spreadMin)}, last 7 nights" else "In bed ${clockText(t.medianMin)}"
        return listOf(first.toString(), bed)
    }

    /**
     * Active minutes for the week's [sessions] against the WHO target. Everyday activity counts its time in zone 2+, a
     * session its minutes by effort ([ActivityMinutes.moderateEquivalent]); strength sessions count as muscle days, not
     * minutes, so nothing is counted twice. [daysLeft] includes today and is 0 for a finished week.
     */
    internal fun activityMeter(sessions: List<ActivitySession>, now: Instant, zone: ZoneId, current: Boolean, daysLeft: Int): ActivityMeterUi {
        var minutes = 0
        val strengthDates = mutableSetOf<LocalDate>()
        for (s in sessions) {
            if (s.activity == Activity.MEDITATION) continue
            val min = minutes(s, now)
            when {
                s.isEveryday -> minutes += min
                s.activity == Activity.STRENGTH ->
                    if (min >= ActivityMinutes.MIN_STRENGTH_MIN) strengthDates += s.start.atZone(zone).toLocalDate()
                else -> minutes += ActivityMinutes.moderateEquivalent(min, s.pts)
            }
        }
        val goal = ActivityMinutes.WEEKLY_GOAL
        val left = goal - minutes
        val hint = when {
            minutes >= ActivityMinutes.WEEKLY_UPPER -> "Above the 150\u2013300 range. That is plenty."
            left <= 0 -> "Target reached. Up to ${Format.duration(ActivityMinutes.WEEKLY_UPPER)} adds a little more."
            !current -> "${Format.duration(left)} short of the target."
            else -> {
                val perDay = ActivityMinutes.perDayToGo(minutes, daysLeft)
                if (perDay == null) "${Format.duration(left)} short. The week is nearly done."
                else "${Format.duration(left)} to go, about ${Format.duration(perDay)} a day. Hard effort counts double."
            }
        }
        val sGoal = ActivityMinutes.STRENGTH_DAYS_GOAL
        val sLine = when {
            strengthDates.size >= sGoal -> "Strength: ${strengthDates.size} days. Target met."
            else -> "Strength: ${strengthDates.size} of $sGoal days."
        }
        return ActivityMeterUi(minutes, goal, (minutes.toFloat() / goal).coerceIn(0f, 1f), "${Format.duration(minutes)} of ${Format.duration(goal)}", hint,
            strengthDates.size, sGoal, sLine, "WHO: 150\u2013300 min of moderate activity a week plus 2 days of strength. Effort is estimated from your heart rate.")
    }

    /** The review of the 7 days before today, with one focus for this week. */
    fun coaching(m: DayModel, history: Map<LocalDate, List<ActivitySession>>): CoachingUi {
        val zone = m.snapshot.zone
        val weekEnd = m.snapshot.date.minusDays(1)
        val idealBed = m.idealLightsOut?.atZone(zone)?.toLocalTime()
        val workouts = (0..6).sumOf { history[weekEnd.minusDays(it.toLong())].orEmpty().count(::isWorkout) }
        val r = WeeklyCoach.review(m.sleepDays, m.snapshot.nights, m.needH, idealBed, workouts, weekEnd, zone)
        return coachingUi(r, idealBed, m.lightsOut.atZone(zone).toLocalTime())
    }

    /**
     * The Monday-to-Sunday week holding [weekOf] (defaults to this week; later weeks clamp to it).
     * [history] holds each day's merged Elio and Zepp sessions; today falls back to the model's sessions.
     * [extras] adds what the model lacks for past days: the night into each day, steps and that day's budget.
     * [dailyPts] is the stored points per finished day, the user's own history that the points verdict compares with.
     */
    fun week(
        m: DayModel, history: Map<LocalDate, List<ActivitySession>>, weekOf: LocalDate = m.snapshot.date,
        extras: Map<LocalDate, DayExtras> = emptyMap(), dailyPts: Map<LocalDate, Int> = emptyMap(),
    ): WeekState {
        val zone = m.snapshot.zone
        val now = m.snapshot.now
        val today = m.snapshot.date
        val thisMonday = today.with(DayOfWeek.MONDAY)
        val monday = weekOf.with(DayOfWeek.MONDAY).let { if (it.isAfter(thisMonday)) thisMonday else it }
        val current = monday == thisMonday
        val all = mutableListOf<ActivitySession>()
        val nights = mutableListOf<SleepDay>()
        var budgetTotal: Int? = 0
        val budgets = mutableListOf<Int>()
        val days = (0..6).mapNotNull { i ->
            val d = monday.plusDays(i.toLong())
            val label = d.dayOfWeek.getDisplayName(TextStyle.SHORT, EN)
            val isToday = d == today
            if (d.isAfter(today)) return@mapNotNull null
            val sessions = (if (isToday) history[d] ?: m.sessions else history[d].orEmpty()).sortedBy { it.start }
            all += sessions
            val budget = budget(m, d, extras)
            budgetTotal = if (budget == null) null else budgetTotal?.plus(budget)
            if (budget != null) budgets += budget
            val n = night(m, d, extras)
            if (n != null) nights += n
            val sig = signals(m, d)
            val extra = listOfNotNull(
                steps(m, d, extras)?.takeIf { it > 0 }?.let { "${pts(it)} steps" },
                sig?.hrvMs?.let { "HRV ${Math.round(it)} ms${hrvNote(m, it)}" },
                sig?.rhrBpm?.let { "RHR ${Math.round(it)}" },
            ).joinToString(" · ").ifEmpty { null }
            WeekDayUi(
                label, d, sessions.map { row(it, m.snapshot.zoneOn(d)) }, if (isToday) Format.time(m.lightsOut, zone) else null, isToday,
                sessions.sumOf { it.pts }, budget, segments(sessions, budget), sessions.map { workout(it, now) },
                n?.let { sleepLine(it, zone) }, extra,
            )
        }
        val title = when (monday) {
            thisMonday -> "This week"
            thisMonday.minusWeeks(1) -> "Last week"
            else -> "Week of ${short(monday)}"
        }
        val total = all.sumOf { it.pts }
        val soFar = if (current) " so far" else ""
        val done = if (current) days.indexOfFirst { it.date == today }.coerceAtLeast(0) else 7
        val comparable = if (current) days.take(done).sumOf { it.spentPts } else total
        val minuteOfDay = now.atZone(zone).let { it.hour * 60 + it.minute }
        val pace = if (current && budgets.isNotEmpty()) (budgets.average() * (done + minuteOfDay / 1440.0)).roundToInt() else null
        val verdict = ptsVerdict(comparable, usualPts(monday, done, dailyPts), pace, total, current)
        val line = (budgetTotal?.takeIf { it > 0 }?.let { "${pts(total)} of ${pts(it)} pts$soFar" } ?: "${pts(total)} pts spent$soFar") +
            " \u00b7 $verdict"
        val workouts = all.filter(::isWorkout)
        val active = Format.duration(workouts.sumOf { minutes(it, now) })
        val workoutLine = when (workouts.size) {
            0 -> if (current) "No workouts yet" else "No workouts"
            1 -> "1 workout · $active active"
            else -> "${workouts.size} workouts · $active active"
        }
        val prevNights = (1L..7L).mapNotNull { i -> m.sleepDays.firstOrNull { it.date == monday.minusDays(i) && it.tstMin > 0 } }
        val sleepSummary = sleepSummary(m, nights, prevNights, zone)
        // the days after today carry no data, so they fold into one row: the usual budget and tonight's bedtime
        val usual = if (budgets.isEmpty()) m.budgetPts else budgets.average().roundToInt()
        val upcoming = if (!current || done >= 6) null else {
            val first = today.plusDays(1).dayOfWeek.getDisplayName(TextStyle.SHORT, EN)
            val last = monday.plusDays(6).dayOfWeek.getDisplayName(TextStyle.SHORT, EN)
            UpcomingUi(if (first == last) "$last open" else "$first\u2013$last open",
                "usual budget ${pts(usual)} pts \u00b7 bed by ${Format.time(m.lightsOut, zone)}")
        }
        val daysLeft = if (current) 7 - done else 0
        val meter = activityMeter(all, now, zone, current, daysLeft)
        val coach = if (current) coaching(m, history) else null
        val lastShown = days.lastOrNull()?.date ?: today
        return WeekState(title, line, days, range(monday), monday, hasNext = !current, summary = listOf(workoutLine) + sleepSummary,
            coaching = coach, upcoming = upcoming, activity = meter,
            sleepCard = sleepCard(m, lastShown, extras, current, zone),
            verdict = coach?.let { WeekVerdictUi(it.title, line) },
            forecast = if (current) forecast(m, monday, today, usual) else emptyMap(),
            ask = if (current) strengthAsk(meter, monday, today) else null)
    }

    /** The last 7 nights up to [last] against the need, with tonight's bed and the usual bed when the week is current. */
    internal fun sleepCard(m: DayModel, last: LocalDate, extras: Map<LocalDate, DayExtras>, current: Boolean, zone: ZoneId): WeekSleepUi? {
        val bars = (6L downTo 0L).mapNotNull { i ->
            val d = last.minusDays(i)
            night(m, d, extras)?.let { NightUi(d.dayOfWeek.getDisplayName(TextStyle.SHORT, EN), Format.duration(it.tstMin), it.tstMin, d == m.snapshot.date) }
        }
        if (bars.isEmpty()) return null
        val avg = Math.round(bars.map { it.minutes }.average()).toInt()
        val need = Math.round(m.needH * 60).toInt()
        val gap = avg - need
        val sub = when {
            bars.size < 3 -> "${nights(bars.size)} recorded"
            gap < -10 -> "${Format.duration(-gap)} under your need, last 7 nights"
            gap > 10 -> "${Format.duration(gap)} over your need, last 7 nights"
            else -> "About your need, last 7 nights"
        }
        val beds = (6L downTo 0L).mapNotNull { i ->
            night(m, last.minusDays(i), extras)?.main?.startIn(zone)?.let { it.hour * 60.0 + it.minute }
        }
        val typical = if (beds.size >= 3) WeeklyCoach.typical(beds) else null
        val bed = Format.time(m.lightsOut, zone)
        val ideal = m.idealLightsOut?.let { Format.time(it, zone) }
        return WeekSleepUi(
            "Sleep averaged ${Format.duration(avg)}", sub, bars, need, Format.duration(need),
            bedTitle = if (current) "Bed by $bed tonight" else null,
            bedSub = if (current && ideal != null && ideal != bed) "Your target is $ideal. Elio eases bedtime toward it." else null,
            usualLine = typical?.takeIf { it.spreadMin != null }?.let { "Usual in bed ${typicalText(it.medianMin, it.spreadMin)}, last 7 nights" },
        )
    }

    /** What the week line draws: [vals] per date, [isForecast] only for days after [today], [maxV] the Y axis top. */
    internal data class WeekPlot(val vals: List<Int>, val isForecast: List<Boolean>, val maxV: Float)

    /** Today and past days plot the measured [spent] points; [forecast] applies only after [today]. Axis tops out at max(450, 1.1 x highest). */
    internal fun plot(dates: List<LocalDate>, spent: Map<LocalDate, Int>, forecast: Map<LocalDate, Int>, today: LocalDate?): WeekPlot {
        val fc = dates.map { d -> forecast.containsKey(d) && (today == null || d.isAfter(today)) }
        val vals = dates.mapIndexed { i, d -> if (fc[i]) forecast.getValue(d) else spent[d] ?: 0 }
        return WeekPlot(vals, fc, maxOf(450f, 1.1f * (vals.maxOrNull() ?: 0)))
    }

    /** Points forecast for today (the day's budget) and each later day (the usual budget); null days stay out. */
    internal fun forecast(m: DayModel, monday: LocalDate, today: LocalDate, usual: Int): Map<LocalDate, Int> =
        (0..6).map { monday.plusDays(it.toLong()) }.filter { !it.isBefore(today) }
            .associateWith {
                when (it) {
                    today -> m.budgetPts
                    // going over today already lowers tomorrow
                    today.plusDays(1) -> LoadEngine.eased(usual, m.spentPts, m.budgetPts)
                    else -> usual
                }
            }

    /** The one ask on the week line: strength on the last day of the week when fewer than the goal's days are done. */
    internal fun strengthAsk(meter: ActivityMeterUi, monday: LocalDate, today: LocalDate): WeekAskUi? {
        val last = monday.plusDays(6)
        if (!last.isAfter(today) || meter.strengthDays >= meter.strengthGoal) return null
        return WeekAskUi("Strength fits ${last.dayOfWeek.getDisplayName(TextStyle.FULL, EN)}", "${meter.strengthDays} of ${meter.strengthGoal} days this week")
    }

    /**
     * [sleep] is the night into [date] (defaults to the model's 60 nights); [steps] and [budgetPts] are that day's,
     * today's coming from the model.
     */
    fun day(
        m: DayModel, date: LocalDate, sessions: List<ActivitySession>,
        sleep: SleepDay? = m.sleepDays.firstOrNull { it.date == date },
        steps: Int? = null,
        budgetPts: Int? = if (date == m.snapshot.date) m.budgetPts else null,
        /** Points spent on the other days of the week strip; a day missing from it shows an empty tile. */
        stripPts: Map<LocalDate, Int> = emptyMap(),
    ): DayDetailState {
        // a past day reads on the clock it was lived on, so a flight since then does not move its workouts and bed
        val zone = m.snapshot.zoneOn(date)
        val isToday = date == m.snapshot.date
        val sorted = sessions.sortedBy { it.start }
        val spent = sorted.sumOf { it.pts }
        val night = sleep?.takeIf { it.tstMin > 0 }
        val ptsLine = if (budgetPts != null) "${pts(spent)} pts spent of ${budgetPts?.let(::pts)} budget" else "${pts(spent)} pts spent"
        val sig = signals(m, date)
        val stats = listOfNotNull(
            (steps ?: if (isToday) m.snapshot.stepsToday else null)?.let { "Steps" to pts(it) },
            sig?.hrvMs?.let { "HRV" to "${Math.round(it)} ms${hrvNote(m, it)}" },
            sig?.rhrBpm?.let { "Resting heart" to "${Math.round(it)} bpm" },
            if (isToday) "Bed by" to Format.time(m.lightsOut, zone) else null,
        )
        val now = m.snapshot.now
        val need = Math.round(m.needH * 60).toInt()
        val short = night?.let { need - it.tstMin }?.takeIf { it >= SHORT_NIGHT_MIN }
        val bedAt = if (isToday) m.lightsOut else m.sleepDays.firstOrNull { it.date == date.plusDays(1) }?.main?.start
        val big = sorted.indices.maxByOrNull { minutes(sorted[it], now) }?.takeIf { sorted.size > 1 && minutes(sorted[it], now) > 0 }
        val line = DayLine(
            marks = sorted.map { DayMark(axisHour(it.start, zone), minutes(it, now), it.activity) },
            bedHour = bedAt?.let { axisHour(it, zone) },
            bedLabel = bedAt?.let { (if (isToday) "Bed by " else "Bed ") + Format.time(it, zone) },
            bigIndex = big ?: -1, bigLabel = big?.let { "Longest ${Format.activityName(sorted[it].activity).lowercase()}" },
        )
        val hidden = sorted.drop(3)
        val more = hidden.takeIf { it.isNotEmpty() }?.let {
            val noun = if (it.all { s -> s.activity == Activity.WALK }) (if (it.size == 1) "walk" else "walks") else (if (it.size == 1) "session" else "sessions")
            "${it.size} more $noun \u00b7 ${Format.duration(it.sumOf { s -> minutes(s, now) })}"
        }
        return DayDetailState(
            dateTitle(date), sorted.map { row(it, zone) }, night?.let { sleepLine(it, zone) } ?: "No sleep recorded", ptsLine,
            spent, budgetPts, segments(sorted, budgetPts),
            "Night into ${date.dayOfWeek.getDisplayName(TextStyle.FULL, EN)}",
            night?.let { Format.duration(it.tstMin) }, night?.main?.let { Format.time(it.start, zone) },
            night?.main?.let { Format.time(it.end, zone) }, stats,
            line = line, headline = dayHeadline(spent, budgetPts, night != null, short != null),
            sub = dayNote(night != null, short), moreLine = more,
            nightSub = night?.main?.let { "Up ${Format.time(it.end, zone)}" + (short?.let { s -> " \u00b7 ${Format.duration(s)} short" } ?: "") },
            tone = when {
                budgetPts != null && spent >= budgetPts -> DayTone.AMBER
                short != null -> DayTone.SLEEP
                else -> DayTone.OK
            },
            eyebrow = listOfNotNull("${date.dayOfWeek.getDisplayName(TextStyle.SHORT, EN)} ${short(date)}", "${pts(spent)} pts",
                night?.let { "${Format.duration(it.tstMin)} asleep" }).joinToString(" \u00b7 "),
            strip = strip(date, m.snapshot.date, budgetPts ?: m.budgetPts, stripPts + (date to spent)),
            blocks = blocks(m, date, sorted, night, bedAt, need, zone),
            readingDefault = readingDefault(sorted, zone, now),
            pointsNote = budgetPts?.let { b ->
                if (spent > b) "${pts(spent - b)} over budget" + if (short != null) ", on a short night. Elio would have said keep it easy." else "."
                else "${pts(b - spent)} left at bedtime."
            }.orEmpty(),
            nightShortMin = night?.let { (need - it.tstMin).coerceAtLeast(0) } ?: 0, needMin = need, asleepMin = night?.tstMin,
            metrics = listOfNotNull(
                (steps ?: if (isToday) m.snapshot.stepsToday else null)?.let { "Steps" to pts(it) },
                sig?.hrvMs?.let { v -> "HRV" to "${Math.round(v)} ms" + (HrvRange.band(v, m.recovery.hrvRange)?.let { " \u00b7 ${it.phrase}" }.orEmpty()) },
                sig?.rhrBpm?.let { "Resting heart" to "${Math.round(it)} bpm" },
            ),
        )
    }

    /** Tue–Sun of [date]'s week, then today (unless it is already one of them). */
    private fun strip(date: LocalDate, today: LocalDate, budget: Int, pts: Map<LocalDate, Int>): List<DayTileUi> {
        val monday = date.minusDays((date.dayOfWeek.value - 1).toLong())
        val days = (1..6).map { monday.plusDays(it.toLong()) }.let { if (today in it) it else it + today }
        return days.map { d ->
            val p = pts[d] ?: 0
            DayTileUi(d, d.dayOfWeek.getDisplayName(TextStyle.SHORT, EN), d.dayOfMonth.toString(),
                if (budget > 0) (p.toFloat() / budget).coerceIn(0f, 1f) else 0f, budget > 0 && p > budget, d == today,
                selected = d == date)
        }
    }

    private fun readingDefault(sorted: List<ActivitySession>, zone: ZoneId, now: Instant): String {
        val real = sorted.filter { !it.isEveryday }
        val longest = real.takeIf { it.size > 1 }?.maxByOrNull { minutes(it, now) } ?: real.firstOrNull()
            ?: return "No sessions."
        val what = Format.activityName(longest.activity).lowercase()
        val lead = if (real.size > 1) "Longest: $what, ${Format.duration(minutes(longest, now))} at ${Format.time(longest.start, zone)}"
        else "One session: $what, ${Format.duration(minutes(longest, now))}"
        return "$lead. Taller blocks were harder going."
    }

    /** Hours from the midnight that starts [date] to [at]; the line runs 0–28 so the next night's bed shows at the right. */
    private fun hoursFrom(date: LocalDate, at: Instant, zone: ZoneId): Float =
        Duration.between(date.atStartOfDay(zone).toInstant(), at).toMinutes() / 60f

    private fun blocks(m: DayModel, date: LocalDate, sorted: List<ActivitySession>, night: SleepDay?, bedAt: Instant?, need: Int, zone: ZoneId): List<DayBlockUi> {
        val now = m.snapshot.now
        val out = mutableListOf<DayBlockUi>()
        night?.main?.let { r ->
            val gap = (need - night.tstMin).coerceAtLeast(0)
            out += DayBlockUi(DayBlockKind.NIGHT, hoursFrom(date, r.start, zone).coerceAtLeast(0f), hoursFrom(date, r.end, zone).coerceIn(0f, 28f), 0f, null, null, null,
                "Night into ${date.dayOfWeek.getDisplayName(TextStyle.FULL, EN)} \u00b7 in bed ${Format.time(r.start, zone)}, up ${Format.time(r.end, zone)} \u00b7 " +
                    Format.duration(night.tstMin) + " asleep" + (if (gap >= 5) ", ${Format.duration(gap)} short." else "."))
        }
        val real = sorted.filter { !it.isEveryday }
        val longest = real.takeIf { it.size > 1 }?.maxByOrNull { minutes(it, now) }
        real.forEach { s ->
            val min = minutes(s, now)
            val ppm = if (min > 0) s.pts.toFloat() / min else 0f
            val start = hoursFrom(date, s.start, zone)
            out += DayBlockUi(DayBlockKind.SESSION, start, (start + min / 60f).coerceAtMost(28f), ppm, s.activity, s.id,
                if (s === longest) "Longest ${Format.activityName(s.activity).lowercase()}" else null,
                "${Format.time(s.start, zone)} \u00b7 ${Format.activityName(s.activity)} \u00b7 ${Format.duration(min)} \u00b7 ${pts(s.pts)} pts" +
                    when { ppm >= 7f -> ". Hard going for most of it."; ppm >= 5f -> ". A solid effort."; else -> ". Easy." })
        }
        bedAt?.let { b ->
            val h = hoursFrom(date, b, zone).coerceIn(0f, 28f)
            val tgt = (hoursOfDay(m.lightsOut, m.snapshot.zone))
            val rel = (if (h >= 24f) h - 24f else h) - tgt
            val delta = if (rel < -12f) rel + 24f else if (rel > 12f) rel - 24f else rel
            val time = Format.time(b, zone)
            out += DayBlockUi(DayBlockKind.BED, h, 28f, 0f, null, null, "Bed $time",
                "Bed $time" + when { delta > 0.75f -> ", well after your ${Format.time(m.lightsOut, m.snapshot.zone)} bedtime."; delta <= 0.25f -> ", on time."; else -> ", a little late." })
        }
        return out
    }

    private fun hoursOfDay(at: Instant, zone: ZoneId): Float = at.atZone(zone).let { it.hour + it.minute / 60f }

    /** Hours on the Day scene's 08:00 to 04:00 axis: after midnight and before 08:00 counts past 24. */
    private fun axisHour(at: Instant, zone: ZoneId): Float {
        val t = at.atZone(zone)
        val h = t.hour + t.minute / 60f
        return if (h < 8f) h + 24f else h
    }

    /** A night counts as short from half an hour under the need: less than that is ordinary night-to-night noise, not a cause for the day. */
    internal const val SHORT_NIGHT_MIN = 30

    internal fun dayHeadline(spent: Int, budget: Int?, hasNight: Boolean, shortNight: Boolean): String? {
        if (spent == 0 && !hasNight) return null
        val share = if (budget != null && budget > 0) spent.toDouble() / budget else null
        val first = when {
            share == null -> "A day of ${pts(spent)} pts"
            share >= 1.0 -> "A big day"
            share >= 0.5 -> "A steady day"
            else -> "A quiet day"
        }
        return when {
            share != null && share < 0.5 && !shortNight -> "$first. Room to spare."
            shortNight -> "$first, after a short night."
            else -> "$first."
        }
    }

    internal fun dayNote(hasNight: Boolean, short: Int?): String? = when {
        !hasNight -> null
        short != null -> "The night before ran ${Format.duration(short)} under your need."
        else -> "After a night close to your need."
    }

    /** [steps] is what the phone or watch has counted since the session began, when it has said. */
    fun live(m: DayModel, l: LiveSnapshot, steps: Int? = null): LiveSessionState {
        val zone = l.bpm?.let { LoadEngine.zone(it, m.hr) }
        // a strap that was never worn (a watch-only session) is not a lost one: nothing to reconnect
        val strapSeen = l.strapSeen || l.strapConnected
        val mode = when {
            l.paused -> LiveMode.PAUSED
            !l.strapConnected && strapSeen -> LiveMode.STRAP_LOST
            else -> LiveMode.LIVE
        }
        // What was left when this session began, held fixed while it runs: the model's points left do not move until it ends.
        val inModel = m.sessions.firstOrNull { it.id == l.session.id }?.pts ?: 0
        val total = m.plan.leftPts + inModel
        val easeOff = (total * 0.85).toInt()
        val guidance = when {
            mode == LiveMode.PAUSED -> "Points stop until you resume. ${pts((easeOff - l.spentPts).coerceAtLeast(0))} pts left before you should ease off."
            mode == LiveMode.STRAP_LOST -> "Strap lost. Points are estimated."
            !strapSeen -> "No strap. Points are estimated."
            zone == null -> "Waiting for your heart rate."
            zone <= 2 -> "Easy. Lift it if you like."
            zone <= 4 -> "Hard but fine. Keep it here."
            else -> "Very hard. Ease off soon."
        }
        val name = Format.activityName(l.session.activity)
        val tips = buildList {
            if (l.session.activity == Activity.TABLE_TENNIS || l.session.activity == Activity.BADMINTON) add("Drink between games")
            if (strapSeen) add(if (l.strapConnected) "Strap is broadcasting" else "Strap not found")
        }
        // the pace only means something while the strap is feeding it
        val easeOffMin = if (mode == LiveMode.LIVE && l.strapConnected)
            Ribbon.minutesToEaseOff(l.runs, l.spentPts, easeOff, l.elapsedSec.toDouble()) else null
        return LiveSessionState(l.session.activity, name, mode, l.elapsedSec,
            l.spentPts, easeOff, (total - l.spentPts).coerceAtLeast(0), l.bpm, zone, liveGuidance(guidance, zone, easeOffMin, l.spentPts >= easeOff, l.spentPts - total), tips, steps,
            zonesPending = !strapSeen && l.zoneSeconds.none { it > 0 },
            ribbon = Ribbon.slices(l.runs, l.spentPts, total), easeOffMin = easeOffMin, planPts = total,
            zoneBpm = Ribbon.zoneRanges(m.hr),
            zoneBounds = Ribbon.zoneRanges(m.hr)?.take(4)?.map { it.last } ?: emptyList(), tip = tips.firstOrNull() ?: "", targetZones = targetZones(l.session.activity))
    }

    /** Past the ease off line, or close to it, says so; otherwise the zone's own line stands. */
    internal fun liveGuidance(base: String, zone: Int?, easeOffMin: Int?, past: Boolean, overPlan: Int = 0): String = when {
        zone == null -> base
        overPlan > 0 -> "Ease off now. ${pts(overPlan)} pts past the plan for this session."
        past -> "Ease off now. You've reached today's line."
        easeOffMin != null && easeOffMin <= 3 -> "Ease off soon. About $easeOffMin min at this pace."
        else -> base
    }

    /** [hr] is any HR around the session; only samples inside it count toward the peak and average. */
    fun after(m: DayModel, s: ActivitySession, zoneSeconds: List<Int>, hr: List<HrSample> = emptyList(), steps: Int? = null): AfterState {
        val zone = m.snapshot.zones.zoneAt(s.start, m.snapshot.zone)
        val mins = zoneSeconds.map { it / 60 }
        val end = s.end ?: m.snapshot.now
        val samples = hr.filter { !it.at.isBefore(s.start) && !it.at.isAfter(end) }
        val inWin = samples.map { it.bpm }
        val min = Duration.between(s.start, end).toMinutes().toInt().coerceAtLeast(0)
        val lead = if (s.isEveryday) SessionLines.everyday(s) else Format.duration(min)
        val avg = if (inWin.isEmpty()) null else Math.round(inWin.average()).toInt()
        val trace = if (s.isEveryday) emptyList() else Ribbon.trace(samples, s.start, end)
        val cost = cost(m, s, end, zoneSeconds, samples)
        val summary = if (avg == null) "$lead · no heart rate recorded" else "$lead · avg $avg bpm"
        val title = if (s.isEveryday) Format.activityName(s.activity) else "${Format.activityName(s.activity)} done"
        return AfterState(s.activity, title, s.pts, leftLine(m.plan.leftPts, m.spentPts - m.budgetPts), mins,
            inWin.maxOrNull(), summary, outlook(m, end, mins),
            canChangeActivity = SessionLines.canRelabel(s), sourceLine = sourceLine(s),
            durationMin = if (s.isEveryday) (s.activeSec ?: 0) / 60 else min, avgBpm = avg,
            durationLabel = if (s.isEveryday) "Zone 2+" else "Duration", steps = steps,
            scene = afterScene(m, s, end),
            zoneSecs = zoneSeconds, trace = trace,
            durationSec = Duration.between(s.start, end).seconds.toInt().coerceAtLeast(0),
            startLabel = Format.time(s.start, zone), endLabel = Format.time(end, zone),
            zoneBpm = Ribbon.zoneRanges(m.hr), cost = cost,
            traceBpm = trace.map { it.bpm }, gapLabel = gapLabel(trace),
            zoneRanges = zoneRangeLabels(Ribbon.zoneRanges(m.hr)),
            earlierPts = cost?.earlierPts, budgetPts = cost?.let { m.budgetPts },
            meaning = meaning(outlook(m, end, mins)),
            outcome = afterOutcome(inWin.isNotEmpty(), s.pts, if (cost == null) null else m.plan.leftPts + (m.sessions.firstOrNull { it.id == s.id }?.pts ?: 0)))
    }

    /** "Strap gap \u00b7 40 s" (a minute or more: "2 min") for the first stretch of the trace with no reading inside it; null when it has none. */
    internal fun gapLabel(trace: List<TracePoint>): String? {
        if (trace.size < 3) return null
        val step = trace[1].sec - trace[0].sec
        val first = trace.indexOfFirst { it.bpm == null }.takeIf { it > 0 } ?: return null
        var last = first
        while (last + 1 < trace.size && trace[last + 1].bpm == null) last++
        if (last == trace.size - 1) return null
        val sec = (last - first + 1) * step
        return "Strap gap \u00b7 " + if (sec < 60) "$sec s" else "${Math.round(sec / 60.0)} min"
    }

    /** The zones an activity aims for, from the design's activity table; null for the rest. */
    internal fun targetZones(a: Activity): IntRange? = when (a) {
        Activity.TABLE_TENNIS -> 2..4
        Activity.RUN -> 2..2
        Activity.WALK -> 1..2
        else -> null
    }

    /** Zone 1..5 bpm labels: "under 110", "110 to 125", "170+". */
    internal fun zoneRangeLabels(r: List<IntRange>?): List<String> = r?.mapIndexed { i, z ->
        when (i) { 0 -> "under ${z.last + 1}"; r.size - 1 -> "${z.first}+"; else -> "${z.first} to ${z.last}" }
    } ?: emptyList()

    /** The outlook as rows: a note about the effort (heart), the night (moon) and tomorrow (sun), the last two always last. */
    internal fun meaning(outlook: List<String>): List<MeaningRowUi> = outlook.mapIndexed { i, text ->
        when (i) {
            outlook.size - 1 -> MeaningRowUi("Tomorrow", text, MeaningIcon.SUN)
            outlook.size - 2 -> MeaningRowUi("Tonight", text, MeaningIcon.MOON)
            else -> MeaningRowUi("Tonight", text, MeaningIcon.HEART)
        }
    }

    /** No heart rate: NO_HR. Past the plan: OVER_PLAN. Under 60% of it: EASY. Else ON_PLAN (also when the plan is unknown). */
    internal fun afterOutcome(hasHr: Boolean, pts: Int, planPts: Int?): AfterOutcome = when {
        !hasHr -> AfterOutcome.NO_HR
        planPts == null || planPts <= 0 -> AfterOutcome.ON_PLAN
        pts > planPts -> AfterOutcome.OVER_PLAN
        pts < planPts * 0.6 -> AfterOutcome.EASY
        else -> AfterOutcome.ON_PLAN
    }

    /** The line under the after title. The plan floors what's left at 0, so past the budget it says by how much, as the cost card does. */
    internal fun leftLine(leftPts: Int, overPts: Int): String = if (overPts > 0) "${pts(overPts)} past today" else "${pts(leftPts)} left today"

    /** Today's budget around [s]: what came before it, its own pts by zone, and one line on what it means. Null on other days. */
    internal fun cost(m: DayModel, s: ActivitySession, end: Instant, zoneSeconds: List<Int>, samples: List<HrSample>): SessionCost? {
        if (s.start.atZone(m.snapshot.zone).toLocalDate() != m.snapshot.date) return null
        val counted = m.sessions.firstOrNull { it.id == s.id }?.pts ?: 0
        val earlier = (m.spentPts - counted).coerceAtLeast(0)
        val runs = Ribbon.runsFrom(samples, m.hr, s.start, end)
        // no heart rate for some of it: that share is drawn as zone 0, the estimate
        val slices = if (runs.isEmpty()) listOf(RibbonSlice(0, s.pts.toFloat())).filter { it.pts > 0f }
        else Ribbon.slices(runs, s.pts, m.budgetPts)
        val sec = Duration.between(s.start, end).seconds.toInt()
        return SessionCost(m.budgetPts, earlier, slices, costLine(sec, s.pts, earlier, m.budgetPts, zoneSeconds))
    }

    /** One sentence on [pts] spent in [sec]: it claims only what the heart rate shows, and says when it shows little. */
    internal fun costLine(sec: Int, pts: Int, earlier: Int, day: Int, zoneSeconds: List<Int>): String {
        val left = day - earlier - pts
        val zoned = zoneSeconds.sum()
        val hard = zoneSeconds.drop(2).sum()
        val tail = if (left > 0) " ${pts(left)} pts left today." else ""
        return when {
            sec < 60 -> "Too short to say much. Almost nothing counted."
            left < 0 -> "That went ${pts(-left)} pts past today's budget. Keep the evening easy and sleep on time."
            left == 0 -> "That used the rest of today. Keep the evening easy."
            zoned < sec / 2 -> "Heart rate missed most of it, so these points are estimated from time.$tail"
            hard >= 600 -> "${hard / 60} min in zones 3\u20135 counts as a real effort.$tail"
            else -> {
                val main = zoneSeconds.indices.maxBy { zoneSeconds[it] } + 1
                (if (main <= 2) "Mostly zone $main, an easy load." else "Mostly zone $main.") + tail
            }
        }
    }

    /** The session on the 18:00 to 23:00 evening line; null when it starts before 18:00 or ends after 23:00. */
    internal fun afterScene(m: DayModel, s: ActivitySession, end: Instant): AfterScene? {
        if (s.isEveryday) return null
        val zone = m.snapshot.zone
        fun h(i: Instant) = i.atZone(zone).let { it.hour + it.minute / 60f }
        val start = h(s.start)
        val stop = h(end)
        val now = h(m.snapshot.now)
        if (start < 18f || stop > 23f || stop < start || s.start.atZone(zone).toLocalDate() != m.snapshot.date) return null
        return AfterScene(start, stop, now.coerceIn(stop, 23f), "Bed by ${Format.time(m.lightsOut, zone)} \u2192", Format.time(m.snapshot.now, zone))
    }

    /**
     * What a session means for tonight and tomorrow, as short lines: a late-effort or caffeine note when it ended near
     * bed, the sleep to aim for with the bedtime, and how to treat tomorrow. [zoneMin] is minutes per zone.
     */
    internal fun outlook(m: DayModel, end: Instant, zoneMin: List<Int>): List<String> {
        val zone = m.snapshot.zone
        val hard = zoneMin.drop(2).sum()
        val toBed = Duration.between(end, m.lightsOut)
        val late = !toBed.isNegative && toBed < Duration.ofHours(3)
        val lines = mutableListOf<String>()
        when {
            late && hard >= 10 -> lines += "A hard effort this close to bed can keep your heart rate up. Cool down, and skip caffeine now."
            late -> lines += "You finished close to bed, but it was easy, so your sleep should be fine."
            m.lastCall != null && end.isBefore(m.lastCall) -> lines += "Caffeine is still fine until ${Format.time(m.lastCall, zone)}."
        }
        val need = Format.duration((m.needH * 60).roundToInt())
        val debt = if (m.debtH >= 0.5) " You owe ${Format.duration((m.debtH * 60).roundToInt())}, so keep it." else ""
        lines += "Bed by ${Format.time(m.lightsOut, zone)} for $need of sleep.$debt"
        lines += if (m.recovery.level != Level.NORMAL) "Recovery is low, so keep tomorrow easy."
        else if (m.spentPts >= m.budgetPts || hard >= 30) "You did a lot today, so keep tomorrow easy."
        else "Tomorrow is open."
        return lines
    }

    /**
     * Where a session came from: for another app's session its name ("From Samsung Health"), plus, when Elio maps
     * its raw type to OTHER, what it wrote so the user can report it. Zepp's own only show that diagnosis.
     */
    internal fun sourceLine(s: ActivitySession): String? {
        if (s.isEveryday) return "From all-day heart rate, outside workouts"
        if (s.source == Source.ELIO) return null
        val app = "From ${HcMappers.appName(HcMappers.originOf(s))}"
        val t = s.hcType
        if (t == null || HcMappers.activityOf(t) != Activity.OTHER) return app.takeIf { s.source == Source.OTHER }
        val type = HcMappers.exerciseTypeName(t)?.let { "type $t ($it)" } ?: "type $t"
        val title = s.hcTitle?.takeIf { it.isNotBlank() }?.let { "title \u201c$it\u201d" } ?: "no title"
        return "$app · Health Connect $type · $title"
    }

    /** [ended] is a sit stopped before its time: finished, with [remainingSec] kept so the screen shows what was sat. */
    fun meditation(totalSec: Int, remainingSec: Int, hrStart: Int?, hrNow: Int?, ended: Boolean = false,
        hrBars: List<Int> = emptyList(), restingBpm: Int? = null): MeditationState {
        val mode = when {
            remainingSec <= 0 || ended -> MeditationMode.FINISHED
            remainingSec >= totalSec -> MeditationMode.READY
            else -> MeditationMode.RUNNING
        }
        val line = when (mode) {
            MeditationMode.READY -> "Sit still. Let your heart rate settle."
            MeditationMode.RUNNING -> "Breathe slowly. Nothing to do."
            MeditationMode.FINISHED ->
                if (hrStart != null && hrNow != null && hrNow < hrStart) "Heart rate down from $hrStart to $hrNow." else "Done. Nicely settled."
        }
        return MeditationState(mode, totalSec, remainingSec.coerceAtLeast(0), hrStart, hrNow, line, hrBars, restingBpm)
    }

    /** One bar per [BAR_SEC] of the sit so far: the average bpm of [hr] in that slice; a slice with no reading holds the last one. Empty with no reading. */
    internal const val BAR_SEC = 20
    internal fun meditationBars(hr: List<HrSample>, start: Instant, elapsedSec: Int): List<Int> {
        val inWin = hr.filter { !it.at.isBefore(start) }.sortedBy { it.at }
        if (inWin.isEmpty()) return emptyList()
        var last: Int? = null
        val bars = (0 until elapsedSec / BAR_SEC).map { i ->
            val from = start.plusSeconds((i * BAR_SEC).toLong()); val to = from.plusSeconds(BAR_SEC.toLong())
            val here = inWin.filter { !it.at.isBefore(from) && it.at.isBefore(to) }.map { it.bpm }
            if (here.isNotEmpty()) last = Math.round(here.average()).toInt()
            last
        }
        val first = bars.firstOrNull { it != null } ?: return emptyList()
        return bars.map { it ?: first }
    }

    /** How the threshold choices read in Settings: 30 mg sensitive, 40 usual, 50 relaxed. */
    fun sensitivityName(mg: Int) = when {
        mg <= 30 -> "Sensitive"
        mg >= 50 -> "Relaxed"
        else -> "Usual"
    }

    /** The nudges the Settings list can switch, one per row there. */
    private val SWITCHABLE_NUDGES = listOf("LAST_CALL", "PEAK", "STILL_UP", "LAST_NIGHT_IN", "MORNING_LIGHT", "HYDRATE", "WEEKLY")

    internal fun nudgesLine(p: Profile): String =
        "${SWITCHABLE_NUDGES.count { it !in p.nudgesOff }} of ${SWITCHABLE_NUDGES.size} on"

    /** The You tab's sleep need value and tile note: "7h 22" and "a night · learned from 14 nights", or "Still learning". */
    internal fun sleepNeedText(needMin: Int?, nights: Int): Pair<String, String> =
        if (needMin == null || nights < DayModel.LEARNED_NIGHTS) "Still learning" to ""
        else Format.duration(needMin) to "a night \u00b7 learned from $nights nights"

    fun settings(p: Profile, m: DayModel?): SettingsState {
        val needMin = m?.let { Math.round(it.needH * 60).toInt() }
        val need = needMin?.let { Format.duration(it) } ?: "Still learning"
        val (needValue, needNote) = sleepNeedText(needMin, m?.nightsAvailable ?: 0)
        val sync = m?.snapshot?.lastSyncAt
        val learned = m?.let { SleepProcessor.wakeTarget(it.sleepDays, it.snapshot.zone, p.defaults.wake) } ?: p.defaults.wake
        val hc = backgroundLine(m?.snapshot?.lastSync)
            ?: if (sync != null) "Synced ${Format.time(sync, m.snapshot.zone)}" else "Not synced yet"
        val half = if (p.caffeineHalfLifeH % 1.0 == 0.0) p.caffeineHalfLifeH.toInt().toString() else p.caffeineHalfLifeH.toString()
        return SettingsState(p, "Needs about $need a night", "${sensitivityName(p.caffeineThresholdMg)} \u00b7 half-life $half h",
            if (p.windDownReminder) "${WindDownCue.lead(p.windDownLeadMin)} min before bed" +
                (WindDownCue.action(p.windDownAction)?.let { " \u00b7 ${it.label}" } ?: "") else "Off", p.theme, hc, "0.1",
            wakeLine = p.targetWake?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "Usual · ${"%02d:%02d".format(learned.hour, learned.minute)}",
            learnedWake = learned,
            waterLine = if (p.waterGoalMl != null) "${Format.ml(p.waterGoalMl)} a day" else "Usual · ${Format.ml(Hydration.defaultGoalMl(p.weightKg))}",
            waterUsualMl = Hydration.defaultGoalMl(p.weightKg),
            nudgesLine = nudgesLine(p),
            tonightBed = m?.let { Format.time(it.lightsOut, it.snapshot.zone) } ?: "",
            bedLine = m?.let { Format.time(it.idealLightsOut ?: it.lightsOut, it.snapshot.zone) } ?: "",
            sleepNeedValue = needValue, sleepNeedNote = needNote)
    }

    private fun permissionLabel(perm: String): String {
        // the optional write of heart rate is the strap's, not a second reading of the same thing
        if (perm.endsWith(".WRITE_HEART_RATE")) return "Strap heart rate"
        // each can be refused on its own, so reading and saving need their own names
        if (perm.endsWith(".WRITE_EXERCISE")) return "Save sessions"
        if (perm.endsWith(".WRITE_NUTRITION")) return "Save coffee"
        if (perm.endsWith(".WRITE_HYDRATION")) return "Save water"
        val k = perm.substringAfterLast('.').removePrefix("READ_").removePrefix("WRITE_")
        return when (k) {
            "HEART_RATE" -> "Heart rate"
            "SLEEP" -> "Sleep"
            "EXERCISE" -> "Exercise"
            "HEART_RATE_VARIABILITY" -> "Heart rate variability"
            "RESTING_HEART_RATE" -> "Resting heart rate"
            "RESPIRATORY_RATE" -> "Breathing rate"
            "OXYGEN_SATURATION" -> "Blood oxygen"
            "VO2_MAX" -> "VO2 max"
            "STEPS" -> "Steps"
            "WEIGHT" -> "Weight"
            "MINDFULNESS" -> "Mindfulness"
            "HEALTH_DATA_HISTORY" -> "Older history"
            "HEALTH_DATA_IN_BACKGROUND" -> "Background reading"
            else -> k.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
    }

    fun healthConnect(available: Boolean, granted: Set<String>, required: Set<String>, lastSync: Instant?,
        optional: Set<String> = emptySet(), background: LastSync? = null): HealthConnectState {
        val rows = (required + optional).sorted().map { HcPermissionUi(permissionLabel(it), it in granted, it !in required) }
        val sync = lastSync?.let { "Synced ${Format.time(it, ZoneId.systemDefault())}" } ?: "Not synced yet"
        return HealthConnectState(available, required.all { it in granted }, rows, sync, backgroundLine(background).orEmpty())
    }

    /** The Settings line for a background sync that was refused or failed; null when the last one went through. */
    internal fun backgroundLine(last: LastSync?): String? = when (last?.result) {
        SyncResult.DENIED -> "Background sync paused"
        SyncResult.FAILED -> "Last background sync didn’t finish"
        else -> null
    }
}
