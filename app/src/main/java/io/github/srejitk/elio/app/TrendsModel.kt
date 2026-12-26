package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.FocusTopic
import io.github.srejitk.elio.data.WeekFocus
import io.github.srejitk.elio.engine.Habit
import io.github.srejitk.elio.engine.HabitDay
import io.github.srejitk.elio.ui.state.BodyBuilder
import io.github.srejitk.elio.ui.state.HabitsBuilder
import io.github.srejitk.elio.ui.state.HabitsUi
import io.github.srejitk.elio.ui.state.OverviewBuilder
import io.github.srejitk.elio.ui.state.OverviewUi
import io.github.srejitk.elio.ui.state.PLAN_CHECK_DAYS
import io.github.srejitk.elio.ui.state.PlanCheckBuilder
import io.github.srejitk.elio.ui.state.PlanCheckUi
import io.github.srejitk.elio.ui.state.TrendsBuilder
import io.github.srejitk.elio.ui.state.TrendsUi
import io.github.srejitk.elio.ui.state.habitsInput
import io.github.srejitk.elio.ui.state.overviewInput
import io.github.srejitk.elio.ui.state.planCheckInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate

/** The Trends tab: the week, the 7-day overview and its focus, the plan check and the habits. */
internal class TrendsModel(private val state: DayState, private val screens: ScreenStates) {
    /** The Trends tab: this week and body read together; rebuilt when the model or the loaded past days change. Null until the model is there. */
    val trends: StateFlow<TrendsUi?> = combine(state.model, state.past) { m, _ ->
        if (m == null) null else {
            val w = screens.week(null)
            val b = screens.body()
            if (w == null || b == null) null else TrendsBuilder.build(w, b, m.snapshot.date)
        }
    }.stateIn(state.scope, SharingStarted.Eagerly, null)

    private val _habitDays = MutableStateFlow<List<HabitDay>>(state.container.store.habitDays())

    /** The habits logged and what the nights after them show. Rebuilt with the model and with each answer. */
    val habits: StateFlow<HabitsUi?> = combine(state.model, _habitDays) { m, days ->
        if (m == null) null else HabitsBuilder.build(habitsInput(m, days))
    }.stateIn(state.scope, SharingStarted.Eagerly, null)

    /** Saves the habits of [date]: an empty set is "none of these", null takes the answer back. Days to come are ignored. */
    fun setHabits(date: LocalDate, habits: Set<Habit>?) {
        val today = state.model.value?.snapshot?.date ?: return
        if (date.isAfter(today)) return
        try {
            state.container.store.saveHabits(date, habits)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error.value = CHANGE_NOT_SAVED
            return
        }
        _habitDays.value = state.container.store.habitDays()
    }

    private val _weekFocus = MutableStateFlow(state.container.store.weekFocus())

    /** The focus chosen for this week, on the overview or in Your week; null with none or when it was for an earlier week. */
    val weekFocus: StateFlow<FocusTopic?> = combine(state.model, _weekFocus) { m, f ->
        f?.takeIf { m != null && it.monday == m.snapshot.date.with(DayOfWeek.MONDAY) }?.topic
    }.stateIn(state.scope, SharingStarted.Eagerly, null)

    /** Makes [topic] this week's focus; null undoes it. */
    fun setWeekFocus(topic: FocusTopic?) {
        val today = state.model.value?.snapshot?.date ?: return
        val next = topic?.let { WeekFocus(it, today.with(DayOfWeek.MONDAY)) }
        state.container.store.saveWeekFocus(next)
        _weekFocus.value = next
    }

    /** The top of Trends: the last 7 days read together. Rebuilt with the model (which every logged coffee renews) and the loaded past days. */
    val overview: StateFlow<OverviewUi?> = combine(state.model, state.past) { m, _ ->
        if (m == null) null else {
            val days = (6L downTo 0L).map { m.snapshot.date.minusDays(it) }
            val stored = state.container.store.dailyPts()
            val sleep = days.associateWith { d -> state.extras(m, d, stored).sleep?.tstMin }
            val pts = BodyBuilder.activityBars(m, state.history(m, days.first()), stored).associate { it.date to it.pts }
            val doses = state.container.store.doses(days.first().minusDays(1).atStartOfDay(m.snapshot.zone).toInstant())
            OverviewBuilder.build(overviewInput(m, sleep, pts, doses))
        }
    }.stateIn(state.scope, SharingStarted.Eagerly, null)

    /** Whether the days that followed the plan were followed by better nights and mornings. Rebuilt with the model and the loaded past days. */
    val planCheck: StateFlow<PlanCheckUi?> = combine(state.model, state.past) { m, _ ->
        if (m == null) null else {
            val first = m.snapshot.date.minusDays(PLAN_CHECK_DAYS)
            val doses = state.container.store.doses(first.minusDays(1).atStartOfDay(m.snapshot.zone).toInstant())
            PlanCheckBuilder.build(planCheckInput(m, state.container.store.dailyPts(), doses, state.container.store.plans(first)))
        }
    }.stateIn(state.scope, SharingStarted.Eagerly, null)

    /** Reads the logged habits again, after a backup has been merged in. */
    fun reloadHabits() { _habitDays.value = state.container.store.habitDays() }
}
