package io.github.srejitk.elio.debug

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Debug only: one line per call saying how stale the newest Zepp heart rate and steps are. Never throws. */
object FreshnessProbe {
    suspend fun record(context: Context, source: String) {
        try {
            val now = Instant.now()
            val f = linkedMapOf<String, String>()
            f["ts"] = ZonedDateTime.now(ZoneId.systemDefault()).toOffsetDateTime().toString()
            f["src"] = source
            f["visible"] = try {
                val st = ActivityManager.RunningAppProcessInfo().also { ActivityManager.getMyMemoryState(it) }
                (st.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE).toString()
            } catch (_: Exception) { "?" }
            var result = "OK"
            try {
                val client = HealthConnectClient.getOrCreate(context)
                f["bgGranted"] = (HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in
                    client.permissionController.getGrantedPermissions()).toString()
                val from = now.minus(Duration.ofHours(24))
                val range = TimeRangeFilter.between(from, now.plusSeconds(60))
                val hr = client.readRecords(ReadRecordsRequest(
                    HeartRateRecord::class, range, setOf(DataOrigin("com.huami.watch.hmwatchmanager")),
                    ascendingOrder = false, pageSize = 1,
                )).records.firstOrNull()
                val sample = hr?.samples?.lastOrNull()?.time
                val hrWritten = hr?.metadata?.lastModifiedTime
                f["hrSample"] = sample?.toString() ?: "none"
                f["hrWritten"] = hrWritten?.toString() ?: "none"
                f["hrLagMin"] = sample?.let { Duration.between(it, now).toMinutes().toString() } ?: "na"
                f["hrWriteLagMin"] = if (sample != null && hrWritten != null) Duration.between(sample, hrWritten).toMinutes().toString() else "na"
                val st = client.readRecords(ReadRecordsRequest(
                    StepsRecord::class, range, emptySet(), ascendingOrder = false, pageSize = 1,
                )).records.firstOrNull()
                f["stepsEnd"] = st?.endTime?.toString() ?: "none"
                f["stepsOrigin"] = st?.metadata?.dataOrigin?.packageName ?: "none"
                f["stepsWritten"] = st?.metadata?.lastModifiedTime?.toString() ?: "none"
                f["stepsLagMin"] = st?.let { Duration.between(it.endTime, now).toMinutes().toString() } ?: "na"
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                result = "DENIED"
            } catch (e: Exception) {
                result = "ERROR:${e.javaClass.simpleName}"
            }
            f["result"] = result
            val line = f.entries.joinToString(" ") { "${it.key}=${it.value}" }
            Log.i("ElioFresh", line)
            File(context.filesDir, "eliofresh.log").appendText(line + "\n")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) { }
    }
}
