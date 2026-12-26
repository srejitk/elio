package io.github.srejitk.elio.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.EbColors

/** How far each zone's shade sits from the activity tint (0) to its fill (1). Zone 1 is lightest, zone 5 the full fill. */
internal val ZONE_MIX = listOf(0.3f, 0.48f, 0.66f, 0.84f, 1f)

/**
 * Zone [zone] (1..5) of activity [a]: the one shade the dial's slices, the lanes and the cost bar share. Zone 0 is time
 * with no heart rate, drawn as a plain estimate grey. Paused drains every shade to grey.
 */
internal fun zoneShade(a: ActivityColors, zone: Int, track: Color, grey: Color, paused: Boolean = false): Color {
    if (zone !in 1..5) return lerp(track, grey, 0.25f)
    val t = ZONE_MIX[zone - 1]
    return if (paused) lerp(track, grey, t * 0.5f) else lerp(a.tint, a.fill, t)
}

/** Text on a zone shade: light shades take dark ink and dark ones light, in either theme. */
internal fun inkOn(bg: Color): Color = if (bg.luminance() > 0.35f) EbColors.Light.text1 else EbColors.Dark.text1

/** m:ss under an hour, h:mm:ss past it: "165:05" reads as a time of day. */
internal fun elapsedClock(sec: Long): String = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec % 3600 / 60, sec % 60)
else "%d:%02d".format(sec / 60, sec % 60)
