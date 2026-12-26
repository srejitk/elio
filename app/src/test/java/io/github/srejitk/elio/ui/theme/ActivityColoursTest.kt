package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ActivityColoursTest {

    private val L = EbColors.Light
    private val D = EbColors.Dark

    @Test
    fun boardActivityColours() {
        assertEquals(Color(0xFF2E7C95), L.badminton.line)
        assertEquals(Color(0xFF3D97B3), D.badminton.line)
        assertEquals(Color(0xFFC2407A), L.run.line)
        assertEquals(Color(0xFFD65A92), D.run.line)
    }

    @Test
    fun inkReadsOnTint() {
        val pairs = listOf(
            "run light" to L.run,
            "run dark" to D.run,
            "badminton light" to L.badminton,
            "badminton dark" to D.badminton,
        )
        for ((name, c) in pairs) {
            val ratio = contrast(c.ink, c.tint)
            assertTrue("$name contrast $ratio < 4.5", ratio >= 4.5)
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double {
            val x = v.toDouble()
            return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }
}
