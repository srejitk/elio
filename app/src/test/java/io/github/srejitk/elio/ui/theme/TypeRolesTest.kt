package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TypeRolesTest {
    private data class Row(
        val style: TextStyle,
        val size: Int,
        val weight: Int,
        val line: Int,
        val track: Float,
    )

    private val rows = mapOf(
        "numeralLive" to Row(EbType.numeralLive, 72, 600, 76, -2f),
        "numeralNight" to Row(EbType.numeralNight, 64, 600, 68, -2f),
        "numeralResult" to Row(EbType.numeralResult, 44, 600, 46, -1.2f),
        "figure" to Row(EbType.figure, 34, 600, 38, -0.8f),
        "heroLarge" to Row(EbType.heroLarge, 30, 600, 35, -0.6f),
        "heroHeadline" to Row(EbType.heroHeadline, 28, 600, 33, -0.5f),
        "pageTitle" to Row(EbType.pageTitle, 26, 600, 32, -0.4f),
        "cardFigure" to Row(EbType.cardFigure, 22, 600, 28, -0.3f),
        "stepTitle" to Row(EbType.stepTitle, 20, 600, 26, 0f),
        "guidance" to Row(EbType.guidance, 17, 500, 23, 0f),
        "buttonLarge" to Row(EbType.buttonLarge, 17, 600, 22, 0f),
        "headerTitle" to Row(EbType.headerTitle, 16, 600, 20, 0f),
        "button" to Row(EbType.button, 16, 600, 20, 0f),
        "bodyLarge" to Row(EbType.bodyLarge, 16, 400, 22, 0f),
        "cardTitle" to Row(EbType.cardTitle, 15, 600, 20, 0f),
        "body" to Row(EbType.body, 14, 400, 20, 0f),
        "headerDetail" to Row(EbType.headerDetail, 13, 400, 18, 0f),
        "eyebrow" to Row(EbType.eyebrow, 13, 600, 18, 0f),
        "chip" to Row(EbType.chip, 13, 600, 18, 0f),
        "caps" to Row(EbType.caps, 12, 700, 16, 0.5f),
        "axis" to Row(EbType.axis, 12, 500, 16, 0f),
        "chartLabel" to Row(EbType.chartLabel, 11, 600, 14, 0f),
        "chartMicro" to Row(EbType.chartMicro, 10, 600, 12, 0f),
    )

    @Test fun heroHeadline() {
        val s = EbType.heroHeadline
        assertEquals(28.sp, s.fontSize)
        assertEquals(FontWeight(600), s.fontWeight)
        assertEquals(33.sp, s.lineHeight)
        assertEquals((-0.5f).sp, s.letterSpacing)
    }

    @Test fun everyRoleTnum() {
        assertEquals(23, rows.size)
        rows.forEach { (name, row) ->
            assertEquals("$name fontFeatureSettings", "tnum", row.style.fontFeatureSettings)
            assertSame("$name fontFamily", ElioFont, row.style.fontFamily)
        }
    }

    @Test fun rolesMatchTable() {
        rows.filterKeys { it != "body" }.forEach { (name, row) ->
            assertEquals("$name size", row.size.sp, row.style.fontSize)
            assertEquals("$name weight", FontWeight(row.weight), row.style.fontWeight)
            assertEquals("$name line", row.line.sp, row.style.lineHeight)
            assertEquals("$name tracking", row.track.sp, row.style.letterSpacing)
        }
    }

    @Test fun bodyKeepsEmTracking() {
        val s = EbType.body
        assertEquals(14.sp, s.fontSize)
        assertEquals(FontWeight(400), s.fontWeight)
        assertEquals(20.sp, s.lineHeight)
        assertTrue(s.letterSpacing.isEm)
        assertEquals(0f, s.letterSpacing.value, 0f)
    }

    @Test fun capsRole() {
        val s = EbType.caps
        assertEquals(12.sp, s.fontSize)
        assertEquals(FontWeight(700), s.fontWeight)
        assertEquals(16.sp, s.lineHeight)
        assertEquals(0.5f.sp, s.letterSpacing)
    }
}
