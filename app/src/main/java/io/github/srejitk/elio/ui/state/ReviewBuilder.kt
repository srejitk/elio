package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.Moment
import io.github.srejitk.elio.engine.MomentKind
import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.engine.MomentLabelRecord
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ReviewBuilder {
    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val dateLineFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private const val STALE_MINUTES = 60L

    fun review(moments: List<Moment>, labels: List<MomentLabelRecord>, newest: Instant?, now: Instant, zone: ZoneId): ReviewState {
        fun hm(i: Instant) = i.atZone(zone).format(hm)
        fun span(s: Instant, e: Instant) = "${hm(s)}–${hm(e)}"
        fun overlaps(a: Instant, b: Instant, c: Instant, d: Instant) = a < d && c < b

        val stale = newest == null || Duration.between(newest, now).toMinutes() >= STALE_MINUTES
        val sync = if (stale) {
            "Open Zepp so today's moments are complete." + (newest?.let { " Newest reading ${hm(it)}." } ?: "")
        } else {
            null
        }

        val shownLabels = labels.filter { it.label != MomentLabel.PRIVATE && it.label != MomentLabel.IGNORE }
        val free = moments.filter { m -> labels.none { overlaps(m.start, m.end, it.start, it.end) } }

        val labelled = shownLabels.map { r ->
            val src = moments.firstOrNull { overlaps(it.start, it.end, r.start, r.end) }
            MomentUi(r.start.epochSecond.toString(), span(r.start, r.end), r.kind, title(r.kind), src?.let(::detail).orEmpty(), r.label) to r.start
        }
        val derived = free.map { m ->
            MomentUi(m.start.epochSecond.toString(), span(m.start, m.end), m.kind, title(m.kind), detail(m), null) to m.start
        }
        val rows = (labelled + derived).sortedBy { it.second }.map { it.first }
        val priv = labels.count { it.label == MomentLabel.PRIVATE }
        return ReviewState(sync, rows, priv, if (rows.isEmpty() && priv == 0) "No moments yet today." else null, now.atZone(zone).format(dateLineFmt))
    }

    private fun title(k: MomentKind) = when (k) {
        MomentKind.ACTIVE -> "Active"
        MomentKind.MOVING -> "On the move"
        MomentKind.STILL -> "Still, heart up"
    }

    private fun detail(m: Moment) = "${String.format(Locale.ENGLISH, "%,d", m.steps)} steps · avg ${m.avgBpm} bpm"
}
