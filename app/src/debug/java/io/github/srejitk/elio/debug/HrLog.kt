package io.github.srejitk.elio.debug

import java.time.OffsetDateTime
import java.util.Locale

data class MinuteRow(
    val time: String,
    val hrLatest: Int?,
    val hrSamples: Int,
    val stepsDelta: Long?,
    val phoneBatt: Int?,
    val strapBatt: Int?,
    val bleState: String,
    val uptimeS: Long,
)

object HrCsv {
    const val HEADER = "time,kind,hr_latest,hr_samples,steps_delta,phone_batt,strap_batt,ble_state,uptime_s,event,detail"

    fun row(r: MinuteRow): String = listOf(
        r.time, "row", r.hrLatest?.toString().orEmpty(), r.hrSamples.toString(), r.stepsDelta?.toString().orEmpty(),
        r.phoneBatt?.toString().orEmpty(), r.strapBatt?.toString().orEmpty(), r.bleState, r.uptimeS.toString(), "", "",
    ).joinToString(",") { escape(it) }

    fun event(time: String, uptimeS: Long, event: String, detail: String, bleState: String): String =
        listOf(time, "event", "", "", "", "", "", bleState, uptimeS.toString(), event, detail).joinToString(",") { escape(it) }

    fun escape(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}

data class Bucket(val minuteStartMs: Long, val hrLatest: Int?, val hrSamples: Int, val stepsDelta: Long?)

class MinuteAggregator(startMs: Long) {
    private class Hr(var latest: Int, var samples: Int)

    private var nextMinute = startMs / MINUTE
    private val hr = HashMap<Long, Hr>()
    private val steps = HashMap<Long, Long>()
    private var lastCumulative: Long? = null
    private var firstStepMinute: Long? = null

    @Synchronized
    fun onBpm(bpm: Int, atMs: Long) {
        val h = hr.getOrPut((atMs / MINUTE).coerceAtLeast(nextMinute)) { Hr(bpm, 0) }
        h.latest = bpm
        h.samples++
    }

    @Synchronized
    fun onStepCounter(cumulative: Long, atMs: Long) {
        val m = (atMs / MINUTE).coerceAtLeast(nextMinute)
        val last = lastCumulative
        if (firstStepMinute == null) firstStepMinute = m
        val inc = when {
            last == null -> 0L
            cumulative < last -> cumulative
            else -> cumulative - last
        }
        lastCumulative = cumulative
        steps[m] = (steps[m] ?: 0L) + inc
    }

    @Synchronized
    fun flush(nowMs: Long): List<Bucket> {
        val current = nowMs / MINUTE
        val fillGaps = current - nextMinute <= MAX_GAP
        val out = ArrayList<Bucket>()
        for (m in nextMinute until current) {
            val h = hr.remove(m)
            val s = steps.remove(m)
            if (h == null && s == null && !fillGaps) continue
            val delta = s ?: if (firstStepMinute?.let { m >= it } == true) 0L else null
            out += Bucket(m * MINUTE, h?.latest, h?.samples ?: 0, delta)
        }
        if (current > nextMinute) nextMinute = current
        return out
    }

    private companion object {
        const val MINUTE = 60_000L
        const val MAX_GAP = 180
    }
}

class Backoff(private val initialMs: Long = 5_000, private val maxMs: Long = 300_000) {
    private var current = initialMs

    fun next(): Long = current.also { current = (current * 2).coerceAtMost(maxMs) }

    fun reset() { current = initialMs }
}

object HrSummary {
    fun summarize(lines: List<String>): String {
        val records = lines.filter { it.isNotBlank() }.drop(1).map(::parse).filter { it.size >= 11 }
        val rows = records.filter { it[1] == "row" }
        val events = records.filter { it[1] == "event" }
        if (records.isEmpty()) return "no data"
        val out = ArrayList<String>()
        out += "first=${records.first()[0]} last=${records.last()[0]}"
        out += "rows=${rows.size} events=${events.size}"
        if (rows.isNotEmpty()) {
            val withHr = rows.count { (it[3].toIntOrNull() ?: 0) > 0 }
            val connected = rows.count { it[7] == "connected" }
            out += "minutes_with_hr=$withHr (${pct(withHr, rows.size)}%)"
            out += "minutes_connected=$connected (${pct(connected, rows.size)}%)"
        }
        events.groupingBy { it[9] }.eachCount().forEach { (n, c) -> out += "event $n=$c" }
        events.filter { it[9] == "restart_after_kill" || it[9] == "service_start" }.forEach { out += "${it[9]} ${it[0]} ${it[10]}" }
        val rowTimes = rows.mapNotNull { runCatching { OffsetDateTime.parse(it[0]) }.getOrNull() }
        val gap = rowTimes.zipWithNext { a, b -> java.time.Duration.between(a, b).toMinutes() }.maxOrNull()
        if (gap != null) out += "largest_gap_min=$gap"
        val phone = rows.mapNotNull { it[5].toIntOrNull() }
        if (phone.isNotEmpty()) out += "phone_batt ${phone.first()} -> ${phone.last()}"
        val strap = rows.filter { it[6].toIntOrNull() != null }
        if (strap.isNotEmpty()) {
            val first = strap.first()[6].toInt()
            val last = strap.last()[6].toInt()
            val t0 = runCatching { OffsetDateTime.parse(strap.first()[0]) }.getOrNull()
            val t1 = runCatching { OffsetDateTime.parse(strap.last()[0]) }.getOrNull()
            val hours = if (t0 != null && t1 != null) java.time.Duration.between(t0, t1).seconds / 3600.0 else 0.0
            val rate = if (hours > 0) String.format(Locale.US, "%.1f", (first - last) / hours * 24) else "na"
            out += "strap_batt $first -> $last drop=${first - last} per_24h=$rate"
        } else out += "strap_batt none"
        events.lastOrNull { it[9] == "battery_exempt" }?.let { out += "battery_exempt ${it[10]}" }
        return out.joinToString("\n")
    }

    private fun pct(n: Int, total: Int) = if (total == 0) 0 else n * 100 / total

    private fun parse(line: String): List<String> {
        val fields = ArrayList<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                quoted && c == '"' && line.getOrNull(i + 1) == '"' -> { sb.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> { fields += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        fields += sb.toString()
        return fields
    }
}
