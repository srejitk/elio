package io.github.srejitk.elio.ble

/** One finished minute: [minuteMs] is the minute's start, [bpm] the rounded average of [samples] readings. */
data class MinuteHr(val minuteMs: Long, val bpm: Int, val samples: Int)

/**
 * Averages the strap's once-a-second readings into minutes. [add] and [flush] return the minutes that are
 * finished, never the one still filling, so a minute is written once and complete.
 */
class MinuteBucketer {
    private var minute = -1L
    private var sum = 0L
    private var count = 0

    fun add(bpm: Int, atMs: Long): List<MinuteHr> {
        val m = atMs - atMs % MINUTE_MS
        val done = if (m != minute) closeCurrent() else emptyList()
        if (m != minute) { minute = m; sum = 0; count = 0 }
        sum += bpm; count++
        return done
    }

    /** Minutes that ended before [nowMs]; call on a timer so a dropped strap still gets its last minute written. */
    fun flush(nowMs: Long): List<MinuteHr> =
        if (minute >= 0 && nowMs - nowMs % MINUTE_MS > minute) closeCurrent().also { minute = -1L } else emptyList()

    private fun closeCurrent(): List<MinuteHr> =
        if (minute >= 0 && count > 0) listOf(MinuteHr(minute, Math.round(sum.toDouble() / count).toInt(), count)) else emptyList()

    companion object { const val MINUTE_MS = 60_000L }
}
