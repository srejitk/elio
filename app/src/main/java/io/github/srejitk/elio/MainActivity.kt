package io.github.srejitk.elio

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.core.net.toUri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.srejitk.elio.app.AppContainer
import io.github.srejitk.elio.app.ElioNavHost
import io.github.srejitk.elio.app.HostEnv
import io.github.srejitk.elio.app.MainViewModel
import io.github.srejitk.elio.data.BackupException
import io.github.srejitk.elio.data.HC_MARKET_URI
import io.github.srejitk.elio.data.HC_WEB_URI
import io.github.srejitk.elio.data.HcAvailability
import io.github.srejitk.elio.data.HealthConnectSource
import io.github.srejitk.elio.data.ThemePref
import io.github.srejitk.elio.data.hcAvailability
import io.github.srejitk.elio.notify.Nudge
import io.github.srejitk.elio.notify.NudgeKind
import io.github.srejitk.elio.notify.NudgeScheduler
import io.github.srejitk.elio.notify.canPost
import io.github.srejitk.elio.notify.scheduleOne
import io.github.srejitk.elio.session.SessionService
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

internal fun isDark(pref: ThemePref, systemDark: Boolean): Boolean = when (pref) {
    ThemePref.DARK -> true
    ThemePref.LIGHT -> false
    ThemePref.SYSTEM -> systemDark
}

/** Years of logging fit in a few MB; anything far larger is not a backup and is not read into memory. */
private const val MAX_BACKUP_BYTES = 32 * 1024 * 1024

/** The stream's bytes, or null once it passes [max]; works on every Android version (no readNBytes before 13). */
internal fun readCapped(input: java.io.InputStream, max: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n < 0) return out.toByteArray()
        if (out.size() + n > max) return null
        out.write(buf, 0, n)
    }
}

private const val STATE_ROUTE = "pendingRoute"

/** How often an open app rebuilds from the strap's newest minutes. */
private const val LIVE_REBUILD_MS = 120_000L

class MainActivity : ComponentActivity() {
    /** Bumped on every resume, so Health Connect is looked for again after a trip to Google Play. */
    private var resumes by mutableIntStateOf(0)

    private val vm: MainViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val container = (application as? io.github.srejitk.elio.app.ElioApp)?.container ?: AppContainer.from(this@MainActivity)
                return MainViewModel(container, startService = { a -> SessionService.start(this@MainActivity, a) }, healthSync = container.healthSync, historyBackfill = container.historyBackfill) as T
            }
        }
    }

    /** The screen a notification tap asked for; cleared once the host has gone there. */
    private var pendingRoute by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingRoute = intent.getStringExtra(NudgeScheduler.EXTRA_ROUTE)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingRoute?.let { outState.putString(STATE_ROUTE, it) }
    }

    private fun consumeRoute() {
        pendingRoute = null
        intent?.removeExtra(NudgeScheduler.EXTRA_ROUTE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // With the live strap on, rebuild from the store every couple of minutes while the app is open, so strain and the plan follow it.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(LIVE_REBUILD_MS)
                    if (io.github.srejitk.elio.ble.StrapLog.enabled(this@MainActivity)) vm.refreshLocal()
                }
            }
        }
        pendingRoute = if (savedInstanceState == null) intent?.getStringExtra(NudgeScheduler.EXTRA_ROUTE) else savedInstanceState.getString(STATE_ROUTE)
        // Bars match the saved theme from the first frame; the composition below keeps them in sync on every change.
        applySystemBars(isDark(vm.theme.value, systemDark()))
        setContent {
            var granted by remember { mutableStateOf(emptySet<String>()) }
            var mindfulness by remember { mutableStateOf(false) }
            var background by remember { mutableStateOf(false) }
            var hc by remember { mutableStateOf(hcNow()) }
            var hcAnswers by remember { mutableIntStateOf(0) }
            val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
                granted = it
                hcAnswers++
                vm.refresh()
            }
            val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            // the backup's report line, waiting for the file picker to come back
            var backupDone by remember { mutableStateOf<((String) -> Unit)?>(null) }
            val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                val done = backupDone.also { backupDone = null }
                if (uri != null) lifecycleScope.launch { done?.invoke(withContext(Dispatchers.IO) { writeBackup(uri) }) }
            }
            val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                val done = backupDone.also { backupDone = null }
                if (uri != null) lifecycleScope.launch { done?.invoke(withContext(Dispatchers.IO) { readBackup(uri) }) }
            }
            var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
            val rtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                pending?.invoke(); pending = null
            }
            val env = HostEnv(
                granted = granted,
                mindfulness = mindfulness,
                background = background,
                // asked fresh each time: an older Health Connect must not be handed permissions it does not know.
                // Without Health Connect there is nothing to ask: send the person to its Play page instead.
                requestHc = {
                    hc = hcNow()
                    if (hc == HcAvailability.AVAILABLE) hcLauncher.launch(HealthConnectSource.permissionsFor(HealthConnectSource.mindfulnessSupported(this), HealthConnectSource.backgroundSupported(this)))
                    else if (hc != HcAvailability.UNSUPPORTED) openHealthConnectStore()
                },
                hc = hc,
                hcAnswers = hcAnswers,
                exportData = { done ->
                    vm.leftForOtherApp()
                    backupDone = done
                    exportLauncher.launch("elio-backup-${java.time.LocalDate.now()}.json")
                },
                importData = { done ->
                    vm.leftForOtherApp()
                    backupDone = done
                    // many file managers call a .json file plain text or just bytes
                    importLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
                },
                askNotifications = {
                    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                openZepp = ::openZepp,
                pendingRoute = pendingRoute,
                consumeRoute = ::consumeRoute,
                openHealthConnect = ::openHealthConnect,
                scheduleNap = { at ->
                    NudgeScheduler.canPost(this).also { ok ->
                        if (ok) NudgeScheduler.scheduleOne(this, Nudge(NudgeKind.NAP, at, "Nap time",
                            "20 minutes now helps the afternoon dip. Set a timer and rest."))
                    }
                },
                beforeStart = { proceed ->
                    val missing = runtimePermissions().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                    if (missing.isEmpty()) proceed() else { pending = proceed; rtLauncher.launch(missing.toTypedArray()) }
                },
            )
            val model by vm.model.collectAsStateWithLifecycle()
            val needs by vm.needsFirstRun.collectAsStateWithLifecycle()
            val pref by vm.theme.collectAsStateWithLifecycle()
            // Granted HC permissions are only known after the contract returns; read them on every refresh too.
            // If this read fails the last known set stays, and the Health Connect page keeps asking for access.
            LaunchedEffect(model, needs, resumes) {
                hc = hcNow()
                mindfulness = HealthConnectSource.mindfulnessSupported(this@MainActivity)
                background = HealthConnectSource.backgroundSupported(this@MainActivity)
                granted = runCatching {
                    if (HealthConnectClient.getSdkStatus(this@MainActivity) == HealthConnectClient.SDK_AVAILABLE)
                        HealthConnectClient.getOrCreate(this@MainActivity).permissionController.getGrantedPermissions()
                    else granted
                }.getOrDefault(granted)
            }
            val dark = isDark(pref, isSystemInDarkTheme())
            // Status and navigation bar icons follow the chosen theme, not only the phone's.
            LaunchedEffect(dark) { applySystemBars(dark) }
            LaunchedEffect(model) {
                val m = model ?: return@LaunchedEffect
                // off the main thread: the scheduler keeps its list of waiting alarms on disk
                withContext(Dispatchers.IO) { NudgeScheduler.replan(applicationContext, m, Instant.now()) }
            }
            ElioTheme(dark) { ElioNavHost(vm, env) }
        }
    }

    private fun systemDark(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun applySystemBars(dark: Boolean) {
        val transparent = Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        // The window shows through between frames; paint it the theme base so nothing flashes white or black.
        window.decorView.setBackgroundColor((if (dark) EbColors.Dark else EbColors.Light).base.toArgb())
    }

    override fun onResume() {
        super.onResume()
        resumes++
        vm.refreshOnResume()
        lifecycleScope.launch { io.github.srejitk.elio.debug.FreshnessProbe.record(applicationContext, "foreground") }
    }

    /** Writes the backup to [uri]; returns the line to show. */
    private fun writeBackup(uri: Uri): String = try {
        val text = vm.exportBackup() ?: return "This phone's storage can't make a backup."
        val out = contentResolver.openOutputStream(uri, "wt") ?: return "Couldn't save the backup. Try another place."
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        "Backup saved. Keep it somewhere off this phone."
    } catch (e: Exception) {
        "Couldn't save the backup. Try another place."
    }

    /** Reads a backup from [uri] and merges it in; returns what it restored, or why it could not. */
    private fun readBackup(uri: Uri): String = try {
        val input = contentResolver.openInputStream(uri) ?: return "Couldn't open that file."
        val bytes = input.use { readCapped(it, MAX_BACKUP_BYTES) }
        if (bytes == null) "That file is too big to be an Elio backup."
        else vm.importBackup(String(bytes, Charsets.UTF_8)).summary
    } catch (e: BackupException) {
        e.message ?: "That file isn't an Elio backup."
    } catch (e: Exception) {
        "Couldn't read that file."
    }

    private fun hcNow(): HcAvailability =
        hcAvailability(runCatching { HealthConnectClient.getSdkStatus(this) }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE), Build.VERSION.SDK_INT)

    /** Health Connect's Play page (install or update); the web page when the Play Store is not there. */
    private fun openHealthConnectStore() {
        vm.leftForOtherApp()
        val market = Intent(Intent.ACTION_VIEW, HC_MARKET_URI.toUri()).setPackage("com.android.vending")
            .putExtra("overlay", true).putExtra("callerId", packageName)
        try {
            startActivity(market)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, HC_WEB_URI.toUri()))
            } catch (_: ActivityNotFoundException) {
                vm.report("Couldn't open Google Play. Install Health Connect from there.")
            }
        }
    }

    private fun runtimePermissions(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= 31) { add(Manifest.permission.BLUETOOTH_SCAN); add(Manifest.permission.BLUETOOTH_CONNECT) } else add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun openZepp() {
        vm.leftForOtherApp()
        val pkg = "com.huami.watch.hmwatchmanager"
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        try {
            startActivity(launch ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")))
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")))
            } catch (_: ActivityNotFoundException) {
                vm.report("Couldn't open Zepp. Install it from Google Play.")
            }
        }
    }

    private fun openHealthConnect() {
        vm.leftForOtherApp()
        val i = packageManager.getLaunchIntentForPackage("com.google.android.apps.healthdata")
            ?: Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")
        try {
            startActivity(i)
        } catch (_: ActivityNotFoundException) {
            vm.report("Couldn't open Health Connect. Open it from your phone's settings.")
        }
    }
}
