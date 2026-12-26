package io.github.srejitk.elio.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.data.HcAvailability
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.SecondaryCard
import io.github.srejitk.elio.ui.components.SecondaryPill
import io.github.srejitk.elio.ui.components.Tag
import io.github.srejitk.elio.ui.components.TagKind
import io.github.srejitk.elio.ui.components.TextLink
import io.github.srejitk.elio.ui.state.HcPermissionUi
import io.github.srejitk.elio.ui.state.HealthConnectState
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import java.time.LocalDate

private val usesSub = mapOf(
    "Sleep" to "Last night’s stages and times", "Heart rate" to "Resting and live", "HRV" to "Recovery signal",
    "Steps" to "Daily movement", "Exercise" to "Walks, runs and table tennis", "VO2 max" to "When your strap estimates it",
    "Blood oxygen" to "When your strap records it", "Save coffee" to "Logged as caffeine",
    "Background reading" to "Keeps Today fresh while Elio is closed",
)
private val needsSub = mapOf(
    "Sleep" to "Shapes your bedtime", "Heart rate" to "Sets your daily budget", "HRV" to "Reads your recovery",
    "Steps" to "Adds your walking", "Exercise" to "Counts your sessions", "VO2 max" to "Shows fitness, when available",
    "Blood oxygen" to "Shows it, when available",
)

/** What Elio does without a permission the user left off, once it is running. */
private val offSub = mapOf(
    "Steps" to "Off, so walking isn’t counted", "Exercise" to "Off, so workouts from other apps aren’t counted",
    "Heart rate variability" to "Off, so recovery goes by your other signals",
    "Resting heart rate" to "Off, so points use a typical resting rate",
    "Breathing rate" to "Off, so recovery goes by your other signals", "Blood oxygen" to "Off, so it’s left out of your nights",
    "VO2 max" to "Off, so your fitness trend stays empty", "Weight" to "Off, so Elio uses the weight you typed in",
    "Height" to "Off, so Elio uses the height you typed in", "Older history" to "Off, so Elio may only see the last 30 days",
    "Save sessions" to "Off, so your sessions stay in Elio", "Save coffee" to "Off, so your coffee stays in Elio",
    "Save water" to "Off, so your water stays in Elio", "Strap heart rate" to "Off, so strap readings stay in Elio",
    "Background reading" to "Off, so Elio updates only when you open it",
)
private val writes = setOf("Save sessions", "Save coffee", "Save water", "Strap heart rate")

@Composable
fun HealthConnectScreen(
    state: HealthConnectState, onAllow: () -> Unit, onOpenHc: () -> Unit, onBack: () -> Unit,
    syncing: Boolean = false, onSync: (() -> Unit)? = null,
    /** The one-time Zepp history import: null hides the row; set when [historyBackfillRunning] or once it has saved a resume point. */
    onImportHistory: (() -> Unit)? = null, historyBackfillRunning: Boolean = false,
    /** The oldest date imported so far, shown while running or once a run has started; null before any run. */
    historyBackfillProgress: LocalDate? = null, historyBackfillStarted: Boolean = false,
) {
    val c = ElioTheme.colors
    if (state.hc != HcAvailability.AVAILABLE) return HcMissing(state.hc, onAllow, onBack)
    val needed = !state.allGranted
    val off = if (needed) emptyList() else state.rows.filter { !it.granted }
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.health_connect), HeaderLead.BACK, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Text(
                    when {
                        needed -> "Elio can’t read your data yet."
                        off.isEmpty() -> "All set. Elio can read it all."
                        else -> "Elio is syncing what you allowed."
                    },
                    style = EbType.title, color = c.text1,
                )
                Text(
                    when {
                        needed -> "Allow at least sleep and heart rate, and your day line fills in."
                        off.isEmpty() -> "Your sleep, heart rate and activity arrive on their own."
                        else -> "Your sleep and heart rate arrive on their own. What’s off is marked below."
                    },
                    style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (!needed) {
                SecondaryCard(Modifier.padding(horizontal = 20.dp).padding(top = 20.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(if (syncing) "Syncing…" else "Last synced ${state.lastSync.removePrefix("Synced ")}", style = EbType.rowTitle,
                                color = c.text1, modifier = Modifier.testTag("hcSyncLine"))
                            if (state.background.isNotEmpty()) Text(state.background, style = EbType.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal),
                                color = c.text2, modifier = Modifier.testTag("hcBackgroundLine"))
                            else Text(stringResource(R.string.updates_every_few_minutes), style = EbType.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = c.text2)
                        }
                        if (onSync != null) SecondaryPill(stringResource(R.string.sync_now), null, { if (!syncing) onSync() }, Modifier.heightIn(min = 56.dp).testTag("syncNow"))
                    }
                }
            }
            if (!needed && onImportHistory != null) {
                SecondaryCard(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.import_full_history), style = EbType.rowTitle, color = c.text1)
                            Text(
                                when {
                                    historyBackfillRunning -> "Importing… back to ${historyBackfillProgress ?: ""}"
                                    historyBackfillStarted -> "Imported back to ${historyBackfillProgress ?: ""}"
                                    else -> "Everything Zepp has ever synced, stored for good"
                                },
                                style = EbType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2,
                                modifier = Modifier.testTag("historyBackfillLine"),
                            )
                        }
                        SecondaryPill(
                            if (historyBackfillStarted) "Resume" else "Import", null,
                            { if (!historyBackfillRunning) onImportHistory() },
                            Modifier.heightIn(min = 56.dp).testTag("importHistory"),
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                SecondaryCard {
                    Text(if (needed) "What Elio needs" else "What Elio uses", style = EbType.caption, color = c.text2, modifier = Modifier.padding(bottom = 4.dp))
                    state.rows.forEachIndexed { i, r ->
                        if (i > 0) HorizontalDivider(color = c.divider)
                        HcRow(r, needed, "perm_$i")
                    }
                }
            }
            Text(
                if (needed) "Your strap syncs to Zepp first, then Zepp passes it to Health Connect."
                else "Your strap syncs to Zepp, Zepp passes it to Health Connect, and Elio reads it there.",
                style = EbType.body, color = c.text2, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
            )
            if (off.isNotEmpty()) {
                val onlyBackground = off.all { it.label == "Background reading" }
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp)) {
                    ActionPill(if (onlyBackground) "Allow background reading" else "Allow the rest", null, onAllow,
                        Modifier.fillMaxWidth().testTag(if (onlyBackground) "allowBackground" else "allowRest"))
                }
            }
            if (!needed) {
                Box(Modifier.padding(horizontal = 12.dp).padding(top = 4.dp)) {
                    TextLink(stringResource(R.string.open_health_connect), onOpenHc, Modifier.testTag("openHc"))
                }
                Spacer(Modifier.height(32.dp))
            }
        }
        if (needed) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionPill(stringResource(R.string.allow_health_connect), null, onAllow, Modifier.fillMaxWidth().testTag("allow"))
            }
        }
    }
}

/** Health Connect is missing, too old or not supported: say so, and offer the Play page when it can be fixed. */
@Composable
private fun HcMissing(hc: HcAvailability, onGet: () -> Unit, onBack: () -> Unit) {
    val c = ElioTheme.colors
    val (title, body, action) = when (hc) {
        HcAvailability.NOT_INSTALLED -> Triple(
            "Health Connect isn\u2019t installed.",
            "Elio reads your sleep and heart rate through it. Install it from Google Play, then come back.",
            "Install Health Connect",
        )
        HcAvailability.UPDATE_REQUIRED -> Triple(
            "Health Connect needs an update.",
            "This version is too old for Elio. Update it from Google Play, then come back.",
            "Update Health Connect",
        )
        else -> Triple(
            "Health Connect doesn\u2019t run on this phone.",
            "Elio keeps planning from what you log here: sessions, coffee and water.",
            null,
        )
    }
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(stringResource(R.string.health_connect), HeaderLead.BACK, onBack)
        Column(Modifier.weight(1f).padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
            Text(title, style = EbType.title, color = c.text1)
            Text(body, style = EbType.body, color = c.text2, modifier = Modifier.padding(top = 8.dp))
        }
        if (action != null) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                ActionPill(action, null, onGet, Modifier.fillMaxWidth().testTag("getHc"))
            }
        }
    }
}

@Composable
private fun HcRow(r: HcPermissionUi, needed: Boolean, tag: String) {
    val c = ElioTheme.colors
    val sub = (if (needed) needsSub else if (r.granted) usesSub else offSub)[r.label]
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(r.label, style = EbType.rowTitle, color = c.text1)
            if (sub != null) Text(sub, style = EbType.label, color = c.text2)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                !r.granted && r.optional -> Tag("Optional", TagKind.Optional)
                !r.granted -> Tag("Needed", TagKind.Needed)
                needed -> Tag("Allowed", TagKind.Default)
                else -> {
                    Tag(if (r.label in writes) "Write" else "Read", TagKind.Default)
                }
            }
        }
    }
}

internal object HcSamples {
    private val names = listOf("Sleep", "Heart rate", "HRV", "Steps", "Exercise", "VO2 max", "Blood oxygen", "Save coffee")
    val allowed = HealthConnectState(true, true, names.map { HcPermissionUi(it, true) }, "Synced 16:12")
    val someOff = HealthConnectState(
        true, true,
        names.map { HcPermissionUi(it, it != "Blood oxygen", it !in setOf("Sleep", "Heart rate")) } + HcPermissionUi("Weight", false, true),
        "Synced 16:12",
    )
    val missing = HealthConnectState(
        true, false,
        listOf(HcPermissionUi("Sleep", false), HcPermissionUi("Heart rate", false), HcPermissionUi("HRV", false, true),
            HcPermissionUi("Steps", true), HcPermissionUi("Exercise", true),
            HcPermissionUi("VO2 max", false, true), HcPermissionUi("Blood oxygen", false, true)),
        "",
    )
}
