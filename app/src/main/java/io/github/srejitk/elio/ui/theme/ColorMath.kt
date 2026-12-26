package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Colour mixing for the computed round-6 tokens: zone ramps and the Now page tint.
 * Mixing is per-channel linear in sRGB, rounded half up, and results are opaque.
 */
object ColorMath {

    private val WHITE = Color(0xFFFFFFFF)

    /** Now page tint stops, light theme, (hour, colour). Piecewise-linear between stops. */
    private val NOW_LIGHT = listOf(
        6f to Color(0xFFF2F2EF),
        10f to Color(0xFFF6F4EE),
        15f to Color(0xFFF8F3E8),
        19f to Color(0xFFF7EFE6),
        22f to Color(0xFFEFEDF2),
        24f to Color(0xFFECEBF1),
    )

    /** Now page tint stops, dark theme, (hour, colour). Piecewise-linear between stops. */
    private val NOW_DARK = listOf(
        6f to Color(0xFF14151A),
        10f to Color(0xFF151411),
        15f to Color(0xFF17140F),
        19f to Color(0xFF18130F),
        22f to Color(0xFF15131C),
        24f to Color(0xFF131219),
    )

    /** Table tennis light zone ramp: fixed list (ruling), not the mix formula. */
    val ttLightRamp: List<Color> = listOf(
        Color(0xFFC7E6CF), Color(0xFF9AD3AA), Color(0xFF63BB80), Color(0xFF3FA564), Color(0xFF1F6B3C),
    )

    /** Linear per-channel mix of [a] towards [b] by [k], rounded half up, alpha 1. */
    fun mix(a: Color, b: Color, k: Float): Color {
        val t = k.toDouble()
        fun channel(x: Float, y: Float): Int {
            val xi = x * 255.0
            val yi = y * 255.0
            return Math.round(xi + (yi - xi) * t).toInt()
        }
        return Color(
            channel(a.red, b.red),
            channel(a.green, b.green),
            channel(a.blue, b.blue),
        )
    }

    /** Now page background tint for [hour] (0..24). Hours outside 6..24 clamp to the end stops. */
    fun nowTint(hour: Float, dark: Boolean): Color {
        val stops = if (dark) NOW_DARK else NOW_LIGHT
        if (hour <= stops.first().first) return stops.first().second
        if (hour >= stops.last().first) return stops.last().second
        for (i in 0 until stops.size - 1) {
            val (h0, c0) = stops[i]
            val (h1, c1) = stops[i + 1]
            if (hour <= h1) {
                return mix(c0, c1, (hour - h0) / (h1 - h0))
            }
        }
        return stops.last().second
    }

    /**
     * Five zone colours for an activity: zones 1 to 4 ramp up to [fill], zone 5 is the ink
     * in light theme and a lighter [fill] in dark theme.
     */
    fun zoneRamp(fill: Color, ink: Color, card: Color, dark: Boolean): List<Color> {
        return if (dark) {
            listOf(
                mix(card, fill, 0.30f),
                mix(card, fill, 0.50f),
                mix(card, fill, 0.74f),
                mix(card, fill, 1.0f),
                mix(fill, WHITE, 0.45f),
            )
        } else {
            listOf(
                mix(WHITE, fill, 0.22f),
                mix(WHITE, fill, 0.42f),
                mix(WHITE, fill, 0.68f),
                mix(WHITE, fill, 1.0f),
                ink,
            )
        }
    }
}
