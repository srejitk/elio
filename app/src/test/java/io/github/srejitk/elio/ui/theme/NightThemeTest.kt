package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NightThemeTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun mapsNightPalette() {
        var c: EbColors? = null
        rule.setContent { ElioTheme(false) { NightTheme { c = ElioTheme.colors } } }
        rule.waitForIdle()
        val got = c!!
        assertTrue(got.isDark)
        assertEquals(Color(0xFF131217), got.base)
        assertEquals(Color(0xFF1E1D25), got.card)
        assertEquals(Color(0xFFF3F0E9), got.text1)
        assertEquals(Color(0xFF8F8CD3), got.sleep.fill)
        assertEquals(Color(0xFF0C0B10), got.sunk)
        assertEquals(Color(0xFF2C2B35), got.divider)
    }
}
