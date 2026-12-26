package io.github.srejitk.elio.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class HrLogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "io.github.srejitk.elio.DEBUG_HRLOG_START" -> try {
                HrLogService.start(context)
            } catch (e: Exception) {
                Log.w("ElioHrLog", "start refused: $e")
                HrLogFile.append(context, HrCsv.event(HrLogFile.iso(System.currentTimeMillis()), 0, "start_refused", e.toString(), "na"))
            }
            "io.github.srejitk.elio.DEBUG_HRLOG_STOP" -> HrLogService.stop(context)
            "io.github.srejitk.elio.DEBUG_HRLOG" -> {
                val pending = goAsync()
                val app = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val f = HrLogFile.file(app)
                        val summary = HrSummary.summarize(if (f.exists()) f.readLines() else emptyList())
                        File(app.filesDir, "hrlog-summary.txt").writeText(summary + "\n")
                        summary.lines().forEach { Log.i("ElioHrLog", it) }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
