package io.github.srejitk.elio.app

import io.github.srejitk.elio.data.LiveSnapshot
import io.github.srejitk.elio.engine.HrSample
import java.time.Instant

/**
 * One live session's heart rate: a bar per [BAR_SEC] of active time over the last [KEEP] bars (5 min), with the
 * session's average and peak. Zero readings and readings with the strap lost add nothing.
 */
internal class HrBuffer {
    class Session {
        private val bars = ArrayDeque<Int>()
        private val raw = ArrayList<Pair<Long, Int>>()
        private var lastBarSec: Long? = null
        private var sum = 0L
        private var n = 0
        private var top = 0

        fun add(elapsedSec: Long, bpm: Int) {
            if (bpm <= 0) return
            sum += bpm; n++; top = maxOf(top, bpm)
            if (raw.size < RAW_CAP) raw += elapsedSec to bpm
            val last = lastBarSec
            if (last == null || elapsedSec - last >= BAR_SEC) {
                bars.addLast(bpm); lastBarSec = elapsedSec
                while (bars.size > KEEP) bars.removeFirst()
            }
        }
        fun bars(): List<Int> = bars.toList()
        fun avg(): Int? = if (n == 0) null else Math.round(sum.toDouble() / n).toInt()
        fun peak(): Int? = top.takeIf { it > 0 }
        fun timedSamples(start: Instant): List<HrSample> = raw.map { HrSample(start.plusSeconds(it.first), it.second) }
    }

    private var id: String? = null
    private var cur = Session()

    fun forSession(sessionId: String): Session? = if (id == sessionId) cur else null

    fun accept(l: LiveSnapshot?) {
        if (l == null) return
        if (id != l.session.id) { id = l.session.id; cur = Session() }
        val bpm = l.bpm ?: return
        if (l.strapConnected && !l.paused) cur.add(l.elapsedSec, bpm)
    }

    companion object { const val BAR_SEC = 5; const val KEEP = 60; const val RAW_CAP = 7200 }
}
