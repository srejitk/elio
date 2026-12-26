package io.github.srejitk.elio.app

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * The meditation sit: how long it is, how much is left, and whether it was stopped before the end. Saved across
 * rotation. [hrStart] is the first heart rate seen while the sit ran.
 */
@Stable
class MeditationTimer(total: Int = 600, left: Int = total, running: Boolean = false, ended: Boolean = false, hrStart: Int? = null) {
    var total by mutableIntStateOf(total)
    var left by mutableIntStateOf(left)
    var running by mutableStateOf(running)

    /** True once "End early" stopped the sit; [left] keeps what remained. */
    var ended by mutableStateOf(ended)
    var hrStart by mutableStateOf(hrStart)

    /** A fresh sit, not yet running. */
    fun reset() {
        left = total
        running = false
        ended = false
        hrStart = null
    }

    fun endEarly() {
        running = false
        ended = true
    }

    /** Keeps the first heart rate seen while running as the starting one. */
    fun noteHr(bpm: Int?) {
        if (running && hrStart == null && bpm != null) hrStart = bpm
    }

    /**
     * Counts [left] down against a deadline on [nowMs], so a slow frame or a late wake-up cannot make it drift.
     * Returns true when the sit ran to its end, false when it was stopped or was not running.
     */
    suspend fun tick(nowMs: () -> Long = SystemClock::elapsedRealtime, stepMs: Long = 250): Boolean {
        if (!running) return false
        val deadline = nowMs() + left * 1000L
        while (running && left > 0) {
            delay(stepMs)
            // round up: 0.4 s to go still reads one second
            left = ((deadline - nowMs() + 999) / 1000).toInt().coerceIn(0, left)
        }
        val finished = running && left == 0
        running = false
        return finished
    }

    companion object {
        val Saver: Saver<MeditationTimer, Any> = listSaver(
            save = { listOf(it.total, it.left, it.running, it.ended, it.hrStart ?: -1) },
            restore = { MeditationTimer(it[0] as Int, it[1] as Int, it[2] as Boolean, it[3] as Boolean, (it[4] as Int).takeIf { v -> v >= 0 }) },
        )
    }
}

@Composable
fun rememberMeditationTimer(): MeditationTimer = rememberSaveable(saver = MeditationTimer.Saver) { MeditationTimer() }
