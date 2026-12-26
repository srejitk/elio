package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.*
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Runs the engine once over a [DaySnapshot]. */
object DayModelFactory {
    private const val PLANNED_CUP_MG = 95.0

    /** Alertness units (the curve spans about 5) a dose must add somewhere in the chart to count as affecting it. */
    private const val MIN_COFFEE_LIFT = 0.01

    fun build(s: DaySnapshot): DayModel {
        // a night with no recorded sleep counts as a night awake (or what the user entered), unless Zepp has a real one
        val days = SleepProcessor.withMissed(
            SleepProcessor.days(s.sleepRecords, s.zone), s.missedNights.map { MissedNightInput(it.date, it.asleepMin) },
        )
        val lastNight = days.firstOrNull { it.date == s.date && it.main != null }
        val sleepless = lastNight == null && days.any { it.date == s.date && it.missed }
        val need = SleepProcessor.needHours(days)
        val debt = SleepProcessor.debtHours(days, need)
        // tonight's lights-out: the morning after s.date
        val target = s.profile.targetWake
        val learned = SleepProcessor.wakeTarget(days, s.zone, s.profile.defaults.wake)
        val lightsOut = lightsOut(s.profile, days, s.date, s.zone, need, debt)
        val ideal = if (s.profile.goalBed != null) null else target?.let { SleepProcessor.idealLightsOut(s.date.plusDays(1), s.zone, need, debt, it) }
        val needMin = (need * 60).toInt()
        val recovery = RecoveryEngine.read(s.nights, needMin, days, s.date)
        val hr = hrParams(s.nights, s.hrToday, s.profile)
        val recorded = s.sessions.map { score(it, s.hrToday, hr, s.now) }
        // everyday activity last: one row summing the day's movement outside the sessions above
        val sessions = recorded + listOfNotNull(EverydayEngine.session(s.date, s.hrToday, hr, recorded, s.now))
        val spent = sessions.sumOf { it.pts }
        val (budget, estimated, ease) = LoadEngine.budgetOn(s.date, s.dailyPts, s.ptsByDay, s.profile.defaults.startPts) { d ->
            if (d == s.date) recovery.multiplier
            else RecoveryEngine.read(s.nights.filter { !it.date.isAfter(d) }, needMin, days, d).multiplier
        }
        val wake = lastNight?.main?.end
        // the reading the user gave in Elio wins over Health Connect, as height does
        val weight = s.profile.weightKg
        val height = s.profile.heightCm ?: s.hcHeightCm
        val wakeTarget = target ?: learned
        val plannedWake = s.date.atTime(wakeTarget).atZone(s.zone).toInstant()
        // after a night with no sleep the day is planned from the usual wake, with the pressure of the night carried in
        val canPlan = wake == null && lightsOut.isAfter(plannedWake)
        val planned = canPlan && !sleepless
        val todayNaps = days.firstOrNull { it.date == s.date }?.naps.orEmpty()

        // the body clock on the clock the curve is drawn on: the day of a flight still runs on the night slept before it
        val midsleep = lastNight?.main?.let { SleepProcessor.midsleepHour(it, s.zone) } ?: lastNight?.midsleepHour ?: 3.0

        // the curve runs on to now once bed has passed; everything about the day up to bed uses the part before it
        // [doses] is s.doses for the curve shown and empty for the "without coffee" one: same inputs and the same end otherwise
        fun curveOf(doses: List<CaffeineDose>): List<CurvePoint> = if (wake != null && lightsOut.isAfter(wake)) {
            AlertnessEngine.curve(
                wake, curveEnd(wake, lightsOut, s.now), AlertnessEngine.sAtWake(days),
                midsleep, debt, lastNight.naps, doses, weight, s.zone,
            )
        } else if (canPlan) {
            AlertnessEngine.curve(
                plannedWake, curveEnd(plannedWake, lightsOut, s.now), AlertnessEngine.sAtWake(days),
                midsleep, debt, todayNaps, doses, weight, s.zone, inertia = !sleepless,
            )
        } else emptyList()
        val full = curveOf(s.doses)
        val noCaffeine = if (s.doses.isEmpty()) emptyList() else curveOf(emptyList())
        // only when coffee moves the line somewhere in the chart: a dose from long before the day, or after it, leaves it as is
        val curveNoCaffeine = if (full.zip(noCaffeine).any { (a, b) -> a.alertness - b.alertness > MIN_COFFEE_LIFT }) noCaffeine else emptyList()
        val curve = full.filter { !it.at.isAfter(lightsOut) }
        val tuning = DipTuner.tune(s.checkIns, days, wake ?: plannedWake)
        val predicted = AlertnessEngine.windows(curve, s.zone).firstOrNull { it.kind == WindowKind.DIP }
        val windows = onDate(AlertnessEngine.windows(curve, s.zone, tuning), curve, s)
        val caffeine = CaffeineEngine(s.profile.caffeineHalfLifeH, s.profile.caffeineThresholdMg.toDouble())
        // what is already in the body counts against the room for one more cup, so a second coffee moves last call earlier
        val lastCall = caffeine.lastCall(PLANNED_CUP_MG, lightsOut, s.doses)
        val residual = caffeine.residualAtBed(s.doses, lightsOut)
        val plan = TodayPlanner.plan(
            PlanInput(s.now, s.zone, budget, spent, recovery.level, LoadEngine.DEFAULT_PTS_PER_MIN,
                windows, lastCall, lightsOut, sessions, WindDownCue.lead(s.profile.windDownLeadMin),
                DayModel.isConfident(lastNight != null, days.count { it.main != null }, recovery.level), s.recentActivities, afterHardDay = ease > 0,
                shortNights = Flag.SHORT_NIGHTS in recovery.flags, defaults = s.profile.defaults),
        )
        return DayModel(s, days, lastNight, need, debt, recovery, hr, budget, estimated, sessions, spent,
            wake, lightsOut, full, windows, lastCall, residual, plan, days.count { it.main != null },
            wakeTarget, ideal, weight, height, planned, tuning, predicted, sleepless, curveNoCaffeine, easePts = ease)
    }

    /** The bedtime planned for the evening of [date], from the [days] slept up to it. */
    fun lightsOut(p: Profile, days: List<SleepDay>, date: LocalDate, zone: ZoneId, need: Double, debt: Double): Instant {
        val bed = p.goalBed
        val wake = p.targetWake
        // a sleep goal is the plan: no usual-bed floor, no learned wake, nothing from the recent nights
        return if (bed != null && wake != null) SleepProcessor.goalLightsOut(date.plusDays(1), zone, bed, wake)
        else SleepProcessor.lightsOut(days, date.plusDays(1), zone, need, debt, wake ?: SleepProcessor.wakeTarget(days, zone, p.defaults.wake))
    }

    /**
     * [windows] that have not already gone by on the day before [DaySnapshot.date]. A window is only a clock time, read on
     * that date; after a long flight west the morning was still yesterday here, and would come round again tonight.
     */
    private fun onDate(windows: List<Window>, curve: List<CurvePoint>, s: DaySnapshot): List<Window> {
        val wake = curve.firstOrNull()?.at?.atZone(s.zone) ?: return windows
        if (!wake.toLocalDate().isBefore(s.date)) return windows
        return windows.filter { w ->
            val sameDay = wake.toLocalDate().atTime(w.start).atZone(s.zone)
            val start = if (sameDay.isBefore(wake)) sameDay.plusDays(1) else sameDay
            !start.toLocalDate().isBefore(s.date)
        }
    }

    /** Longest the curve runs past bed, so a snapshot of an old day does not draw a curve for days. */
    private val MAX_PAST_BED: Duration = Duration.ofHours(12)
    private const val STEP_MIN = 15L

    /**
     * Where the curve from [start] ends: [lightsOut], or once [now] is past it, the first 15-minute step from [start] that
     * reaches now, so the line keeps going while the user stays up.
     */
    private fun curveEnd(start: Instant, lightsOut: Instant, now: Instant): Instant {
        if (!now.isAfter(lightsOut)) return lightsOut
        val until = minOf(now, lightsOut.plus(MAX_PAST_BED))
        val steps = (Duration.between(start, until).toMinutes() + STEP_MIN - 1) / STEP_MIN
        return start.plus(Duration.ofMinutes(steps * STEP_MIN))
    }

    /**
     * The HR parameters for a day: resting HR from the [nights], the highest HR seen in [hrToday], and the profile's
     * age and sex. One formula for the model and for anything that must score sessions the same way.
     */
    fun hrParams(nights: List<NightSignals>, hrToday: List<HrSample>, profile: Profile): HrParams =
        LoadEngine.hrParams(nights.mapNotNull { it.rhrBpm }, hrToday.maxOfOrNull { it.bpm }, profile.age, profile.male)

    /**
     * Scores an Elio session that ran without a strap ([ActivitySession.strapHr] false) from the [hr] a watch later
     * synced to Health Connect, inside the session. Without a strap the session was saved with flat pts per minute.
     * Every other session (strap HR, recorded before the flag, meditation, still open) and a session with no HR
     * inside it come back unchanged. The minutes are wall-clock, so time paused is counted (as in [score]).
     */
    fun rescoreStrapless(s: ActivitySession, hr: List<HrSample>, p: HrParams): ActivitySession {
        if (s.source != Source.ELIO || s.strapHr != false || s.activity == Activity.MEDITATION) return s
        val end = s.end ?: return s
        val inWin = hr.filter { !it.at.isBefore(s.start) && !it.at.isAfter(end) }
        if (inWin.isEmpty()) return s
        val min = Duration.between(s.start, end).toMinutes().toInt().coerceAtLeast(0)
        return s.copy(pts = LoadEngine.sessionPts(inWin, p, s.activity, min))
    }

    /**
     * Scores an unscored session another app wrote (Zepp or not) from the HR samples inside it; Elio's own,
     * everyday activity and already-scored sessions pass through.
     */
    fun score(x: ActivitySession, hr: List<HrSample>, p: HrParams, now: Instant): ActivitySession {
        if (x.source == Source.ELIO || x.isEveryday || x.pts != 0) return x
        val end = x.end ?: now
        val inWin = hr.filter { !it.at.isBefore(x.start) && !it.at.isAfter(end) }
        val min = Duration.between(x.start, end).toMinutes().toInt().coerceAtLeast(0)
        return x.copy(pts = LoadEngine.sessionPts(inWin, p, x.activity, min))
    }
}
