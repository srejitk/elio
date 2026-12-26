package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.PastDay
import io.github.srejitk.elio.data.Profile
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.data.WaterEntry
import io.github.srejitk.elio.engine.ActivitySession
import io.github.srejitk.elio.engine.LoadEngine
import io.github.srejitk.elio.engine.SleepRecord
import io.github.srejitk.elio.engine.Source
import io.github.srejitk.elio.engine.isEveryday
import io.github.srejitk.elio.ui.state.DayExtras
import io.github.srejitk.elio.ui.state.TodayBuilder
import io.github.srejitk.elio.ui.state.TodayMode
import io.github.srejitk.elio.ui.state.TodayState
import io.github.srejitk.elio.ui.state.Tone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

/**
 * What the parts of [MainViewModel] share: the day on screen, the profile, and the one message line. Each part reads
 * and writes these flows; the view model hands them to the UI read-only.
 */
internal class DayState(val container: AppContainer, val scope: CoroutineScope) {
    val model = MutableStateFlow<DayModel?>(null)

    val today = MutableStateFlow(cachedToday() ?: loadingToday())

    /** The saved profile, set on the same frame as a save and before any refresh. */
    val profile = MutableStateFlow(container.store.profile())

    val theme = MutableStateFlow(profile.value?.theme ?: ThemePref.SYSTEM)

    val needsFirstRun = MutableStateFlow(container.store.profile() == null)

    /** The last failure, for the UI to show once as a snackbar. */
    val error = MutableStateFlow<String?>(null)

    /** True when a refresh failed and there is still no model to show. */
    val loadFailed = MutableStateFlow(false)

    /** Past days read from Health Connect so far; grows as the Week tab pages back. */
    val past = MutableStateFlow<Map<LocalDate, PastDay>>(emptyMap())

    /** Water entries Health Connect has not taken yet; each refresh tries them again. */
    val unsyncedWater = MutableStateFlow<Set<WaterEntry>>(emptySet())

    /** Whether Health Connect answered at the last refresh. */
    @Volatile var healthAvailable = true

    /** Publishes [next] and the Today read from it. */
    fun show(next: DayModel) {
        model.value = next
        today.value = TodayBuilder.today(next, false)
    }

    fun publishProfile(p: Profile) {
        profile.value = p
        theme.value = p.theme
    }

    /** Plain words for a failed read: a refused permission has its own line; others use their own short message. */
    fun failureText(e: Exception, fallback: String): String =
        if (e is SecurityException) HC_DENIED else e.message?.takeIf { it.isNotBlank() } ?: fallback

    private fun loadingToday() = TodayState(
        TodayMode.LOADING, "", "", 0, 0, Tone.NORMAL, emptyList(), emptyList(), "", emptyList(), null, 0, null,
    )

    /**
     * Today as last published, for the current logical day: shown at once while the first refresh runs. Not used without
     * a profile, while a session is live, or when it was saved with one in progress (it would show a stale row).
     */
    private fun cachedToday(): TodayState? {
        if (container.store.profile() == null || container.session.live.value != null) return null
        val saved = container.todayCache.load() ?: return null
        val today = container.clock.instant().atZone(container.clock.zone).toLocalDate()
        return saved.state.takeIf { saved.date == logicalDay(today, emptyList(), false) && it.activeSessionId == null }
    }

    /** The day the app treats as today: the calendar date, or yesterday until the wake is recorded. */
    fun logicalDay(cal: LocalDate, records: List<SleepRecord>, useWoke: Boolean): LocalDate =
        container.publisher.logicalDay(cal, records, useWoke)

    /**
     * Sessions per day for [from]..[to] (clamped to today): Elio sessions from the store plus other apps' sessions
     * and everyday activity, from the model for today and from the loaded past days otherwise, deduped.
     */
    fun history(
        m: DayModel, from: LocalDate = m.snapshot.date.minusDays(7), to: LocalDate = m.snapshot.date,
    ): Map<LocalDate, List<ActivitySession>> {
        val today = m.snapshot.date
        val past = past.value
        return container.repository.sessionsByDay(from, if (to.isAfter(today)) today else to) { d ->
            if (d == today) m.sessions.filter { it.source != Source.ELIO || it.isEveryday } else past[d]?.sessions.orEmpty()
        }
    }

    /**
     * What the model lacks for a past [date]: its night and steps from the loaded past days, and the budget that day
     * would have had from the stored history before it (no recovery adjustment; today's comes from the model).
     */
    fun extras(m: DayModel, date: LocalDate, stored: Map<LocalDate, Int>): DayExtras {
        val p = past.value[date]
        val budget = when {
            date == m.snapshot.date -> m.budgetPts
            date.isAfter(m.snapshot.date) -> null
            else -> LoadEngine.dailyBudget(container.repository.baselinePts(date, stored), 1.0, m.snapshot.profile.defaults.startPts).first
        }
        return DayExtras(p?.sleep ?: m.sleepDays.firstOrNull { it.date == date }, p?.steps, budget)
    }

    fun findSession(m: DayModel, id: String): ActivitySession? =
        container.session.live.value?.session?.takeIf { it.id == id }
            ?: history(m).values.flatten().firstOrNull { it.id == id }
            ?: m.sessions.firstOrNull { it.id == id }
}

/** Tells the user that Health Connect refused a read. */
private const val HC_DENIED = "Elio can't read Health Connect. Allow it in Settings > Health Connect."
internal const val SESSION_NOT_REMOVED = "Couldn't remove that session. Try again."
internal const val CHANGE_NOT_SAVED = "Couldn't save that change. Try again."
