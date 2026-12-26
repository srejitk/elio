package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.data.DayRepository
import io.github.srejitk.elio.data.Store
import io.github.srejitk.elio.engine.DayClock
import io.github.srejitk.elio.engine.Defaults
import io.github.srejitk.elio.engine.SleepProcessor
import io.github.srejitk.elio.engine.SleepRecord
import io.github.srejitk.elio.ui.state.TodayBuilder
import java.time.Clock
import java.time.LocalDate

/**
 * The day the app treats as today, and a Health Connect read of it published to the Today cache without the UI:
 * for the background sync, so the widget and the "Last night is in" notice are current when the app is not open.
 */
class TodayPublisher(
    private val repository: DayRepository,
    private val store: Store,
    private val clock: Clock,
    private val cache: TodayCache,
) {
    /** The day the app treats as today: the calendar date, or yesterday until the wake is recorded. */
    fun logicalDay(cal: LocalDate, records: List<SleepRecord>, useWoke: Boolean): LocalDate {
        val zone = clock.zone
        val days = SleepProcessor.days(records, zone)
        val woke = useWoke && days.any { it.date == cal && it.main != null }
        val p = store.profile()
        val target = p?.targetWake ?: SleepProcessor.wakeTarget(days, zone, (p?.defaults ?: Defaults.GENERAL).wake)
        return DayClock.logicalDate(clock.instant(), zone, target, woke)
    }

    /** The logical day with no sleep known: what a cached Today must be for to be shown at once. */
    fun cachedDay(): LocalDate = logicalDay(clock.instant().atZone(clock.zone).toLocalDate(), emptyList(), false)

    /** Reads Health Connect, builds today's model and saves its Today to the cache. Null without a profile or Health Connect. */
    suspend fun publish(): DayModel? {
        val today = clock.instant().atZone(clock.zone).toLocalDate()
        val window = repository.sleepWindow(today.minusDays(1)) ?: return null
        val day = logicalDay(today, repository.sleepFor(today, window), true)
        val snap = repository.snapshot(day, window)?.let(repository::withDetectedMissedNight) ?: return null
        val model = DayModelFactory.build(snap)
        cache.save(day, TodayBuilder.today(model, false))
        repository.keepPlan(model)
        return model
    }
}
