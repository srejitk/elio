package io.github.srejitk.elio.debug

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import io.github.srejitk.elio.ble.StrapEvent
import io.github.srejitk.elio.ble.StrapHr
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

object HrLogFile {
    private const val TAG = "ElioHrLog"
    private val lock = Any()

    fun iso(ms: Long): String = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun file(ctx: Context) = File(ctx.filesDir, "hrlog.csv")

    fun prefs(ctx: Context) = ctx.getSharedPreferences("elio_hrlog", Context.MODE_PRIVATE)

    fun append(ctx: Context, line: String) {
        synchronized(lock) {
            val f = file(ctx)
            runCatching {
                val fresh = !f.exists() || f.length() == 0L
                f.appendText((if (fresh) HrCsv.HEADER + "\n" else "") + line + "\n")
                prefs(ctx).edit().putLong("lastWriteMs", System.currentTimeMillis()).apply()
            }.onFailure { Log.w(TAG, "write failed: $it") }
        }
        Log.i(TAG, line)
    }
}

class HrLogService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val startElapsed = SystemClock.elapsedRealtime()
    private val prefs by lazy { HrLogFile.prefs(this) }
    private val aggregator = MinuteAggregator(System.currentTimeMillis())
    private val backoff = Backoff()
    private var started = false

    @Volatile private var bleState = "searching"

    @Volatile private var latestHr: Int? = null

    @Volatile private var strapBatt: Int? = null

    @Volatile private var lastEventState: String? = null
    private var stepListener: SensorEventListener? = null

    private fun uptimeS() = (SystemClock.elapsedRealtime() - startElapsed) / 1000

    private fun logEvent(event: String, detail: String = "") =
        HrLogFile.append(this, HrCsv.event(HrLogFile.iso(System.currentTimeMillis()), uptimeS(), event, detail, bleState))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_STICKY
        started = true
        val channel = NotificationChannel(CHANNEL, "Elio HR log", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val wasRunning = prefs.getBoolean("running", false)
        val gap = prefs.getLong("lastWriteMs", 0L).takeIf { it > 0 }?.let { (System.currentTimeMillis() - it) / 1000 }
        if (!goForeground()) { started = false; stopSelf(); return START_NOT_STICKY }
        prefs.edit().putBoolean("running", true).apply()
        logEvent("service_start", "restart=$wasRunning gap_s=${gap ?: "na"}")
        if (wasRunning) logEvent("restart_after_kill", "gap_s=${gap ?: "na"}${lastExitReason()}")
        logEvent("perm", "activity_recognition=${granted(Manifest.permission.ACTIVITY_RECOGNITION)} " +
            "bluetooth_connect=${granted(Manifest.permission.BLUETOOTH_CONNECT)} sdk=${Build.VERSION.SDK_INT}")
        logExempt()
        startSteps()
        scope.launch { strapLoop() }
        scope.launch { ticker() }
        scope.launch { while (true) { delay(60 * 60_000L); logExempt() } }
        return START_STICKY
    }

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun goForeground(): Boolean {
        fun attempt(type: Int): Throwable? = runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, notification(), type)
            else startForeground(NOTIF_ID, notification())
        }.exceptionOrNull()

        if (Build.VERSION.SDK_INT >= 34) {
            val health = attempt(ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH) ?: return true
            logEvent("fgs_health_failed", "${health.javaClass.name}: ${health.message}")
        }
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        if (attempt(type) == null) return true
        logEvent("fgs_failed")
        return false
    }

    private fun notification(): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle("Elio HR log (debug)")
            .setContentText("$bleState, HR ${latestHr ?: "-"}")
            .setOngoing(true)
            .build()

    private fun refreshNotification() =
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification()) }

    private fun lastExitReason(): String {
        if (Build.VERSION.SDK_INT < 30) return ""
        return runCatching {
            val r = getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()
                ?: return " exit=none"
            " exit=${r.reason} desc=${r.description} at=${HrLogFile.iso(r.timestamp)}"
        }.getOrElse { " exit_error=$it" }
    }

    private fun logExempt() = logEvent("battery_exempt", getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName).toString())

    private fun setState(state: String, event: String, detail: String = "") {
        bleState = state
        if (lastEventState != state) { lastEventState = state; logEvent(event, detail) }
        refreshNotification()
    }

    private suspend fun strapLoop() {
        while (true) {
            val job = scope.launch {
                StrapHr(this@HrLogService).events().collect { e ->
                    when (e) {
                        StrapEvent.Searching -> setState("searching", "ble_searching")
                        is StrapEvent.Connected -> {
                            val changed = lastEventState != "connected"
                            setState("connected", "ble_connected", e.name)
                            if (changed) scope.launch { delay(30_000); readStrapBattery() }
                        }
                        is StrapEvent.Bpm -> {
                            if (bleState != "connected") setState("connected", "ble_connected")
                            backoff.reset()
                            latestHr = e.bpm
                            aggregator.onBpm(e.bpm, System.currentTimeMillis())
                            writeBuckets()
                        }
                        StrapEvent.Lost -> { setState("lost", "ble_lost"); cancelCollection() }
                        is StrapEvent.Unavailable -> { setState("unavailable", "ble_unavailable", e.reason); cancelCollection() }
                    }
                }
            }
            job.join()
            if (bleState == "lost" || bleState == "unavailable") {
                val ms = backoff.next()
                logEvent("ble_backoff", "ms=$ms")
                delay(ms)
            }
        }
    }

    private suspend fun cancelCollection() = currentCoroutineContext().cancel()

    private suspend fun ticker() {
        launchBatteryPoll()
        while (true) {
            val now = System.currentTimeMillis()
            delay(60_000 - now % 60_000 + 1_000)
            writeBuckets()
        }
    }

    private fun launchBatteryPoll() = scope.launch {
        while (true) {
            delay(15 * 60_000L)
            if (bleState == "connected") readStrapBattery()
        }
    }

    private fun writeBuckets() {
        val now = System.currentTimeMillis()
        val buckets = synchronized(aggregator) { aggregator.flush(now) }
        val last = prefs.getLong("lastWriteMs", now)
        if (buckets.isEmpty()) {
            if (now - last > 3 * 60_000L) logEvent("gap", "s=${(now - last) / 1000}")
            return
        }
        val phone = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
        for (b in buckets) {
            HrLogFile.append(this, HrCsv.row(MinuteRow(HrLogFile.iso(b.minuteStartMs), b.hrLatest, b.hrSamples, b.stepsDelta, phone, strapBatt, bleState, uptimeS())))
        }
    }

    @SuppressLint("MissingPermission")
    private fun startSteps() {
        val sm = getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        when {
            sensor == null -> logEvent("steps_unavailable", "no sensor")
            !granted(Manifest.permission.ACTIVITY_RECOGNITION) -> logEvent("steps_unavailable", "no ACTIVITY_RECOGNITION permission")
            else -> {
                val l = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) = aggregator.onStepCounter(event.values[0].toLong(), System.currentTimeMillis())
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                stepListener = l
                if (!sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL, 60_000_000)) logEvent("steps_unavailable", "register failed")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun readStrapBattery() {
        var gatt: BluetoothGatt? = null
        val result = CompletableDeferred<String>()
        val outcome = runCatching {
            val addr = getSharedPreferences("elio_strap", MODE_PRIVATE).getString("address", null) ?: return@runCatching "unavailable reason=no address"
            val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
            val cb = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
                    else if (newState == BluetoothProfile.STATE_DISCONNECTED) result.complete("unavailable reason=disconnected status=$status")
                }

                override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                    val ch = g.getService(BATTERY_SERVICE)?.getCharacteristic(BATTERY_LEVEL)
                    if (ch == null) result.complete("unavailable reason=no service") else if (!g.readCharacteristic(ch)) result.complete("unavailable reason=read refused")
                }

                @Deprecated("API 33")
                override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                    @Suppress("DEPRECATION")
                    done(c.value, status)
                }

                override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) = done(value, status)

                private fun done(value: ByteArray?, status: Int) {
                    val pct = value?.firstOrNull()?.toInt()?.and(0xFF)
                    result.complete(if (status == BluetoothGatt.GATT_SUCCESS && pct != null) { strapBatt = pct; "pct=$pct" } else "unavailable reason=read status=$status")
                }
            }
            gatt = adapter.getRemoteDevice(addr).connectGatt(this, false, cb, BluetoothDevice.TRANSPORT_LE)
            withTimeoutOrNull(20_000) { result.await() } ?: "unavailable reason=timeout"
        }.getOrElse { "unavailable reason=${it.javaClass.simpleName}" }
        runCatching { gatt?.disconnect(); gatt?.close() }
        logEvent("strap_batt", outcome)
    }

    override fun onTaskRemoved(rootIntent: Intent?) = logEvent("task_removed")

    override fun onTrimMemory(level: Int) = logEvent("trim_memory", "level=$level")

    override fun onLowMemory() = logEvent("trim_memory", "level=low_memory")

    override fun onDestroy() {
        if (started) {
            logEvent("service_stop")
            prefs.edit().putBoolean("running", false).apply()
        }
        stepListener?.let { getSystemService(SensorManager::class.java).unregisterListener(it) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "hrlog"
        private const val NOTIF_ID = 4242
        private val BATTERY_SERVICE: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        private val BATTERY_LEVEL: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

        fun start(ctx: Context) { ctx.startForegroundService(Intent(ctx, HrLogService::class.java)) }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, HrLogService::class.java)) }
    }
}
