package io.github.srejitk.elio.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface StrapEvent {
    data object Searching : StrapEvent
    data class Connected(val name: String) : StrapEvent
    data class Bpm(val bpm: Int) : StrapEvent
    data object Lost : StrapEvent

    /** The strap cannot be searched for at all (no permission, no Bluetooth, Bluetooth off); [reason] is plain words for the user. */
    data class Unavailable(val reason: String) : StrapEvent
}

internal const val NO_BT_PERMISSION = "Bluetooth is off for Elio, so no heart rate. Allow it in Settings."
internal const val NO_BT_ADAPTER = "This phone has no Bluetooth, so no heart rate from the strap."
internal const val BT_SWITCHED_OFF = "Bluetooth is off. Turn it on to see your heart rate."

/** Why a strap search cannot even start, in plain words; null when it can. */
internal fun strapProblem(hasPermission: Boolean, hasAdapter: Boolean, adapterOn: Boolean): String? = when {
    !hasPermission -> NO_BT_PERMISSION
    !hasAdapter -> NO_BT_ADAPTER
    !adapterOn -> BT_SWITCHED_OFF
    else -> null
}

class StrapHr(private val context: Context) {
    private val prefs = context.getSharedPreferences("elio_strap", Context.MODE_PRIVATE)

    private fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 31 || (context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)

    @SuppressLint("MissingPermission")
    fun events(retry: Flow<Unit> = emptyFlow()): Flow<StrapEvent> = callbackFlow {
        val adapter: BluetoothAdapter? = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        val problem = strapProblem(hasPermission(), adapter != null, adapter?.isEnabled == true)
        if (adapter == null || (problem != null && problem != BT_SWITCHED_OFF)) {
            trySend(StrapEvent.Unavailable(problem ?: NO_BT_ADAPTER))
            awaitClose { }
            return@callbackFlow
        }
        var gatt: BluetoothGatt? = null
        var scanCb: ScanCallback? = null
        var retryJob: Job? = null
        var connected = false

        fun stopScan() {
            scanCb?.let { runCatching { adapter.bluetoothLeScanner?.stopScan(it) } }
            scanCb = null
        }

        lateinit var connect: (BluetoothDevice) -> Unit
        lateinit var begin: () -> Unit

        fun lost() {
            trySend(StrapEvent.Lost)
            connected = false
            stopScan()
            gatt?.let { runCatching { it.close() } }
            gatt = null
            retryJob?.cancel()
            retryJob = launch { delay(RETRY_MS); begin() }
        }

        val gattCb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
                else if (newState == BluetoothProfile.STATE_DISCONNECTED) { g.close(); if (gatt === g) lost() }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                val ch = g.getService(HR_SERVICE)?.getCharacteristic(HR_CHAR)
                if (ch == null) { g.disconnect(); return }
                g.setCharacteristicNotification(ch, true)
                val d = ch.getDescriptor(CCCD)
                if (d == null) { g.disconnect(); return }
                if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                else {
                    @Suppress("DEPRECATION")
                    d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(d)
                }
                connected = true
                trySend(StrapEvent.Connected(g.device.name ?: "Strap"))
            }

            @Deprecated("API 33")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                @Suppress("DEPRECATION")
                HrParser.parse(c.value ?: return)?.let { trySend(StrapEvent.Bpm(it)) }
            }

            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
                HrParser.parse(value)?.let { trySend(StrapEvent.Bpm(it)) }
            }
        }

        connect = { dev ->
            prefs.edit().putString("address", dev.address).apply()
            gatt = dev.connectGatt(context, false, gattCb, BluetoothDevice.TRANSPORT_LE)
        }

        begin = {
            trySend(StrapEvent.Searching)
            val saved = prefs.getString("address", null)
            val known = saved?.let { runCatching { adapter.getRemoteDevice(it) }.getOrNull() }
            if (known != null) connect(known)
            else {
                val cb = object : ScanCallback() {
                    override fun onScanResult(callbackType: Int, result: ScanResult) {
                        if (scanCb == null) return // ignore queued duplicate results
                        stopScan(); connect(result.device)
                    }
                    override fun onScanFailed(errorCode: Int) { scanCb = null; lost() }
                }
                scanCb = cb
                val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(HR_SERVICE)).build()
                val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
                val scanner = adapter.bluetoothLeScanner
                if (scanner == null) lost() else scanner.startScan(listOf(filter), settings, cb)
            }
        }
        val btReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_OFF -> {
                        retryJob?.cancel()
                        retryJob = null
                        stopScan()
                        gatt?.let { runCatching { it.close() } }
                        gatt = null
                        connected = false
                        trySend(StrapEvent.Unavailable(BT_SWITCHED_OFF))
                    }
                    BluetoothAdapter.STATE_ON -> {
                        if (!connected && gatt == null && scanCb == null) begin()
                    }
                }
            }
        }

        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(btReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(btReceiver, filter)

        launch {
            retry.collect {
                if (connected || gatt != null || scanCb != null || !adapter.isEnabled) return@collect
                retryJob?.cancel()
                retryJob = null
                begin()
            }
        }

        if (adapter.isEnabled) {
            begin()
        } else {
            trySend(StrapEvent.Unavailable(BT_SWITCHED_OFF))
        }

        awaitClose {
            retryJob?.cancel()
            runCatching { context.unregisterReceiver(btReceiver) }
            stopScan()
            gatt?.let { runCatching { it.disconnect(); it.close() } }
            gatt = null
        }
    }

    private companion object {
        const val RETRY_MS = 5_000L
        val HR_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_CHAR: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
