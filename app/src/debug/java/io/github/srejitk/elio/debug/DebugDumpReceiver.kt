package io.github.srejitk.elio.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import io.github.srejitk.elio.app.ElioApp
import io.github.srejitk.elio.data.DayModelFactory
import io.github.srejitk.elio.engine.EverydayEngine
import io.github.srejitk.elio.engine.isEveryday
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Debug only, read-only: `adb shell am broadcast -n <pkg>/io.github.srejitk.elio.debug.DebugDumpReceiver -a io.github.srejitk.elio.DEBUG_DUMP`. */
class DebugDumpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "io.github.srejitk.elio.DEBUG_SYNC") {
            // a one-off run of the real worker, since a forced periodic job is pushed back by WorkManager
            androidx.work.WorkManager.getInstance(context).enqueue(
                androidx.work.OneTimeWorkRequestBuilder<io.github.srejitk.elio.sync.SyncWorker>().build(),
            )
            Log.i("ElioDump", "enqueued one-off SyncWorker")
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val out = StringBuilder()
            try { dump(context.applicationContext, out) } catch (e: Throwable) { out.appendLine("ERROR ${e.javaClass.name}: ${e.message}") }
            try {
                File(context.filesDir, "eliodump.txt").writeText(out.toString())
                out.lineSequence().forEach { Log.i("ElioDump", it) }
            } finally { pending.finish() }
        }
    }

    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val full = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")
    private val hms = DateTimeFormatter.ofPattern("HH:mm:ss")
    private fun Instant.l(f: DateTimeFormatter = full) = f.format(atZone(zone))

    private suspend fun dump(ctx: Context, o: StringBuilder) {
        val client = HealthConnectClient.getOrCreate(ctx)
        val now = Instant.now()
        o.appendLine("== now ${now.l()} ==")

        // 1. steps, last 3 days, all origins
        o.appendLine("== STEPS last 3 days ==")
        val steps = readAll(client, StepsRecord::class, now.minus(Duration.ofDays(3)), now.plusSeconds(60), emptySet())
        steps.sortedBy { it.startTime }.forEach {
            o.appendLine("${it.startTime.l()} -> ${it.endTime.l()} dur=${Duration.between(it.startTime, it.endTime).seconds}s count=${it.count} origin=${it.metadata.dataOrigin.packageName} modified=${it.metadata.lastModifiedTime.l()}")
        }
        o.appendLine("-- per origin --")
        steps.groupBy { it.metadata.dataOrigin.packageName }.forEach { (origin, rs) ->
            val d = rs.map { Duration.between(it.startTime, it.endTime).seconds }.sorted()
            o.appendLine("$origin records=${d.size} min=${d.first()}s median=${d[d.size / 2]}s max=${d.last()}s le60s=${d.count { it <= 60 }} ge1h=${d.count { it >= 3600 }}")
        }

        // 2. Zepp HR, last 24h
        o.appendLine("== ZEPP HR last 24h ==")
        val hr = readAll(client, HeartRateRecord::class, now.minus(Duration.ofHours(24)), now.plusSeconds(60),
            setOf(DataOrigin("com.huami.watch.hmwatchmanager"))).sortedBy { it.metadata.lastModifiedTime }
        hr.forEach {
            o.appendLine("${it.startTime.l()} -> ${it.endTime.l()} samples=${it.samples.size} modified=${it.metadata.lastModifiedTime.l()}")
        }
        o.appendLine("-- lastModified clusters (within 2 min) --")
        val clusters = mutableListOf<MutableList<HeartRateRecord>>()
        hr.forEach { r ->
            val c = clusters.lastOrNull()
            if (c != null && Duration.between(c.last().metadata.lastModifiedTime, r.metadata.lastModifiedTime) <= Duration.ofMinutes(2)) c += r
            else clusters += mutableListOf(r)
        }
        clusters.forEach { c ->
            val newest = c.mapNotNull { it.samples.lastOrNull()?.time }.maxOrNull()
            o.appendLine("modified=${c.first().metadata.lastModifiedTime.l()} records=${c.size} newestSample=${newest?.l()}")
        }

        // 3. today's everyday bouts, through the same repository and factory the app uses
        o.appendLine("== EVERYDAY BOUTS today ==")
        val container = (ctx as android.content.Context).let { (it.applicationContext as ElioApp).container }
        val today = container.clock.instant().atZone(container.clock.zone).toLocalDate()
        val snap = container.repository.snapshot(today)
        if (snap == null) { o.appendLine("no snapshot"); return }
        val p = DayModelFactory.hrParams(snap.nights, snap.hrToday, snap.profile)
        val recorded = snap.sessions.map { DayModelFactory.score(it, snap.hrToday, p, snap.now) }
        val busy = recorded.filter { !it.isEveryday }.map { it.start to (it.end ?: snap.now) }
        val bouts = EverydayEngine.bouts(snap.hrToday, p, busy)
        o.appendLine("hrSamples=${snap.hrToday.size} busy=${busy.size}")
        bouts.forEach {
            o.appendLine("${it.start.l(hms)} -> ${it.end.l(hms)} min=${Duration.between(it.start, it.end).toMinutes()} activeSec=${it.activeSec} zones=${it.zoneSeconds} pts=${it.pts}")
        }
        o.appendLine("total bouts=${bouts.size} activeSec=${bouts.sumOf { it.activeSec }} pts=${bouts.sumOf { it.pts }}")
    }

    private suspend fun <T : androidx.health.connect.client.records.Record> readAll(
        client: HealthConnectClient, k: kotlin.reflect.KClass<T>, from: Instant, to: Instant, origins: Set<DataOrigin>,
    ): List<T> {
        val all = mutableListOf<T>()
        var token: String? = null
        do {
            val r = client.readRecords(ReadRecordsRequest(k, TimeRangeFilter.between(from, to), origins, pageSize = 1000, pageToken = token))
            all += r.records
            token = r.pageToken?.takeIf { it.isNotEmpty() }
        } while (token != null)
        return all
    }
}
