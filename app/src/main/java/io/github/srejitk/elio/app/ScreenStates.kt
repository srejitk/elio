package io.github.srejitk.elio.app

import io.github.srejitk.elio.ui.screens.details.DetailsStates
import io.github.srejitk.elio.ui.state.BodyBuilder
import io.github.srejitk.elio.ui.state.BodyState
import io.github.srejitk.elio.ui.state.DayDetailState
import io.github.srejitk.elio.ui.state.EnergyState
import io.github.srejitk.elio.ui.state.FirstRunExtras
import io.github.srejitk.elio.ui.state.FocusKind
import io.github.srejitk.elio.ui.state.RegularityState
import io.github.srejitk.elio.ui.state.SeriesDetailState
import io.github.srejitk.elio.ui.state.SleepState
import io.github.srejitk.elio.ui.state.StagesState
import io.github.srejitk.elio.ui.state.TodayBuilder
import io.github.srejitk.elio.ui.state.WeekBuilder
import io.github.srejitk.elio.ui.state.WeekState
import io.github.srejitk.elio.ui.state.WhyState
import io.github.srejitk.elio.ui.state.WindDownState
import io.github.srejitk.elio.ui.state.YourWeekBuilder
import io.github.srejitk.elio.ui.state.YourWeekUi
import io.github.srejitk.elio.ui.state.yourWeekInput
import io.github.srejitk.elio.ui.theme.Format
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** What each detail screen shows, built on demand from the day and the loaded past days. */
internal class ScreenStates(private val state: DayState) {
    fun energy(): EnergyState? = state.model.value?.let { TodayBuilder.energy(it) }

    fun why(): WhyState? = state.model.value?.let { TodayBuilder.why(it) }

    fun windDown(): WindDownState? = state.model.value?.let { TodayBuilder.windDown(it) }

    fun sleep(): SleepState? = state.model.value?.let { BodyBuilder.sleep(it) }

    fun stages(): StagesState? = state.model.value?.let { BodyBuilder.stages(it) }

    fun regularity(): RegularityState? = state.model.value?.let { BodyBuilder.regularity(it) }

    fun body(): BodyState? = state.model.value?.let { m ->
        BodyBuilder.body(m, state.history(m, m.snapshot.date.minusDays(6)), state.container.store.dailyPts())
    }

    fun hrv(): SeriesDetailState? = state.model.value?.let { BodyBuilder.hrv(it, state.history(it, it.snapshot.date.minusDays(14))) }

    fun vo2(): SeriesDetailState? = state.model.value?.let { BodyBuilder.vo2(it) }

    /**
     * Your week for the last complete Mon-Sun. [YourWeekUi.focus] `filled` counts this week's nights that went to bed
     * within 15 min of the target bedtime (the builder returns 0). Call [loadWeek] for the two weeks before this one first.
     */
    fun yourWeek(): YourWeekUi? = state.model.value?.let { m ->
        val today = m.snapshot.date
        val monday = today.with(DayOfWeek.MONDAY).minusWeeks(1)
        val stored = state.container.store.dailyPts()
        val hist = state.history(m, monday.minusDays(7), monday.plusDays(6))
        val ex = (-7L..6L).map { monday.plusDays(it) }.filter { !it.isAfter(today) }.associateWith { state.extras(m, it, stored) }
        val input = yourWeekInput(m, hist, today, ex, stored)
        val ui = YourWeekBuilder.build(input)
        val target = runCatching { LocalTime.parse(input.targetBed) }.getOrNull()
        val thisMonday = today.with(DayOfWeek.MONDAY)
        val filled = if (target == null || ui.focus.kind !in setOf(FocusKind.MORE, FocusKind.HIT)) 0 else
            (0L..6L).map { thisMonday.plusDays(it) }.filter { !it.isAfter(today) }.count { d ->
                val bed = (ex[d]?.sleep ?: m.sleepDays.firstOrNull { it.date == d })?.main?.startIn(m.snapshot.zone)?.toLocalTime()
                bed != null && run {
                    val diff = Math.abs(bed.toSecondOfDay() - target.toSecondOfDay()) / 60
                    minOf(diff, 1440 - diff) <= 15
                }
            }
        ui.copy(focus = ui.focus.copy(filled = filled))
    }

    /** What the six Details show. Null spans (stagesNight, syncedAt) stay null when the model has no night or no sync. */
    fun details(): DetailsStates? = state.model.value?.let { m ->
        val zone = m.snapshot.zone
        val fmt = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)
        val fmtEnd = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
        val main = m.lastNight?.main
        val night = main?.let {
            val a = it.startIn(zone).toLocalDate(); val b = it.endIn(zone).toLocalDate()
            if (a == b) fmtEnd.format(b) else "${fmt.format(a)} \u2013 ${fmtEnd.format(b)}"
        }
        DetailsStates(
            sleep = sleep(), stages = stages(), regularity = regularity(), hrv = hrv(), vo2 = vo2(), energy = energy(),
            syncedAt = m.snapshot.lastSyncAt?.let { Format.time(it, zone) },
            stagesNight = night,
            energyNow = if (energy() == null) null else "${fmtEnd.format(m.snapshot.now.atZone(zone))} \u00b7 ${Format.time(m.snapshot.now, zone)}",
        )
    }

    /** What First run shows from what Health Connect gave: the nights read and the need learned from them. */
    fun firstRunExtras(): FirstRunExtras {
        val m = state.model.value ?: return FirstRunExtras()
        val nights = m.sleepDays.count { it.tstMin > 0 }
        return FirstRunExtras(
            nights = nights.takeIf { it > 0 },
            found = if (nights > 0) listOf("$nights nights of sleep") else emptyList(),
            learnedNeedMin = if (nights > 0) Math.round(m.needH * 60).toInt() else null,
            learnedWake = m.wakeTarget.takeIf { nights > 0 },
            restBpm = if (m.snapshot.nights.any { it.rhrBpm != null }) m.hr.rest.roundToInt() else null,
        )
    }

    /** The week holding [weekOf] (this week when null). Call [loadWeek] for weeks before the 28-day window. */
    fun week(weekOf: LocalDate? = null): WeekState? = state.model.value?.let { m ->
        val monday = (weekOf ?: m.snapshot.date).with(DayOfWeek.MONDAY)
        val stored = state.container.store.dailyPts()
        val extras = (0..6L).map { monday.plusDays(it) }.filter { !it.isAfter(m.snapshot.date) }.associateWith { state.extras(m, it, stored) }
        WeekBuilder.week(m, state.history(m, monday, monday.plusDays(6)), monday, extras, dailyPts = stored)
    }

    fun day(date: LocalDate): DayDetailState? = state.model.value?.let { m ->
        val x = state.extras(m, date, state.container.store.dailyPts())
        WeekBuilder.day(m, date, state.history(m, date, date)[date].orEmpty(), x.sleep, x.steps, x.budgetPts)
    }
}
