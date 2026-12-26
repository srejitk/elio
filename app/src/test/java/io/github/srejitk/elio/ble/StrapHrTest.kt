package io.github.srejitk.elio.ble

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StrapHrTest {
    private lateinit var context: Context
    private lateinit var adapter: BluetoothAdapter

    private class CountingContext(base: Context) : ContextWrapper(base) {
        var registered = 0
        var unregistered = 0

        override fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter?): Intent? {
            registered++
            return super.registerReceiver(receiver, filter)
        }

        override fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter?, flags: Int): Intent? {
            registered++
            return super.registerReceiver(receiver, filter, flags)
        }

        override fun unregisterReceiver(receiver: BroadcastReceiver?) {
            unregistered++
            super.unregisterReceiver(receiver)
        }
    }

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        shadowOf(context as Application).grantPermissions(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
        adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
            ?: BluetoothAdapter.getDefaultAdapter()
        shadowOf(adapter).setEnabled(true)
        context.getSharedPreferences("elio_strap", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun triggerScanFailure(): Boolean {
        val scanner = adapter.bluetoothLeScanner ?: return true
        val shadow = Shadow.extract<Any>(scanner)
        val callFailed = shadow.javaClass.methods.firstOrNull { it.name == "callOnScanFailed" }
        if (callFailed != null) {
            callFailed.invoke(shadow, 1)
            return true
        }
        val callbacks = shadow.javaClass.methods
            .filter { it.name.startsWith("getScanCallback") && it.parameterCount == 0 }
            .mapNotNull { runCatching { it.invoke(shadow) }.getOrNull() }
            .flatMap { if (it is Collection<*>) it else listOf(it) }
            .filterIsInstance<ScanCallback>()
        val callback = callbacks.firstOrNull()
            ?: error("shadow=${shadow.javaClass.name} methods=${shadow.javaClass.methods.map { it.name }}")
        callback.onScanFailed(1)
        return true
    }

    @Test fun btOffThenOnStartsScan() = runTest {
        shadowOf(adapter).setEnabled(false)
        val events = mutableListOf<StrapEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            StrapHr(context).events().collect { events += it }
        }
        assertEquals(listOf(StrapEvent.Unavailable(BT_SWITCHED_OFF)), events)
        shadowOf(adapter).setEnabled(true)
        context.sendBroadcast(
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED)
                .putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON),
        )
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        assertTrue(events.contains(StrapEvent.Searching))
        job.cancelAndJoin()
    }

    @Test fun retryScansImmediately() = runTest {
        val retry = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val events = mutableListOf<StrapEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            StrapHr(context).events(retry).collect { events += it }
        }
        runCurrent()
        assertEquals(StrapEvent.Searching, events.first())
        if (!events.contains(StrapEvent.Lost)) triggerScanFailure()
        runCurrent()
        assertTrue(events.contains(StrapEvent.Lost))
        val searches = events.count { it == StrapEvent.Searching }
        retry.tryEmit(Unit)
        runCurrent()
        assertEquals(searches + 1, events.count { it == StrapEvent.Searching })
        advanceTimeBy(6_000)
        runCurrent()
        assertEquals(searches + 1, events.count { it == StrapEvent.Searching })
        job.cancelAndJoin()
    }

    @Test fun btOffMidSessionThenOnScans() = runTest {
        val events = mutableListOf<StrapEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            StrapHr(context).events().collect { events += it }
        }
        runCurrent()
        assertTrue(events.contains(StrapEvent.Searching))
        shadowOf(adapter).setEnabled(false)
        context.sendBroadcast(
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED)
                .putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF),
        )
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        assertTrue(events.contains(StrapEvent.Unavailable(BT_SWITCHED_OFF)))
        val searches = events.count { it == StrapEvent.Searching }
        shadowOf(adapter).setEnabled(true)
        context.sendBroadcast(
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED)
                .putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON),
        )
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        assertEquals(searches + 1, events.count { it == StrapEvent.Searching })
        job.cancelAndJoin()
    }

    @Test fun retryAfterDisconnectScansNow() = runTest {
        val retry = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val events = mutableListOf<StrapEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            StrapHr(context).events(retry).collect { events += it }
        }
        runCurrent()
        triggerScanFailure()
        runCurrent()
        assertTrue(events.contains(StrapEvent.Lost))
        val searches = events.count { it == StrapEvent.Searching }
        retry.tryEmit(Unit)
        runCurrent()
        assertEquals(searches + 1, events.count { it == StrapEvent.Searching })
        advanceTimeBy(6_000)
        runCurrent()
        assertEquals(searches + 1, events.count { it == StrapEvent.Searching })
        job.cancelAndJoin()
    }

    @Test fun receiverUnregisteredOnClose() = runTest {
        shadowOf(adapter).setEnabled(false)
        val counting = CountingContext(context)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            StrapHr(counting).events().collect { }
        }
        runCurrent()
        assertEquals(1, counting.registered)
        assertEquals(0, counting.unregistered)
        job.cancelAndJoin()
        assertEquals(1, counting.unregistered)
    }
}
