package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DEFAULT_DRINKS
import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.Drink
import io.github.srejitk.elio.data.Hydration
import io.github.srejitk.elio.data.SyncResult
import io.github.srejitk.elio.data.WindDownCue
import io.github.srejitk.elio.engine.*
import io.github.srejitk.elio.ui.screens.energy.CoffeeForecast
import io.github.srejitk.elio.ui.theme.Format
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Pure mapping from a DayModel to the Today, Energy, Log coffee, Why and Wind-down states. */
object TodayBuilder {
    /** Number of distinct check-ins, folding taps within [DipTuner.MERGE] of the next one into it. */
    fun distinctCheckIns(all: List<EnergyCheckIn>): Int = DipTuner.distinct(all).size

    private const val MINUS = "−"
    private const val DOT = " · "
    private val dateFmt = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.ENGLISH)
    private val PTS_PER_MIN = mapOf(Activity.WALK to 1.0, Activity.RUN to 6.0, Activity.TABLE_TENNIS to 7.5,
        Activity.STRENGTH to 5.0, Activity.MEDITATION to 0.0, Activity.OTHER to 4.0, Activity.BADMINTON to 8.0)

    private fun zone(m: DayModel) = m.snapshot.zone
    private fun hhmm(i: Instant, m: DayModel) = Format.time(i, zone(m))
    private fun hhmm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
    private fun nowLocal(m: DayModel) = m.snapshot.now.atZone(zone(m))

    private fun wakeInstant(m: DayModel): Instant =
        m.wake ?: m.snapshot.date.atTime(m.wakeTarget).atZone(zone(m)).toInstant()

    /** The chart ends at bedtime, or at now once bedtime has passed (the curve's last step, which may reach a little past now). */
    private fun axisEnd(m: DayModel): Instant = maxOf(m.lightsOut, m.snapshot.now, m.curve.lastOrNull()?.at ?: m.lightsOut)

    /** How far before wake the chart may reach back, to show a late-night dose from the evening before. */
    private val LOOK_BACK: Duration = Duration.ofHours(12)

    /** Wake, or the hour of the earliest dose in the [LOOK_BACK] before it, so the chart scrolls back to that dose. */
    private fun axisStart(m: DayModel): Instant {
        val wake = wakeInstant(m)
        val first = m.snapshot.doses.map { it.at }.filter { it < wake && it >= wake.minus(LOOK_BACK) }.minOrNull() ?: return wake
        return first.atZone(zone(m)).truncatedTo(java.time.temporal.ChronoUnit.HOURS).toInstant()
    }

    private fun xOf(m: DayModel, t: Instant): Float {
        val start = axisStart(m).toEpochMilli().toDouble()
        val span = (axisEnd(m).toEpochMilli() - start).coerceAtLeast(1.0)
        return ((t.toEpochMilli() - start) / span).toFloat().coerceIn(0f, 1f)
    }

    private fun windowLabel(k: WindowKind) = when (k) {
        WindowKind.WARMING_UP -> "Warming up"
        WindowKind.SHARP -> "Sharp"
        WindowKind.DIP -> "Dip"
        WindowKind.SECOND_WIND -> "Second wind"
        WindowKind.WIND_DOWN -> "Wind-down"
    }

    private fun startOf(m: DayModel, w: Window): Instant = m.snapshot.date.atTime(w.start).atZone(zone(m)).toInstant()

    /** The latest moment at [t] that is not after bed, so 00:15 before a 00:30 bed is tonight's, not this morning's. */
    private fun beforeBed(m: DayModel, t: LocalTime): Instant {
        val cand = m.lightsOut.atZone(zone(m)).toLocalDate().atTime(t).atZone(zone(m)).toInstant()
        return if (cand.isAfter(m.lightsOut)) cand.minus(Duration.ofDays(1)) else cand
    }
    private fun endOf(m: DayModel, w: Window): Instant {
        val e = m.snapshot.date.atTime(w.end).atZone(zone(m)).toInstant()
        return if (e <= startOf(m, w)) e.plusSeconds(86_400) else e
    }

    private fun activityWord(a: Activity) = when (a) {
        Activity.WALK -> "walking"
        Activity.RUN -> "running"
        Activity.TABLE_TENNIS -> "table tennis"
        Activity.BADMINTON -> "badminton"
        Activity.MEDITATION -> "meditation"
        Activity.STRENGTH -> "strength"
        Activity.OTHER -> "activity"
        Activity.EVERYDAY -> "everyday activity"
    }

    // ---- strip ----

    fun strip(m: DayModel): EnergyStripUi {
        val now = m.snapshot.now
        // one y scale over both lines, so neither clips and the gap between them is the real lift
        val ys = (m.curve + m.curveNoCaffeine).map { it.alertness }
        val lo = ys.minOrNull() ?: 0.0
        val hi = ys.maxOrNull() ?: 1.0
        fun scaled(line: List<CurvePoint>) = line.map { p ->
            val y = if (hi - lo < 1e-9) 0.5f else ((p.alertness - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
            xOf(m, p.at) to y
        }
        val curve = scaled(m.curve)
        val baseline = scaled(m.curveNoCaffeine)
        val wake = wakeInstant(m)
        val windows = m.windows.map { w ->
            var s = startOf(m, w)
            var e = endOf(m, w)
            // a small-hours window (late sleeper's wind-down) belongs to tonight, not this morning
            if (e <= wake && s.plusSeconds(86_400) < m.lightsOut) { s = s.plusSeconds(86_400); e = e.plusSeconds(86_400) }
            WindowUi(w.kind, windowLabel(w.kind), xOf(m, s), xOf(m, e))
        }
        val nowX = if (now >= wake) xOf(m, now) else null
        // the snapshot also holds the last 24 h before midnight (they still count toward caffeine in the body);
        // doses from before the chart's start get no marker, or they would pin to the left edge
        val start = axisStart(m)
        val coffeeXs = m.snapshot.doses.filter { it.at >= start && it.at <= m.lightsOut }.map { xOf(m, it.at) }
        val dip = m.windows.firstOrNull { it.kind == WindowKind.DIP }
        val footer = if (now > m.lightsOut) "Bed by ${hhmm(m.lightsOut, m)} has passed." else listOfNotNull(
            dip?.let { "Dip from ${hhmm(it.start)}." },
            m.lastCall?.let { "Last call ${hhmm(it, m)}." },
            if (m.sleepless) sleeplessFooter(m) else if (m.curvePlanned) "Forecast from a ${hhmm(m.wakeTarget)} wake." else null,
        ).joinToString(" ").ifEmpty { "Energy forecast for today." }
        val startLocal = start.atZone(zone(m)).toLocalTime()
        val spanMin = ((axisEnd(m).toEpochMilli() - start.toEpochMilli()) / 60_000L).toInt().coerceAtLeast(1)
        // the curve runs on past bed once you are still up: mark where bed was so the rest can be drawn muted
        val lateFromX = if (m.curve.any { it.at > m.lightsOut }) xOf(m, m.lightsOut) else null
        return EnergyStripUi(title(m), curve, nowX, windows, coffeeXs, m.lastCall?.let { xOf(m, it) }, xOf(m, m.lightsOut), footer,
            startMin = startLocal.hour * 60 + startLocal.minute, spanMin = spanMin, lateFromX = lateFromX, baseline = baseline)
    }

    /** Least peak lift, in curve units (a day spans about 5), worth a sentence about coffee. */
    private const val MIN_COFFEE_LIFT = 0.05

    /** The lift has "faded" once it is under this share of its peak. */
    private const val FADED_AT = 0.25

    /**
     * One line on what the latest coffee on the chart does, from the gap between the curve and the one without coffee:
     * "Coffee at 14:00 lifts you most around 15:00 and fades by about 17:30." The latest dose is the one described; the
     * lift is the day's whole gap from that dose on, so a cup earlier that is still working counts in it. Empty with no dose
     * on the chart. Times are the curve's steps rounded to 15 minutes; with no fade before the curve ends it stops at the peak.
     */
    fun coffeeLine(m: DayModel): String {
        if (m.curveNoCaffeine.isEmpty()) return ""
        val start = axisStart(m)
        val latest = m.snapshot.doses.filter { it.at >= start && it.at <= m.lightsOut }.maxOfOrNull { it.at } ?: return ""
        val lift = m.curve.zip(m.curveNoCaffeine).filter { (a, _) -> !a.at.isBefore(latest) }.map { (a, b) -> a.at to a.alertness - b.alertness }
        val (peakAt, peak) = lift.maxByOrNull { it.second } ?: return ""
        if (peak < MIN_COFFEE_LIFT) return ""
        val fadeAt = lift.firstOrNull { it.first > peakAt && it.second < FADED_AT * peak }?.first
        val head = "Coffee at ${hhmm(latest, m)} lifts you most around ${hhmm(nearestQuarter(peakAt), m)}"
        return if (fadeAt == null) "$head." else "$head and fades by about ${hhmm(nearestQuarter(fadeAt), m)}."
    }

    private fun nearestQuarter(t: Instant): Instant = Instant.ofEpochSecond(Math.floorDiv(t.epochSecond + 450, 900L) * 900L)

    /** Why the forecast starts from a usual wake: last night has no sleep, or only what the user entered. */
    private fun sleeplessFooter(m: DayModel): String =
        if ((m.missedNight?.tstMin ?: 0) > 0) "Forecast from the sleep you entered." else "No sleep recorded last night."

    private fun title(m: DayModel): String {
        val now = m.snapshot.now
        val sharp = m.windows.firstOrNull { it.kind == WindowKind.SHARP }
        if (sharp != null && now <= endOf(m, sharp)) return "Sharp until ${hhmm(sharp.end)}"
        val next = m.windows.filter { startOf(m, it) > now }.minByOrNull { startOf(m, it) }
            ?: return "Rest well tonight"
        return if (next.kind == WindowKind.WIND_DOWN) "Energy fades from ${hhmm(next.start)}"
        else "${windowLabel(next.kind)} from ${hhmm(next.start)}"
    }

    // ---- today ----

    /** Points left for the hero: the engine floors it at 0, so a day spent past its budget is shown as a negative (the overage). */
    internal fun heroLeft(m: DayModel): Int = if (m.spentPts > m.budgetPts) m.budgetPts - m.spentPts else m.plan.leftPts

    /** The start chips after the plan's own. The original set puts a walk before strength here, unlike in the plan. */
    private fun quickStarts(d: Defaults): List<Activity> = when (d) {
        Defaults.ORIGINAL -> listOf(Activity.TABLE_TENNIS, Activity.RUN, Activity.WALK, Activity.STRENGTH, Activity.BADMINTON)
        Defaults.GENERAL -> d.activities
    } + Activity.MEDITATION

    fun today(m: DayModel, loading: Boolean, session: PlannedSession? = null): TodayState {
        val now = nowLocal(m)
        val mode = when {
            loading -> TodayMode.LOADING
            // a night counted as awake (or as entered hours) is known, not waiting on the watch
            m.lastNight == null && m.missedNight == null && !now.toLocalTime().isBefore(m.snapshot.profile.defaults.nightDue(m.wakeTarget)) -> TodayMode.NOT_SYNCED
            m.nightsAvailable < 7 -> TodayMode.FIRST_WEEK
            else -> TodayMode.NORMAL
        }
        val date = m.snapshot.date.format(dateFmt)
        val dateLine = m.lastNight?.let { "$date${DOT}slept ${Format.duration(it.tstMin)}" }
            ?: m.missedNight?.let { if (it.tstMin > 0) "$date${DOT}slept ${Format.duration(it.tstMin)}" else "$date${DOT}no sleep recorded" }
            ?: date

        val segments = ArrayList<Segment>()
        val rows = ArrayList<SessionRowUi>()
        m.sessions.forEach { s ->
            segments += Segment(s.activity, s.pts, false)
            if (s.isEveryday) { rows += SessionLines.everydayRow(s); return@forEach }
            val end = s.end
            val sub = if (end == null) "${hhmm(s.start, m)}${DOT}in progress" else
                "${hhmm(s.start, m)}$DOT${Format.duration(Duration.between(s.start, end).toMinutes().toInt())}${DOT}done"
            val from = SessionLines.fromApp(s)?.let { "$DOT$it" }.orEmpty()
            rows += SessionRowUi(s.id, s.activity, Format.activityName(s.activity), sub + from, s.pts, end != null)
        }
        val left = m.plan.leftPts.coerceAtLeast(0)
        val strip = if (loading || m.curve.isEmpty()) null else strip(m)
        // no "go play table tennis at 15:45" while a session is already running: the plan mark returns once it ends
        val running = m.sessions.any { it.end == null }
        val askRoom = if (evening(m) || running) null else m.plan.roomFor.firstOrNull()
        val askMark = strip?.let { planMark(m, it, askRoom) }
        // the engine spends 70% of what is left on rooms; the rest is held back as reserve
        val reserve = if (askMark != null) left - floor(left * SPENDABLE).toInt() else 0
        val planned = if (askMark != null && askRoom != null)
            (askRoom.minutes * PTS_PER_MIN.getValue(askRoom.activity)).roundToInt().coerceAtMost(left - reserve) else 0
        if (planned > 0 && askRoom != null) segments += Segment(askRoom.activity, planned, true)
        val free = left - reserve - planned
        if (free > 0) segments += Segment(null, free, true)
        if (reserve > 0) segments += Segment(null, reserve, true)

        val room = m.plan.roomFor.joinToString(" or ") { "${Format.duration(it.minutes)} of ${activityWord(it.activity)}" }
        val evening = !m.snapshot.now.isBefore(m.lightsOut.minus(Duration.ofHours(2)))
        val ideal = m.idealLightsOut
        val stepping = ideal != null && m.lightsOut > ideal.plus(Duration.ofMinutes(10))
        val roomFor = when {
            !m.snapshot.now.isBefore(m.lightsOut) -> "Bedtime was ${hhmm(m.lightsOut, m)}"
            evening && stepping && ideal != null -> "Bed by ${hhmm(m.lightsOut, m)} tonight${DOT}aiming for ${hhmm(ideal, m)}"
            evening -> "Bed by ${hhmm(m.lightsOut, m)} tonight"
            room.isEmpty() -> "Keep the rest of today easy"
            else -> "Room for $room"
        }

        val lead = WindDownCue.lead(m.snapshot.profile.windDownLeadMin)
        val windFrom = hhmm(m.lightsOut.minusSeconds(lead * 60L), m)
        val ask = askMark ?: strip?.let { st -> if (now.toInstant() >= m.lightsOut) null else
            PlanMarkUi(null, hourOn(m, st, m.lightsOut), "Wind down", "from $windFrom") }
        val sleepCheck = if (loading) null else sleepCheck(m)
        val dataAge = if (loading) null else dataAge(m)
        val syncNote = if (loading) null else syncNote(m)
        val input = nowInput(m, session ?: plannedSession(m))
        return TodayState(mode, dateLine, PlanLines.directive(m), heroLeft(m), m.budgetPts,
            if (m.budgetEstimated) Tone.ESTIMATED else Tone.NORMAL, segments, rows, roomFor,
            (m.plan.roomFor.map { it.activity } + quickStarts(m.snapshot.profile.defaults)).filter { it != Activity.EVERYDAY }.distinct(),
            strip, m.nightsAvailable,
            m.sessions.firstOrNull { it.end == null }?.id, if (loading) null else water(m),
            sleepCheck,
            ask = ask, done = strip?.let { doneMark(m, it) }, usualDeltaPts = usualDelta(m), usualNote = if (loading) "" else why(m).summary, reservePts = reserve, windDownFrom = windFrom,
            dataAge = dataAge, learning = if (loading) null else Baseline.learning(m),
            syncNote = syncNote,
            nowMin = input.nowMin, moment = if (loading) "" else NowRules.moment(input),
            hero = if (loading) null else NowRules.hero(input),
            note = nowNote(mode, if (dataAge?.stale == true) lastReadingAt(m) else null, syncNote, sleepCheck),
            heartBpm = m.snapshot.hrToday.maxByOrNull { it.at }?.bpm,
            glance = if (loading) null else glance(m, input))
    }

    /** A cup as the plan counts one, for "a cup now leaves ~N mg at bed". */
    private const val CUP_MG = 95.0

    /** The widgets' data: Now's input, the last seven nights and the caffeine at lights out. */
    internal fun glance(m: DayModel, input: NowInput): GlanceUi {
        val byDate = m.sleepDays.associateBy { it.date }
        val days = (6 downTo 0).map { m.snapshot.date.minusDays(it.toLong()) }
        val label = { d: LocalDate -> "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)} ${d.dayOfMonth}" }
        val p = m.snapshot.profile
        val caffeine = CaffeineEngine(p.caffeineHalfLifeH, p.caffeineThresholdMg.toDouble())
        val doses = m.snapshot.doses
        val dayStart = m.snapshot.date.atStartOfDay(zone(m)).toInstant()
        // a last call already past is no last call: the widget says coffee is done
        val lastCall = m.lastCall?.takeIf { !it.isBefore(m.snapshot.now) }
        return GlanceUi(
            input = input,
            nights = days.map { d -> byDate[d]?.let { if (it.missed || it.main != null) it.tstMin else null } },
            nightsFrom = label(days.first()), nightsTo = label(days.last()),
            lastCallMin = lastCall?.let { minuteOfDay(it, m) },
            atBedMg = caffeine.bodyMg(doses, m.lightsOut).roundToInt(),
            cupNowMg = cupNowMg(m),
            cups = doses.count { !it.at.isBefore(dayStart) },
            safeMg = p.caffeineThresholdMg,
        )
    }

    private fun minuteOfDay(t: Instant, m: DayModel): Int = t.atZone(zone(m)).let { it.hour * 60 + it.minute }

    /** [t]'s clock counted from midnight of the model's day: 00:20 before you have slept is 1460, and yesterday is negative. */
    private fun dayMin(t: Instant, m: DayModel): Int =
        java.time.temporal.ChronoUnit.DAYS.between(m.snapshot.date, t.atZone(zone(m)).toLocalDate()).toInt() * 1440 + minuteOfDay(t, m)

    /** Caffeine left at lights out if a cup is drunk now: the one figure Now and the coffee widget both give. */
    private fun cupNowMg(m: DayModel): Int = CaffeineEngine(m.snapshot.profile.caffeineHalfLifeH)
        .bodyMg(m.snapshot.doses + CaffeineDose(m.snapshot.now, CUP_MG), m.lightsOut).roundToInt()

    /** The shortest walk that counts as the 10 minutes Now asks for. */
    private const val WALK_COUNTS_MIN = 8

    /** A clock after midnight but before noon reads as the same evening (01:00 = 1500). */
    private fun eveningMin(t: Instant, m: DayModel): Int = minuteOfDay(t, m).let { if (it < 720) it + 1440 else it }

    /** The Now screen's input from the day: the session phase from the rows, the clock, the caffeine and the sleep marks. */
    internal fun nowInput(m: DayModel, session: PlannedSession? = null): NowInput {
        val planned = session ?: plannedSession(m)
        val nowMin = dayMin(m.snapshot.now, m)
        val own = m.sessions.filter { !it.isEveryday }
        val live = own.firstOrNull { it.end == null }
        // a walk is the day's movement, never "the session"; a finished one counts from 17:00 or when it is what the plan would offer
        val planActivity = planned?.activity ?: m.plan.roomFor.firstOrNull()?.activity
        val finished = own.filter { it.end != null && it.activity != Activity.WALK &&
            (dayMin(it.start, m) >= 17 * 60 || it.activity == planActivity) }.maxByOrNull { it.end!! }
        val phase = when {
            live != null -> SessionPhase.RUNNING
            finished != null -> SessionPhase.DONE
            planned == null -> SessionPhase.NONE
            // room for it at any time: there is no start to miss
            planned.untilMin != null -> SessionPhase.PLANNED
            nowMin < planned.startMin + MISSED_AFTER_MIN -> SessionPhase.PLANNED
            nowMin < MISSED_UNTIL_MIN -> SessionPhase.MISSED
            else -> SessionPhase.NONE
        }
        fun shaped(s: ActivitySession, end: Instant?) = PlannedSession(s.activity, Format.activityName(s.activity), dayMin(s.start, m),
            end?.let { Duration.between(s.start, it).toMinutes().toInt() } ?: 0, s.pts)
        val session = when (phase) {
            SessionPhase.RUNNING -> live?.let { shaped(it, null) }
            SessionPhase.DONE -> finished?.let { shaped(it, it.end) }
            SessionPhase.NONE -> null
            else -> planned
        }
        val lead = WindDownCue.lead(m.snapshot.profile.windDownLeadMin)
        val bed = eveningMin(m.lightsOut, m)
        val dip = m.windows.firstOrNull { it.kind == WindowKind.DIP }
        val walkEnds = own.filter { it.activity == Activity.WALK }.mapNotNull { s ->
            s.end?.takeIf { Duration.between(s.start, it).toMinutes() >= WALK_COUNTS_MIN }?.let { dayMin(it, m) }
        }.filter { it >= 0 }
        return NowInput(nowMin,
            session = session,
            phase = phase,
            runningMin = live?.let { Duration.between(it.start, m.snapshot.now).toMinutes().toInt().coerceAtLeast(0) } ?: 0,
            donePts = finished?.pts ?: 0,
            spare = (m.plan.leftPts - (planned?.planPts ?: 0)).coerceAtLeast(0),
            // with the day's caffeine already used up, last call falls before today: there is no time to name
            lastCallMin = m.lastCall?.let { dayMin(it, m) }?.takeIf { it >= 0 },
            coffeeNowMg = cupNowMg(m).takeIf { it > 0 },
            windDownMin = bed - lead, bedMin = bed,
            alarmMin = m.wakeTarget.hour * 60 + m.wakeTarget.minute,
            needMin = (m.needH * 60).roundToInt(),
            safeMg = m.snapshot.profile.caffeineThresholdMg,
            walkEnds = walkEnds)
            .let { i -> if (dip == null) i else i.copy(dipStartMin = dayMin(startOf(m, dip), m), dipEndMin = dayMin(endOf(m, dip), m)) }
    }

    /** A planned session still counts as missed this long after its start, and not at all from 22:00. */
    private const val MISSED_AFTER_MIN = NowRules.MISSED_AFTER_MIN
    private const val MISSED_UNTIL_MIN = NowRules.MISSED_UNTIL_MIN

    /** The one quiet note on Now, first match wins: syncing, no readings, sync paused, no sleep. A missed session is the hero's, not a note. */
    internal fun nowNote(mode: TodayMode, staleAt: String?, sync: SyncNoteUi?, check: SleepCheckUi?): NowNoteUi? = when {
        mode == TodayMode.LOADING -> null
        mode == TodayMode.NOT_SYNCED -> NowNoteUi(NowNoteKind.SYNCING, "Last night still syncing",
            "Plan is from your usual rhythm. Open Zepp so your strap hands over the night; Elio redoes the plan when it lands.",
            "Open Zepp", null, false)
        staleAt != null -> NowNoteUi(NowNoteKind.NO_READINGS, "No new readings since $staleAt",
            "Open Zepp to sync your strap; the plan is from older data. Sessions still count, from your phone.", "Open Zepp", null, true)
        sync != null -> if (sync.failed) NowNoteUi(NowNoteKind.SYNC_FAILED, sync.title, sync.body, "Refresh now", "Not now", false)
        else NowNoteUi(NowNoteKind.SYNC_PAUSED, sync.title, sync.body, "Allow again", "Not now", false)
        check != null -> NowNoteUi(NowNoteKind.NO_SLEEP, check.title, check.body, "Stayed up", "I slept…", true)
        else -> null
    }

    /**
     * The plan's room as a session, with the points it plans. It has no set time, only a latest start: early enough to
     * end before the wind-down, and before the plan turns to the evening. Null when the plan has no room.
     */
    internal fun plannedSession(m: DayModel): PlannedSession? {
        if (evening(m) || m.sessions.any { !it.isEveryday && it.end == null }) return null
        val room = m.plan.roomFor.firstOrNull() ?: return null
        val now = m.snapshot.now
        val at = Instant.ofEpochSecond(Math.floorDiv(now.epochSecond + 899, 900L) * 900L)
        val lead = WindDownCue.lead(m.snapshot.profile.windDownLeadMin)
        if (at.plus(Duration.ofMinutes(room.minutes.toLong())) > m.lightsOut.minusSeconds(lead * 60L)) return null
        val left = m.plan.leftPts.coerceAtLeast(0)
        val reserve = left - floor(left * SPENDABLE).toInt()
        val pts = (room.minutes * PTS_PER_MIN.getValue(room.activity)).roundToInt().coerceAtMost(left - reserve)
        return PlannedSession(room.activity, Format.activityName(room.activity), minuteOfDay(at, m), room.minutes, pts,
            untilMin = minOf((eveningMin(m.lightsOut, m) - lead - room.minutes) / 15 * 15, eveningMin(m.lightsOut, m) - 120))
    }

    /** A reading older than this gets a quiet "Last reading" note; one older than [STALE_AFTER] a banner. */
    internal val AGED_AFTER: Duration = Duration.ofHours(3)
    internal val STALE_AFTER: Duration = Duration.ofHours(24)

    /** The age of the newest strap reading, as Today shows it; null while fresh or when nothing has ever synced. */
    internal fun dataAge(m: DayModel): DataAgeUi? {
        val last = m.snapshot.lastSyncAt ?: return null
        val now = m.snapshot.now
        val age = Duration.between(last, now)
        if (age < AGED_AFTER) return null
        val at = lastReadingAt(m) ?: return null
        return if (age >= STALE_AFTER) DataAgeUi("No new readings since $at. Open Zepp to sync your strap; the plan is from older data.", true)
        else DataAgeUi("Last reading $at", false)
    }

    /** When the newest reading came: "14:10", "yesterday 14:10", "Thu 14:10" or "3 Dec"; null with none. */
    private fun lastReadingAt(m: DayModel): String? {
        val last = m.snapshot.lastSyncAt ?: return null
        val now = m.snapshot.now
        val zone = zone(m)
        val days = java.time.temporal.ChronoUnit.DAYS.between(last.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate())
        return when (days) {
            0L -> hhmm(last, m)
            1L -> "yesterday ${hhmm(last, m)}"
            in 2L..6L -> "${last.atZone(zone).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)} ${hhmm(last, m)}"
            else -> last.atZone(zone).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
        }
    }

    /** What Today says about the last background sync: nothing once it went through. */
    internal fun syncNote(m: DayModel): SyncNoteUi? {
        val last = m.snapshot.lastSync ?: return null
        val day = last.at.atZone(zone(m)).toLocalDate()
        val at = if (day == m.snapshot.date) hhmm(last.at, m) else day.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK))
        return when (last.result) {
            SyncResult.OK -> null
            SyncResult.DENIED -> SyncNoteUi("Background sync is paused",
                "Since $at Health Connect hasn’t let Elio read in the background. Open Elio to refresh, or allow it again in Health Connect.")
            SyncResult.FAILED -> SyncNoteUi("Background sync didn’t finish",
                "The last one, at $at, stopped partway. Elio tries again within the hour, or you can refresh now.", failed = true)
        }
    }

    /** Share of the points left that rooms may spend (TodayPlanner holds the rest back). */
    private const val SPENDABLE = 0.7

    private fun evening(m: DayModel) = !m.snapshot.now.isBefore(m.lightsOut.minus(Duration.ofHours(2)))

    /** Clock hour of [t] on the strip's axis: past 24 once the axis runs through midnight. */
    private fun hourOn(m: DayModel, strip: EnergyStripUi, t: Instant): Float =
        strip.startMin / 60f + (t.toEpochMilli() - axisStart(m).toEpochMilli()).toFloat() / 3_600_000f

    /**
     * The room the plan has, placed at the next quarter hour: "Table tennis" over "20:00 · 25 min". Null with no room,
     * or when it would run into the wind-down.
     */
    private fun planMark(m: DayModel, strip: EnergyStripUi, room: RoomOption?): PlanMarkUi? {
        room ?: return null
        val now = m.snapshot.now
        val at = Instant.ofEpochSecond(Math.floorDiv(now.epochSecond + 899, 900L) * 900L)
        val lead = WindDownCue.lead(m.snapshot.profile.windDownLeadMin)
        if (at.plus(Duration.ofMinutes(room.minutes.toLong())) > m.lightsOut.minusSeconds(lead * 60L)) return null
        return PlanMarkUi(room.activity, hourOn(m, strip, at), Format.activityName(room.activity), "${hhmm(at, m)}$DOT${Format.duration(room.minutes)}")
    }

    /** The latest finished session as "12 min done" on the curve at its end. */
    private fun doneMark(m: DayModel, strip: EnergyStripUi): DoneMarkUi? {
        val (s, end) = m.sessions.mapNotNull { s -> s.end?.let { s to it } }
            .filter { (s, end) -> !s.isEveryday && !end.isBefore(axisStart(m)) }.maxByOrNull { it.second } ?: return null
        val mins = Duration.between(s.start, end).toMinutes().toInt()
        return DoneMarkUi(hourOn(m, strip, end), if (mins > 0) "${Format.duration(mins)} done" else "${Format.activityName(s.activity)}$DOT" + "done")
    }

    /** Today's budget minus the usual one, the same figure Why shows; 0 when nothing was held back. */
    private fun usualDelta(m: DayModel): Int {
        return m.budgetPts - usualPts(m)
    }

    /** Today's budget before recovery and a hard yesterday took anything off it. */
    private fun usualPts(m: DayModel): Int {
        val mult = m.recovery.multiplier
        val before = m.budgetPts + m.easePts
        return if (mult > 0) (before / mult / 10).roundToInt() * 10 else before
    }

    /** The question under the header while last night is a guess Elio made and the user has not answered. */
    fun sleepCheck(m: DayModel): SleepCheckUi? {
        val night = m.missedNight ?: return null
        val asked = m.snapshot.missedNights.any { it.date == night.date && !it.confirmed }
        return if (asked) SleepCheckUi("No sleep recorded last night", "Elio is treating it as a night awake.") else null
    }

    /** Today's water against the goal, with a hint that knows whether you are on pace. */
    fun water(m: DayModel): WaterUi {
        val goal = Hydration.goalMl(m.snapshot.profile, m.weightKg)
        val total = m.snapshot.water.filter { !it.at.isAfter(m.snapshot.now.plusSeconds(60)) }.sumOf { it.ml }
        val due = Hydration.expectedMl(goal, wakeInstant(m), m.lightsOut.minus(Hydration.CUTOFF_BEFORE_BED), m.snapshot.now)
        val hint = when {
            total >= goal -> "Goal reached. Well done."
            total + Hydration.SLACK_ML <= due -> "A glass now gets you back on pace."
            else -> "${Format.ml(goal - total)} to go."
        }
        return WaterUi(total, goal, "${Format.count(total)} of ${Format.ml(goal)}", hint, (total.toFloat() / goal).coerceIn(0f, 1f),
            m.snapshot.water.filter { !it.at.isAfter(m.snapshot.now.plusSeconds(60)) }.sortedByDescending { it.at }
                .map { WaterEntryUi(it.at.toEpochMilli(), it.ml, hhmm(it.at, m)) })
    }

    // ---- energy ----

    fun energy(m: DayModel): EnergyState {
        val now = m.snapshot.now
        val dip = m.windows.firstOrNull { it.kind == WindowKind.DIP }
        val dipInstant = dip?.let {
            val a = startOf(m, it)
            val mid = a.plusMillis((endOf(m, it).toEpochMilli() - a.toEpochMilli()) / 2)
            // round to 15 minutes
            a.plusSeconds(Duration.between(a, mid).toMinutes() / 15 * 15 * 60)
        }
        val dipAt = dipInstant?.let { hhmm(it, m) }
        val options = if (dipAt == null) emptyList() else listOf(
            DipOption("nap", "20-min nap", "$dipAt${DOT}bed stays ${hhmm(m.lightsOut, m)}", true),
            DipOption("walk", "10-min walk", "$dipAt${DOT}${Format.count((10 * PTS_PER_MIN.getValue(Activity.WALK)).roundToInt())} pts from reserve", false),
        )
        val start = axisStart(m)
        val engine = CaffeineEngine(m.snapshot.profile.caffeineHalfLifeH)
        val steps = 24
        val caffeine = (0..steps).map { i ->
            val x = i / steps.toFloat()
            val at = start.plusMillis(((axisEnd(m).toEpochMilli() - start.toEpochMilli()) * x).toLong())
            CaffeinePoint(x, engine.bodyMg(m.snapshot.doses, at).toFloat())
        }
        val lastCall = m.lastCall
        val ghost = if (lastCall == null || now > lastCall) emptyList() else {
            val more = m.snapshot.doses + CaffeineDose(now, EXTRA_CUP_MG)
            (0..steps).map { i ->
                val x = i / steps.toFloat()
                val at = start.plusMillis(((axisEnd(m).toEpochMilli() - start.toEpochMilli()) * x).toLong())
                CaffeinePoint(x, engine.bodyMg(more, at).toFloat())
            }
        }
        val (headline, headSub) = verdict(m, dip)
        val lateX = lastCall?.let { xOf(m, it.minusSeconds(3 * 3600)) } ?: 0.4f
        val tooLateX = lastCall?.let { xOf(m, it) } ?: 0.6f
        val title = when {
            lastCall == null -> "Caffeine today"
            now <= lastCall -> "Coffee by ${hhmm(lastCall, m)}"
            else -> "Caffeine cutoff passed"
        }
        val dayStart = m.snapshot.date.atStartOfDay(zone(m)).toInstant()
        val rating = m.snapshot.checkIns.filter { it.at >= dayStart }.maxByOrNull { it.at }?.rating
        val logged = m.snapshot.doses.filter { it.at >= dayStart && !it.at.isAfter(now.plusSeconds(60)) }
            .sortedByDescending { it.at }
            .map { LoggedDoseUi(it.at.toEpochMilli(), it.mg.roundToInt(), hhmm(it.at, m), drinkFor(it.mg.roundToInt(), m.snapshot.profile.drinks)) }
        return EnergyState(
            m.snapshot.lastSyncAt?.let { "Synced ${hhmm(it, m)}" } ?: "Not synced yet",
            strip(m).copy(title = title), caffeine,
            lastCall?.let { "Coffee by ${hhmm(it, m)}" } ?: "", lateX, tooLateX,
            if (dipAt == null) "No dip expected today" else "For the dip, pick one", options, rating, checkInLine(saved = rating != null),
            if (dipAt == null) "Log coffee" else "Set $dipAt nap", logged, felt(m), dipInstant?.toEpochMilli(), coffeeLine(m),
            headline, headSub, ghost, m.snapshot.profile.caffeineThresholdMg.toFloat(),
            hero = energyHero(m, dip))
    }

    /** Hero: caffeine left at bed, where the afternoon dip stands, and whether coffee still fits. */
    private fun energyHero(m: DayModel, dip: Window?): DetailHeroUi {
        val now = m.snapshot.now
        val lastCall = m.lastCall
        val title1 = when {
            dip == null -> "No afternoon dip expected."
            now < startOf(m, dip) -> "Your afternoon dip starts at ${hhmm(startOf(m, dip), m)}."
            now <= endOf(m, dip) -> "In your afternoon dip until ${hhmm(endOf(m, dip), m)}."
            else -> "Your afternoon dip has passed."
        }
        val title2 = when {
            lastCall == null -> "No coffee needed today."
            now <= lastCall -> "Coffee fits until ${hhmm(lastCall, m)}."
            else -> "Skip coffee: last call was ${hhmm(lastCall, m)}."
        }
        return DetailHeroUi("Caffeine at bed", m.residualAtBedMg.roundToInt().toString(), "mg", title1, title2, Baseline.learning(m)?.line)
    }

    /** The one more coffee the Energy chart draws dashed. */
    private const val EXTRA_CUP_MG = 65.0

    /** The verdict under the Energy scene and the line under it; empty once bed has passed. */
    private fun verdict(m: DayModel, dip: Window?): Pair<String, String> {
        val now = m.snapshot.now
        val lastCall = m.lastCall
        val inDip = dip != null && now >= startOf(m, dip) && now <= endOf(m, dip)
        return when {
            now >= m.lightsOut -> "" to ""
            lastCall == null || now > lastCall -> "Last call has passed. Water from here." to
                if (m.residualAtBedMg <= m.snapshot.profile.caffeineThresholdMg) "Caffeine keeps easing and will sit under the line by bed."
                else "About ${m.residualAtBedMg.roundToInt()} mg will still be here at bed."
            inDip -> "In the dip. A walk beats a coffee now." to "Room for one more coffee before ${hhmm(lastCall, m)}, if you want it."
            else -> "A coffee still fits." to "Last call is ${hhmm(lastCall, m)}."
        }
    }

    /** What the check-in card says under the buttons: that today's answer is saved. */
    fun checkInLine(saved: Boolean) = if (saved) "Saved." else ""

    /** "How you usually feel": average rating per hour after wake, the felt dip marked, and how it compares with the curve. */
    fun felt(m: DayModel): FeltHistoryUi {
        val t = m.dipTuning
        val wake = wakeInstant(m)
        val felt = t.feltDipH
        val bars = (0..15).map { h ->
            val bs = t.buckets.filter { it.fromH >= h && it.fromH < h + 1 }
            val n = bs.sumOf { it.n }
            FeltHourUi(hhmm(wake.plus(Duration.ofHours(h.toLong())), m), if (n == 0) null else (bs.sumOf { it.mean * it.n } / n).toFloat(), n,
                felt != null && Math.floor(felt).toInt() == h)
        }
        val line = when {
            t.samples < DipTuner.MIN_TOTAL -> "${t.samples} of ${DipTuner.MIN_TOTAL} check-ins; Elio starts tuning your dip at ${DipTuner.MIN_TOTAL}."
            felt == null -> "No clear dip in your check-ins yet."
            else -> {
                val u = wake.plusSeconds((felt * 3600).toLong()).atZone(zone(m))
                val q = (Math.round((u.hour * 60 + u.minute) / 15.0) * 15).toInt() % 1440
                val usual = hhmm(LocalTime.of(q / 60, q % 60))
                val predicted = m.predictedDip?.let { mid(it) }
                val today = m.windows.firstOrNull { it.kind == WindowKind.DIP }?.let { mid(it) }
                if (predicted == null || today == null) "You usually dip around $usual."
                else {
                    val d = today - predicted
                    val moved = when {
                        d == 0 -> "Today's dip stays where the curve put it."
                        else -> "Today's dip moved ${Format.duration(abs(d))} ${if (d < 0) "earlier" else "later"}."
                    }
                    "Curve says ${hhmm(LocalTime.of(predicted / 60, predicted % 60))}; you usually dip around $usual. $moved"
                }
            }
        }
        return FeltHistoryUi(bars, line)
    }

    /** Minutes since midnight at the middle of [w]. */
    private fun mid(w: Window): Int = (w.start.toSecondOfDay() + w.end.toSecondOfDay()) / 120

    /** Doses store only the amount, so the drink is named when it matches a preset, else it is just caffeine. */
    internal fun drinkFor(mg: Int, drinks: List<Drink> = DEFAULT_DRINKS) = drinks.firstOrNull { it.mg == mg }?.name?.take(24) ?: "Caffeine"

    /** Log coffee before the day model has loaded: the presets and the clock, without the caffeine lines. */
    fun logCoffee(now: ZonedDateTime, drinks: List<Drink> = DEFAULT_DRINKS) = LogCoffeeState(orderedPresets(drinks, emptyList()), "", "", now.hour * 60 + now.minute, now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli(), now.zone)

    private fun now0(m: DayModel) = m.snapshot.now

    fun logCoffee(m: DayModel): LogCoffeeState {
        val lastCall = m.lastCall
        val now = nowLocal(m)
        val drinks = m.snapshot.profile.drinks
        val recent = m.snapshot.doses.filter { it.at >= now0(m).minus(Duration.ofHours(24)) }.sortedByDescending { it.at }
            .map { drinkFor(it.mg.roundToInt(), drinks) }.filter { it != "Caffeine" }
        return LogCoffeeState(
            orderedPresets(drinks, recent),
            "About ${m.residualAtBedMg.roundToInt()} mg left at bed, ${hhmm(m.lightsOut, m)}.",
            when {
                lastCall == null -> ""
                m.snapshot.now <= lastCall -> "Last call is ${hhmm(lastCall, m)}."
                else -> "Last call was ${hhmm(lastCall, m)}."
            },
            now.hour * 60 + now.minute,
            m.snapshot.date.atStartOfDay(zone(m)).toInstant().toEpochMilli(), zone(m), forecast(m))
    }

    /** Caffeine in the body from now on against the sleep-safe level; hours run on past 24 after midnight. */
    internal fun forecast(m: DayModel): CoffeeForecast {
        val now = m.snapshot.now
        val local = nowLocal(m)
        val startHour = local.hour + local.minute / 60f
        fun hourOf(t: Instant) = startHour + Duration.between(now, t).toMinutes() / 60f
        val doses = m.snapshot.doses.filter { it.at >= now.minus(Duration.ofHours(24)) && !it.at.isAfter(now) }
            .map { hourOf(it.at) to it.mg.roundToInt() }
        val bed = maxOf(hourOf(m.lightsOut), startHour)
        return CoffeeForecast(doses, m.snapshot.profile.caffeineThresholdMg.toFloat(), startHour, bed,
            m.snapshot.profile.caffeineHalfLifeH.toFloat(), Format.time(m.lightsOut, zone(m)))
    }

    // ---- why ----

    fun why(m: DayModel): WhyState {
        val flags = m.recovery.flags
        val raw = usualPts(m)
        val delta = m.budgetPts - raw
        // the part recovery took; the rest is yesterday's, shown on the Legs row
        val signals = delta + m.easePts
        // each flag takes the same cut, so a row takes one share per flag it stands for
        val perRow = listOf(
            flags.count { it == Flag.SHORT_SLEEP || it == Flag.SHORT_NIGHTS },
            flags.count { it == Flag.HRV_LOW || it == Flag.RR_HIGH },
            flags.count { it == Flag.RHR_HIGH },
        )
        val shares = IntArray(3)
        val count = perRow.sum()
        if (count > 0 && signals != 0) {
            val each = signals / count
            var rem = signals - each * count
            perRow.forEachIndexed { i, n -> if (n > 0) { shares[i] = each * n + rem; rem = 0 } }
        }
        fun eff(v: Int) = if (v < 0) "$MINUS${Format.count(abs(v))} pts" else if (v > 0) "+${Format.count(v)} pts" else "0"

        val night = m.snapshot.nights.lastOrNull { it.hrvMs != null || it.rhrBpm != null }
        val missed = m.missedNight
        val short = (m.lastNight ?: missed)?.let { (m.needH * 60).roundToInt() - it.tstMin }
        val run = m.recovery.shortNights
        val runLine = if (run >= RecoveryEngine.RUN_NIGHTS) "your last $run nights were all short" else "$run of your last ${RecoveryEngine.RUN_NIGHTS} nights were short"
        val sleepValue = when {
            missed != null && missed.tstMin > 0 -> "${Format.duration(missed.tstMin)}, entered by you"
            missed != null -> "No sleep recorded last night"
            m.lastNight == null -> "No sleep data yet"
            short != null && short >= 5 -> "${Format.duration(m.lastNight.tstMin)}, ${Format.duration(short)} short of need"
            else -> "${Format.duration(m.lastNight.tstMin)}, need met"
        } + if (run > 0) ". ${runLine.replaceFirstChar { it.uppercase() }}" else ""
        // the real cause per flag; a reading from before tonight is said to be from earlier nights
        val hrvNight = m.snapshot.nights.filter { it.hrvMs != null }.maxByOrNull { it.date }
        val hrvMs = hrvNight?.hrvMs
        val earlier = hrvNight != null && m.snapshot.nights.maxByOrNull { it.date }?.hrvMs == null
        val recoveryCauses = listOfNotNull(
            if (Flag.HRV_LOW in flags) "HRV below your range" else null,
            if (Flag.RR_HIGH in flags) "Breathing rate is up" else null,
        )
        val hrv = when {
            recoveryCauses.isNotEmpty() -> recoveryCauses.joinToString(", ")
            hrvMs != null -> "HRV ${hrvMs.roundToInt()} ms" + (HrvRange.band(hrvMs, m.recovery.hrvRange)?.let { ", ${it.phrase}" } ?: "")
            DeviceSignal.HRV in DeviceSignals.missing(m) -> "Not available from your device"
            else -> "No HRV reading yet"
        } + if (earlier) ". Based on earlier nights" else ""
        val rhr = night?.rhrBpm?.let {
            "${it.roundToInt()} bpm, " + when {
                Flag.RHR_HIGH in flags -> "higher than usual"
                else -> "breathing normal"
            }
        } ?: "No resting heart reading yet"
        val yesterday = m.snapshot.dailyPts.lastOrNull()
        val legs = if (m.easePts > 0) "Over budget yesterday, so ease in"
        else if (yesterday != null && yesterday > m.budgetPts * 0.8) "Loaded from yesterday, so ease in" else "Fresh"
        val causes = listOfNotNull(
            when {
                shares[0] == 0 -> null
                run > 0 -> runLine
                missed != null && missed.tstMin == 0 -> "no sleep last night"
                short != null -> "slept ${Format.duration(short)} short"
                else -> null
            },
            if (shares[1] != 0) "recovery signals are off" else null,
            if (shares[2] != 0) "resting heart is up" else null,
            if (count == 0 && signals != 0) "other signals" else null,
            if (m.easePts > 0) "yesterday went over budget" else null,
        )
        val summary = if (delta == 0) "" else {
            val size = "${Format.count(abs(delta))} pts ${if (delta < 0) "lower" else "higher"} than usual"
            if (causes.isEmpty()) "$size." else "$size: ${causes.joinToString(", ")}."
        }
        val budgetLine = if (delta == 0) "${Format.count(m.budgetPts)} pts today" else "${Format.count(m.budgetPts)} pts today, usual ${Format.count(raw)}"
        // a cut no flag accounts for is said to be from other signals, never given to a row it did not come from
        val other = if (count == 0) signals else 0
        val foot = when {
            signals != 0 && Flag.HRV_LOW in flags -> "Your budget goes back to usual once the week\u2019s average is back in range."
            signals != 0 && Flag.SHORT_NIGHTS in flags && flags.all { it == Flag.SHORT_SLEEP || it == Flag.SHORT_NIGHTS } ->
                "Two nights in a row within an hour of your need bring your budget back to usual."
            m.easePts > 0 && signals == 0 -> "Your budget goes back to usual tomorrow if today stays inside it."
            hrvNight == null -> "Your budget adjusts again when a new recovery reading comes in."
            else -> ""
        }
        val left = m.plan.leftPts.coerceAtLeast(0)
        val reserve = if (m.plan.roomFor.isEmpty()) 0 else left - floor(left * SPENDABLE).toInt()
        val spentLine = if (m.spentPts > 0) "${Format.count(m.spentPts)} spent of ${Format.count(m.budgetPts)}" else ""
        return WhyState(PlanLines.directive(m), budgetLine, listOfNotNull(
            ContributorUi("Sleep", sleepValue, eff(shares[0]), "sleep", shares[0]),
            ContributorUi("Recovery signal", hrv, eff(shares[1]), "hrv", shares[1]),
            ContributorUi("Resting heart", rhr, eff(shares[2]), null, shares[2]),
            if (other != 0) ContributorUi("Other signals", "Not tied to one reading", eff(other), null, other) else null,
            ContributorUi("Legs", legs, if (m.easePts > 0) eff(-m.easePts) else "", null, -m.easePts),
        ), summary, usualPts = raw, todayPts = m.budgetPts, reservePts = reserve, foot = foot, spentLine = spentLine)
    }

    // ---- wind-down ----

    /** "At 21:45, 45 min before bed, I will put my phone down." once a first move is chosen; empty before. */
    internal fun planLine(m: DayModel): String {
        val p = m.snapshot.profile
        val action = WindDownCue.action(p.windDownAction) ?: return ""
        val lead = WindDownCue.lead(p.windDownLeadMin)
        return "At ${hhmm(m.lightsOut.minusSeconds(lead * 60L), m)}, $lead min before bed, I will ${action.phrase}."
    }

    private fun hm(minutes: Int) = "${minutes / 60}h ${"%02d".format(minutes % 60)}m"

    /** The sleep-goal need check: empty without a goal, or when the goal gives at least what Elio thinks is needed. */
    internal fun needLine(m: DayModel): String {
        val p = m.snapshot.profile
        val bed = p.goalBed ?: return ""
        val wake = p.targetWake ?: return ""
        val span = Duration.between(bed, wake).let { if (it.isNegative || it.isZero) it.plusDays(1) else it }.toMinutes().toInt()
        val need = Math.round(m.needH * 60).toInt()
        return if (span < need) "Your goal gives ${hm(span)}. Elio thinks you need ${hm(need)}." else ""
    }

    fun windDown(m: DayModel): WindDownState {
        val bed = hhmm(m.lightsOut, m)
        // one wind-down time: the same lights-out minus lead as the list row and the notification
        val windDownAt = m.lightsOut.minusSeconds(WindDownCue.lead(m.snapshot.profile.windDownLeadMin) * 60L)
        var firstFuture = true
        val nowInst = m.snapshot.now
        val rows = m.plan.actions.map { it to beforeBed(m, it.at) }.sortedBy { it.second }.map { (a, at) ->
            val state = when {
                at.isBefore(nowInst) -> "done"
                firstFuture -> { firstFuture = false; if (Duration.between(nowInst, at).toMinutes() <= 15) "now" else "next" }
                else -> "next"
            }
            WindDownRow(hhmm(a.at), PlanLines.action(a, m.snapshot.profile.windDownAction), state, at.toEpochMilli(), a.kind)
        }
        val active = nowInst >= windDownAt
        val wake = m.wakeTarget
        val inBed = Duration.between(m.lightsOut.atZone(zone(m)).toLocalTime(), wake).let {
            if (it.isNegative) it.plusDays(1) else it
        }.toMinutes().toInt()
        val ideal = m.idealLightsOut
        val moving = if (ideal != null && m.lightsOut > ideal.plus(Duration.ofMinutes(10)))
            " Moving bed toward ${hhmm(ideal, m)}." else ""
        val directive = if (active) "Wind down. Bed by $bed." else "Bed by $bed. Wind down from ${hhmm(windDownAt, m)}."
        val chart = WindChartData(
            m.curve.map { ChartPoint(it.at.toEpochMilli(), it.alertness) }, nowInst.toEpochMilli(),
            windDownAt.toEpochMilli(), m.lightsOut.toEpochMilli(), zone(m).id,
        )
        return WindDownState(directive, bed, rows,
            "Tomorrow: up by ${hhmm(wake)}, ${Format.duration(inBed)} in bed.$moving", active, planLine(m),
            nowLabel = hhmm(nowInst, m), subLine = rows.firstOrNull { it.state != "done" }?.let { "Next: ${it.text.replaceFirstChar(Char::lowercase)} at ${it.time}." } ?: "",
            needLine = needLine(m), noGoal = !m.snapshot.profile.goalOn, chart = chart,
            checks = readyChecks(m), clockMin = nowLocal(m).let { it.hour * 60 + it.minute })
    }

    /** Caffeine at bed under this many mg reads Clear. */
    internal const val SLEEP_SAFE_MG = 40

    /** Heart rate within this many bpm of resting reads Settled. */
    internal const val SETTLED_BPM = 6

    /** A hard effort that ended at least this long before bed reads Clear. */
    internal const val HARD_CLEAR_MIN = 120

    /** Minutes in zones 3 to 5 that make a session a hard effort. */
    private const val HARD_ZONE_MIN = 10

    /** A reading older than this no longer says how the heart is now. */
    private const val HR_FRESH_MIN = 15L

    /**
     * The "Ready for sleep" checks: caffeine left at bed, heart rate against resting, and the last hard effort.
     * The heart rate check is left out with no recent reading; the effort check says so when there was none.
     */
    internal fun readyChecks(m: DayModel): List<ReadyCheckUi> {
        val now = m.snapshot.now
        val z = zone(m)
        val bed = m.lightsOut
        val mg = Math.round(m.residualAtBedMg).toInt()
        val caffOk = m.residualAtBedMg < SLEEP_SAFE_MG
        val caffeine = ReadyCheckUi("Caffeine at bedtime",
            if (caffOk) "~$mg mg \u00b7 sleep-safe is under $SLEEP_SAFE_MG" else "~$mg mg at ${Format.time(bed, z)} \u00b7 above the $SLEEP_SAFE_MG mg sleep-safe line",
            if (caffOk) "Clear" else "High", caffOk)
        val reading = m.snapshot.hrToday.filter { !it.at.isAfter(now) && Duration.between(it.at, now).toMinutes() <= HR_FRESH_MIN }.maxByOrNull { it.at }
        val rest = (m.snapshot.nights.lastOrNull { it.rhrBpm != null }?.rhrBpm ?: m.hr.rest).roundToInt()
        val heart = reading?.let {
            val over = it.bpm - rest
            val ok = over <= SETTLED_BPM
            ReadyCheckUi("Heart rate",
                if (ok) "${it.bpm} bpm now \u00b7 resting is $rest" else "${it.bpm} bpm \u00b7 $over above resting. Breathing brings it down",
                if (ok) "Settled" else "Settling", ok)
        }
        val hard = m.sessions.filter { it.activity != Activity.EVERYDAY && it.end?.isAfter(now) == false }
            .filter { s -> LoadEngine.zoneSeconds(m.snapshot.hrToday, m.hr, s.start, s.end!!).drop(2).sum() >= HARD_ZONE_MIN * 60 }
            .maxByOrNull { it.end!! }
        val effort = if (hard == null) ReadyCheckUi("Last hard effort", "No hard effort today", "Clear", true) else {
            val hardEnd = hard.end!!
            val gap = Duration.between(hardEnd, bed).toMinutes().toInt()
            val ok = gap >= HARD_CLEAR_MIN
            ReadyCheckUi("Last hard effort", "${Format.activityName(hard.activity)} ended ${Format.time(hardEnd, z)}, ${Format.duration(gap)} before bed",
                if (ok) "Clear" else "Recent", ok)
        }
        return listOfNotNull(caffeine, heart, effort)
    }
}
