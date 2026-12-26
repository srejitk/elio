package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.Diag
import io.github.srejitk.elio.data.HistoryBackfill
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The one-time "Import full history" backfill and its progress; without a [historyBackfill] (tests, fakes) it does nothing. */
internal class HistoryImport(private val state: DayState, private val historyBackfill: HistoryBackfill?) {
    private val _historyBackfillRunning = MutableStateFlow(false)

    /** True while [importFullHistory] is running; drives the row's progress line and disabled state. */
    val historyBackfillRunning: StateFlow<Boolean> = _historyBackfillRunning

    private val _historyBackfillProgress = MutableStateFlow(state.container.store.historyBackfillResumePoint())

    /** The oldest date imported so far in the running (or last) backfill; null before one has run. */
    val historyBackfillProgress: StateFlow<LocalDate?> = _historyBackfillProgress

    private val _historyBackfillDone = MutableStateFlow(state.container.store.historyBackfillResumePoint() != null)

    /** True once a backfill has saved at least one resume point (not necessarily finished to the earliest date). */
    val historyBackfillStarted: StateFlow<Boolean> = _historyBackfillDone

    /** Runs the one-time Zepp history import, one chunk at a time, publishing progress as it goes. A no-op while already running. */
    fun importFullHistory() {
        val backfill = historyBackfill ?: return
        if (_historyBackfillRunning.value) return
        _historyBackfillRunning.value = true
        // the import writes past days to disk: off the main thread
        state.scope.launch(state.container.io) {
            try {
                backfill.run { d ->
                    _historyBackfillProgress.value = d
                    _historyBackfillDone.value = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // the row simply offers "Import full history" again; nothing else depends on this result
                Diag.failed("Zepp history import", e)
            } finally {
                _historyBackfillRunning.value = false
            }
        }
    }
}
