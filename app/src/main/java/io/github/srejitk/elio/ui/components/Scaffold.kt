package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/**
 * One scaffold for the app: an optional top bar (title, optional subtitle, Settings gear), a snackbar host that sits
 * above [bottomBar] (or above the system bar when there is none), and [content] below the bar.
 *
 * Pass `title = null` for screens that draw their own header: no top bar, and [content] gets no extra padding, so
 * screens keep handling system insets themselves. With a top bar or bottom bar the covered insets are consumed, so a
 * screen's own `safeDrawingPadding()` does not pad twice.
 */
@Composable
fun ElioScaffold(
    title: String?,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onSettings: (() -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val c = ElioTheme.colors
    Scaffold(
        modifier = modifier,
        containerColor = c.base,
        contentColor = c.text1,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { if (title != null) ElioTopBar(title, subtitle, onSettings) },
        bottomBar = { bottomBar?.invoke() },
        snackbarHost = {
            ElioSnackbarHost(snackbarHostState, if (bottomBar == null) Modifier.navigationBarsPadding() else Modifier)
        },
    ) { inner: PaddingValues ->
        Box(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner)) { content() }
    }
}

/** Top bar: title 17/600 (and optional caption) on the left, Settings gear on the right (48dp target, 20dp gutters). */
@Composable
fun ElioTopBar(title: String, subtitle: String? = null, onSettings: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Row(
        modifier.fillMaxWidth().background(c.base).statusBarsPadding().heightIn(min = 56.dp)
            .padding(start = 20.dp, end = if (onSettings != null) 8.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
            Text(
                title, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1,
                modifier = Modifier.testTag("topBarTitle").semantics { heading() },
            )
            if (subtitle != null) Text(subtitle, style = EbType.caption, color = c.text2)
        }
        if (onSettings != null) {
            IconButton(onClick = onSettings, modifier = Modifier.size(48.dp).testTag("settingsGear")) {
                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings), tint = c.text1, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** Snackbar in `pill` colours: one line, one optional action (Undo, Retry). Never red. */
@Composable
fun ElioSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    SnackbarHost(state, modifier.padding(horizontal = 12.dp).testTag("snackbarHost")) { data ->
        Snackbar(
            data,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            containerColor = c.pill,
            contentColor = c.pillInk,
            actionColor = c.pillInk,
        )
    }
}

@Preview @Composable private fun ScaffoldLight() = ElioTheme(false) {
    ElioScaffold("Today", androidx.compose.runtime.remember { SnackbarHostState() }, onSettings = {}) {}
}

@Preview @Composable private fun ScaffoldDark() = ElioTheme(true) {
    ElioScaffold("Body", androidx.compose.runtime.remember { SnackbarHostState() }, subtitle = "Synced 06:58", onSettings = {}) {}
}
