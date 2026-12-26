package io.github.srejitk.elio.app

import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.*
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.engine.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.time.*
import java.util.Collections

/**
 * Readiness 1.3. The app's database refuses main-thread queries, so this drives the view model the way the app does:
 * on the real main looper, a real IO dispatcher, the main-safe store in strict mode, over a database built without
 * allowMainThreadQueries. It fails on any call to a disk-only store method made on the main thread.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainThreadStoreTest {
    private val zone = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 10, 22)
    private val clock = Clock.fixed(date.atTime(10, 40).atZone(zone).toInstant(), zone)
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ElioDatabase::class.java).build()
    private val safe = MainSafeStore(RoomStore(db), strict = true)
    private val diskOnly = setOf("strapHr", "nightCache", "saveNightCache", "saveHistoricalNights", "pastDays", "savePastDays", "exportBackup", "importBackup")
    private val onMain = Collections.synchronizedList(mutableListOf<String>())
    private val store = Proxy.newProxyInstance(Store::class.java.classLoader, arrayOf(Store::class.java)) { _, m, args ->
        if (m.name in diskOnly && Looper.getMainLooper().isCurrentThread) onMain += m.name
        try { m.invoke(safe, *(args ?: emptyArray())) } catch (e: InvocationTargetException) { throw e.targetException }
    } as Store
    private val vmScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val containerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private class Health : HealthSource {
        override suspend fun available() = true
        override suspend fun hasAllPermissions() = true
        override suspend fun sleep(from: Instant, to: Instant) = emptyList<SleepRecord>()
        override suspend fun heartRate(from: Instant, to: Instant) = emptyList<HrSample>()
        override suspend fun nights(from: LocalDate, to: LocalDate, zone: ZoneId, sleep: List<SleepRecord>) = emptyList<NightSignals>()
        override suspend fun exercise(from: Instant, to: Instant) = emptyList<ActivitySession>()
        override suspend fun vo2(): Double? = null
        override suspend fun steps(date: LocalDate, zone: ZoneId): Int? = null
        override suspend fun stepsByDay(from: LocalDate, to: LocalDate, zone: ZoneId) = emptyMap<LocalDate, Int>()
        override suspend fun weightKg(): Double? = null
        override suspend fun lastZeppRecordAt(): Instant? = null
        override suspend fun writeSession(s: ActivitySession) {}
        override suspend fun writeCaffeine(d: CaffeineDose) {}
    }

    @After fun tearDown() { vmScope.cancel(); containerScope.cancel(); db.close() }

    /** Runs the main looper until [done] holds, letting IO work finish in between. */
    private fun settle(done: () -> Boolean = { true }) {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) { shadowOf(Looper.getMainLooper()).idle(); return }
            Thread.sleep(5)
        }
        throw AssertionError("timed out")
    }

    @Test fun noDiskCallRunsOnTheMainThread() {
        safe.saveProfile(Profile(40, true, 75.0))
        val c = AppContainer(store, Health(), clock, containerScope, io = Dispatchers.IO)
        val v = MainViewModel(c, {}, vmScope)
        v.refresh()
        settle { v.model.value != null && !v.syncing.value }

        v.logCoffee(80); settle()
        v.removeCoffee(CaffeineDose(clock.instant(), 80.0)); v.restoreCoffee(CaffeineDose(clock.instant(), 80.0)); settle()
        v.logWater(250); settle()
        v.editWater(WaterEntry(clock.instant(), 250), 300, clock.instant()); v.removeWater(WaterEntry(clock.instant(), 300)); settle()
        v.checkIn(4); v.answerSleepCheck(420); settle()
        assertTrue(v.startSession(Activity.WALK)); settle()
        val id = v.live.value?.session?.id
        assertNotNull(id)
        v.liveState(); v.canDeleteSession(id!!); v.after(id)
        v.pauseSession(); v.resumeSession(); v.endSession(); settle { !v.syncing.value }
        v.week(); v.body(); v.day(date); v.settings(); v.hrv(); v.vo2(); v.sleep(); v.why(); v.energy(); v.logCoffeeState()
        v.windDown(); v.stages(); v.regularity(); v.healthConnect(emptySet())
        v.loadWeek(date.minusDays(7)); v.loadRecent(); v.loadReview(); settle()
        v.changeActivity(id, Activity.RUN); settle { !v.syncing.value }
        v.saveProfile(Profile(41, true, 75.0)); v.enableWindDownReminder(); v.setTheme(ThemePref.DARK); v.setEveningReview(true)
        v.refreshOnResume(); v.refreshLocal(); settle { !v.syncing.value }
        v.deleteSession(id); settle { !v.syncing.value }

        assertEquals("disk-only store calls on the main thread", emptyList<String>(), onMain.toList())
        safe.flush()
        // and what the actions wrote reached the disk
        assertEquals(41, RoomStore(db).let { r -> java.util.concurrent.Executors.newSingleThreadExecutor().submit<Int?> { r.profile()?.age }.get() })
    }
}
