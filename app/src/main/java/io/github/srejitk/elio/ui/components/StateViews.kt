package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/** Skeleton that holds the loaded shape: quiet blocks inside flat cards, no numbers, no shimmer. */
@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Column(
        modifier.fillMaxSize().background(c.base).safeDrawingPadding().padding(horizontal = 20.dp, vertical = 20.dp)
            .testTag("loadingView").semantics { contentDescription = "Loading" },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(200.dp)) { Skeleton(14.dp, 7.dp) }
        Box(Modifier.width(290.dp)) { Skeleton(28.dp, 10.dp) }
        FlatCard {
            Box(Modifier.width(150.dp)) { Skeleton(52.dp, 16.dp) }
            Box(Modifier.height(14.dp))
            Skeleton(32.dp, 10.dp)
        }
        FlatCard {
            repeat(3) {
                Row(
                    Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(40.dp)) { Skeleton(40.dp, 12.dp) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.width(96.dp)) { Skeleton(14.dp, 7.dp) }
                        Box(Modifier.width(160.dp)) { Skeleton(14.dp, 7.dp) }
                    }
                }
            }
        }
    }
}

/** Nothing to show yet: a title and one plain line saying why or what to do. No illustration. */
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp).testTag("emptyState"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = EbType.title, color = c.text1, textAlign = TextAlign.Center)
        Text(body, style = EbType.body, color = c.text2, textAlign = TextAlign.Center)
    }
}

/** A load failed: what happened in plain words and a Retry. Neutral, never red; the rest of the app keeps working. */
@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Column(
        modifier.fillMaxSize().background(c.base).safeDrawingPadding().padding(horizontal = 20.dp).testTag("errorState"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(message, style = EbType.rowTitle, color = c.text1, textAlign = TextAlign.Center)
        SmallPill(stringResource(R.string.retry), onRetry)
    }
}

@Preview @Composable private fun ErrorLight() = ElioTheme(false) { ErrorState("Couldn't load your data.", {}) }

@Preview @Composable private fun LoadingDark() = ElioTheme(true) { LoadingView() }
