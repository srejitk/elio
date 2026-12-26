package io.github.srejitk.elio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.state.HEALTH_CONNECT_USES
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/** What Android opens when someone asks, in Health Connect, how Elio uses their data. */
class RationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ElioTheme(isSystemInDarkTheme()) { RationaleScreen() } }
    }
}

@Composable
internal fun RationaleScreen() {
    val c = ElioTheme.colors
    val (saves, reads) = HEALTH_CONNECT_USES.partition { it.saves }
    Column(
        Modifier.fillMaxSize().background(c.base).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Elio and your health data", style = EbType.title, color = c.text1, modifier = Modifier.semantics { heading() })
        Text(
            "Elio keeps your health data on this phone. It has no internet access, so it can\u2019t upload anything.",
            style = EbType.bodyLarge, color = c.text1,
        )
        Text(
            "It uses only what you allow, and you can change that in Health Connect at any time. Only sleep and heart rate are needed.",
            style = EbType.bodyLarge, color = c.text1,
        )
        Uses("What Elio reads", reads.map { it.what to it.why })
        Uses("What Elio saves to Health Connect", saves.map { it.what to it.why })
        Text(
            "Other apps you allow in Health Connect can see what Elio saves there.",
            style = EbType.bodyLarge, color = c.text1,
        )
        Text(
            "Background reading is optional. With it, Elio checks for new data about once an hour while it is closed.",
            style = EbType.bodyLarge, color = c.text1,
        )
    }
}

@Composable
private fun Uses(title: String, uses: List<Pair<String, String>>) {
    val c = ElioTheme.colors
    Text(title, style = EbType.stepTitle, color = c.text1, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
    uses.forEach { (what, why) ->
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(what, style = EbType.cardTitle, color = c.text1)
            Text(why, style = EbType.body, color = c.text2)
        }
    }
}
