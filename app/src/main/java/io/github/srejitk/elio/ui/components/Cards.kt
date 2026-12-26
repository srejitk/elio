package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/** Hero card: radius 28, padding 20. Card surface with a 1dp ring, or [tint] as background with no ring. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, tint: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(28.dp)
    var m = modifier.fillMaxWidth().clip(shape).background(tint ?: c.card)
    if (tint == null) m = m.border(1.dp, c.ring, shape)
    Column(m.padding(20.dp), content = content)
}

/** Secondary card: card surface, 1dp ring, radius 24, padding 16. */
@Composable
fun SecondaryCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(16.dp),
        content = content,
    )
}

/** Tinted card: activity tint, no ring, radius 24, padding 20. */
@Composable
fun TintCard(activity: Activity, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.activity(activity).tint).padding(20.dp),
        content = content,
    )
}

/** Stat tile: radius 20, card background, label, figure and optional unit. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null, note: String? = null, noteColor: Color = Color.Unspecified) {
    val c = ElioTheme.colors
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(c.card).padding(horizontal = 12.dp, vertical = 14.dp)) {
        Text(label, style = EbType.axis, color = c.text2, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            Text(value, style = EbType.cardFigure, color = c.text1, maxLines = 1, softWrap = false)
            if (unit != null) {
                Text(unit, style = EbType.axis.copy(fontSize = 13.sp), color = c.text2, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
            }
        }
        if (note != null) Text(note, style = EbType.axis, color = if (noteColor == Color.Unspecified) c.text2 else noteColor, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Eyebrow label in [color], with an optional 6dp dot. */
@Composable
fun Eyebrow(text: String, color: Color, modifier: Modifier = Modifier, dot: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (dot) Box(Modifier.padding(end = 6.dp).size(6.dp).clip(CircleShape).background(color))
        Text(text, style = EbType.eyebrow, color = color)
    }
}

@Preview @Composable private fun CardsLight() = ElioTheme(false) { PreviewCards() }

@Preview @Composable private fun CardsDark() = ElioTheme(true) { PreviewCards() }

@Composable
private fun PreviewCards() {
    Column(Modifier.background(ElioTheme.colors.base).padding(20.dp)) {
        HeroCard { Text("840 pts left", style = EbType.title, color = ElioTheme.colors.text1) }
        SecondaryCard(Modifier.padding(top = 12.dp)) { Text("Sharp until 11:30", style = EbType.rowTitle, color = ElioTheme.colors.text1) }
        TintCard(Activity.RUN, Modifier.padding(top = 12.dp)) { Text("Run", style = EbType.title, color = ElioTheme.colors.run.ink) }
    }
}
