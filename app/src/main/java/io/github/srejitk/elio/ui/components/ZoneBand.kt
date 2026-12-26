package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/**
 * Five HR zones, current one solid (activity fill, strength uses ink), others card2 / zoneMid.
 * Pass the session's activity for the solid colour; defaults to table tennis.
 */
@Composable
fun ZoneBand(activeZone: Int?, modifier: Modifier = Modifier, activity: Activity = Activity.TABLE_TENNIS) {
    val c = ElioTheme.colors
    val a = c.activity(activity)
    val solid = if (activity == Activity.STRENGTH || activity == Activity.OTHER) a.ink else a.fill
    // Inactive pattern in the design: Z1 and Z5 lighter (card2), Z2 and Z3 mid (zoneMid).
    val idle = listOf(c.card2, c.zoneMid, c.zoneMid, c.zoneMid, c.card2)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (z in 1..5) {
                val shape = RoundedCornerShape(
                    topStart = if (z == 1) 7.dp else 3.dp, bottomStart = if (z == 1) 7.dp else 3.dp,
                    topEnd = if (z == 5) 7.dp else 3.dp, bottomEnd = if (z == 5) 7.dp else 3.dp,
                )
                Box(Modifier.weight(1f).height(14.dp).clip(shape).background(if (z == activeZone) solid else idle[z - 1]))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            ChartMath.ZONE_LABELS.forEachIndexed { i, l -> ZoneLabel(l, i + 1 == activeZone) }
        }
    }
}

@Composable
private fun RowScope.ZoneLabel(text: String, current: Boolean) {
    Text(
        text, Modifier.weight(1f), textAlign = TextAlign.Center,
        style = EbType.label.copy(fontWeight = if (current) FontWeight.Bold else FontWeight.Medium),
        color = if (current) ElioTheme.colors.text1 else ElioTheme.colors.text2,
    )
}

/** Share of the session in each zone, 0..1; all 0 when nothing was recorded. */
fun zoneFractions(zoneSeconds: List<Int>): List<Float> {
    val total = zoneSeconds.sumOf { it.coerceAtLeast(0) }
    return zoneSeconds.map { if (total > 0) it.coerceAtLeast(0).toFloat() / total else 0f }
}

/**
 * Time in zone (After screen): one row per zone with its label, a full-width track filled to that zone's share
 * of the session, and its minutes. An empty zone keeps its empty track, so zero reads as zero, not a gap.
 */
@Composable
fun TimeInZoneRows(zoneSeconds: List<Int>, modifier: Modifier = Modifier, activity: Activity = Activity.TABLE_TENNIS) {
    val c = ElioTheme.colors
    val a = c.activity(activity)
    val solid = if (activity == Activity.STRENGTH || activity == Activity.OTHER) a.ink else a.fill
    val track = a.ink.copy(alpha = 0.12f)
    val fractions = zoneFractions(zoneSeconds)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        zoneSeconds.forEachIndexed { i, sec ->
            val min = sec / 60
            val empty = min == 0
            val ink = if (empty) c.text2 else a.ink
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ChartMath.ZONE_LABELS.getOrElse(i) { "Z${i + 1}" }, Modifier.width(32.dp),
                    style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = ink,
                )
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(track)) {
                    val f = fractions[i]
                    if (f > 0f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(solid))
                }
                Text(
                    "$min min", Modifier.width(60.dp), textAlign = TextAlign.End, maxLines = 1,
                    style = EbType.label.copy(fontWeight = if (empty) FontWeight.Medium else FontWeight.SemiBold),
                    color = ink,
                )
            }
        }
    }
}

@Preview(showBackground = true) @Composable private fun ZoneLight() = ElioTheme(false) { ZoneSample() }

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun ZoneDark() = ElioTheme(true) { ZoneSample() }

@Composable private fun ZoneSample() {
    Column(Modifier.background(ElioTheme.colors.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ZoneBand(4)
        TimeInZoneRows(listOf(60, 300, 600, 900, 120))
        TimeInZoneRows(listOf(2580, 960, 0, 0, 0))
    }
}
