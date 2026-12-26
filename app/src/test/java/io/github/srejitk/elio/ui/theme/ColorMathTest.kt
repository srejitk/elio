package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorMathTest {

    private val white = Color(0xFFFFFFFF)
    private val green = Color(0xFF3FA564)
    private val ink = Color(0xFF1F6B3C)
    private val darkCard = Color(0xFF201F1B)

    @Test
    fun mixWhiteToGreen() {
        assertEquals(Color(0xFFD5EBDD), ColorMath.mix(white, green, 0.22f))
        assertEquals(white, ColorMath.mix(white, green, 0f))
        assertEquals(green, ColorMath.mix(white, green, 1f))
    }

    @Test
    fun nowTintStops() {
        assertEquals(Color(0xFFF8F3E8), ColorMath.nowTint(15f, false))
        assertEquals(Color(0xFF15131C), ColorMath.nowTint(22f, true))
    }

    @Test
    fun nowTintBetween() {
        // Green 243.5 rounds up to 244 (half up).
        assertEquals(Color(0xFFF7F4EB), ColorMath.nowTint(12.5f, false))
    }

    @Test
    fun nowTintClamps() {
        assertEquals(Color(0xFFF2F2EF), ColorMath.nowTint(3f, false))
        assertEquals(Color(0xFF131219), ColorMath.nowTint(25f, true))
    }

    @Test
    fun zoneRampDark() {
        val ramp = ColorMath.zoneRamp(green, ink, darkCard, true)
        assertEquals(
            listOf(
                Color(0xFF294731),
                Color(0xFF306240),
                Color(0xFF378251),
                Color(0xFF3FA564),
                Color(0xFF95CEAA),
            ),
            ramp,
        )
    }

    @Test
    fun zoneRampLight() {
        val ramp = ColorMath.zoneRamp(green, ink, white, false)
        assertEquals(
            listOf(
                ColorMath.mix(white, green, 0.22f),
                ColorMath.mix(white, green, 0.42f),
                ColorMath.mix(white, green, 0.68f),
                green,
                ink,
            ),
            ramp,
        )
        assertEquals(ink, ramp[4])
    }

    @Test
    fun ttLightRamp() {
        assertEquals(
            listOf(
                Color(0xFFC7E6CF), Color(0xFF9AD3AA), Color(0xFF63BB80), Color(0xFF3FA564), Color(0xFF1F6B3C),
            ),
            ColorMath.ttLightRamp,
        )
    }
}
