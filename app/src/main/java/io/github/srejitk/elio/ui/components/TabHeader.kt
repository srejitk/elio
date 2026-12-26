package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Opacity of page [index]'s title or subtitle while the pager is at [position]: 1 until a quarter page away, 0 from
 * three quarters away. The two titles overlap through the middle of a swipe (both at 0.5 halfway), so the header is
 * never empty mid-swipe.
 */
fun titleAlpha(index: Int, position: Float): Float = (1.5f - 2f * abs(position - index)).coerceIn(0f, 1f)

/**
 * Pinned header shared by the tabs: titles cross-fade with the pager [position], the Settings gear never moves,
 * and [subtitle] for the nearest page sits below.
 */
@Composable
fun TabHeader(
    titles: List<String>,
    position: () -> Float,
    /** Null hides the gear (a screen shown on its own without Settings). */
    onSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: @Composable (page: Int) -> Unit,
) {
    val c = ElioTheme.colors
    // TalkBack hears only the page the pager is nearest; the faded titles stay drawn but leave the tree
    val pos by rememberUpdatedState(position)
    val current by remember { derivedStateOf { pos().roundToInt() } }
    Column(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(c.base, c.scene.top)))
            .statusBarsPadding(),
    ) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                titles.forEachIndexed { i, t ->
                    Text(
                        t, style = EbType.title, color = c.text1,
                        modifier = Modifier
                            .then(if (i == current) Modifier.semantics { heading() } else Modifier.clearAndSetSemantics {})
                            .graphicsLayer {
                                val a = titleAlpha(i, position())
                                alpha = a
                                translationY = (1f - a) * 6.dp.toPx()
                            },
                    )
                }
            }
            if (onSettings != null) IconButton(onClick = onSettings, modifier = Modifier.size(48.dp).testTag("settingsGear")) {
                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings), tint = c.text1, modifier = Modifier.size(24.dp))
            } else Box(Modifier.size(48.dp))
        }
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterStart) {
            val page = position().roundToInt().coerceIn(0, max(0, titles.size - 1))
            Box(Modifier.graphicsLayer { alpha = titleAlpha(page, position()) }) { subtitle(page) }
        }
    }
}
