package io.github.srejitk.elio.sync

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker.Result
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.srejitk.elio.notify.Nudge
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.notify.NudgeScheduler
import io.github.srejitk.elio.notify.scheduleOne
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ZoneChangeTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val at = Instant.parse("2030-01-01T10:00:00Z")
    private fun alarms() = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms

    @Before fun setUp() = WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().build())

    @Test fun landingDropsOldRemindersAndPlansAgain() {
        NudgeScheduler.sync(app, listOf(Nudge(NudgeKind.WIND_DOWN, at, "A", "Bed by 23:00")))
        NudgeScheduler.scheduleOne(app, Nudge(NudgeKind.NAP, at.plusSeconds(60), "Nap", "n"))
        ZoneChangeReceiver().onReceive(app, Intent(Intent.ACTION_TIMEZONE_CHANGED))
        assertEquals(listOf(at.plusSeconds(60).toEpochMilli()), alarms().map { it.triggerAtMs }) // the nap the user set stays
        assertEquals(1, WorkManager.getInstance(app).getWorkInfosForUniqueWork(ZoneChangeReceiver.WORK_NAME).get().size)
    }

    @Test fun manifestReceivesTheBroadcast() {
        val found = app.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_TIMEZONE_CHANGED).setPackage(app.packageName), 0)
        assertTrue(found.any { it.activityInfo.name == ZoneChangeReceiver::class.java.name })
    }

    @Test fun replanOutcomes() = runBlocking {
        var noted = 0
        assertEquals(Result.success(), ZoneChangeWorker.replan({ noted++ }, { null }, { error("nothing to plan") }))
        assertEquals(Result.success(), ZoneChangeWorker.replan({ noted++ }, { throw SecurityException("no background access") }, {}))
        assertEquals(Result.retry(), ZoneChangeWorker.replan({ noted++ }, { throw IllegalStateException("busy") }, {}))
        assertEquals(3, noted)
    }
}
