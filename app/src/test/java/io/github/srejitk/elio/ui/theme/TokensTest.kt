package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokensTest {
    private val L = EbColors.Light
    private val D = EbColors.Dark

    @Test fun lightSceneTop() = assertEquals(Color(0xFFE6E8E5), L.scene.top)

    @Test fun darkCaffeineFill() = assertEquals(Color(0xFFE3A21A), D.caffeine.fill)

    @Test fun lightDeepStage() = assertEquals(Color(0xFF3D3A78), L.stages.deep)

    @Test fun darkSceneTop() = assertEquals(Color(0xFF27241E), D.scene.top)

    @Test fun lightTableTennisFill() = assertEquals(Color(0xFF3FA564), L.tableTennis.fill)

    @Test fun darkBaseAndCard() {
        assertEquals(Color(0xFF17140F), D.base)
        assertEquals(Color(0xFF201F1B), D.card)
        assertEquals(Color(0xFFF2F0E9), D.text1)
    }

    @Test fun stagesD4() {
        assertEquals(Color(0xFFB9B7E0), L.stages.light)
        assertEquals(Color(0xFF7C79C9), L.stages.rem)
        assertEquals(Color(0xFF3D3A78), L.stages.deep)
        assertEquals(Color(0xFFC4C2EE), D.stages.deep)
        assertEquals(Color(0xFF5E5BA0), D.stages.light)
        assertEquals(Color(0xFF7C79C9), D.stages.rem)
        assertEquals(Color(0xFFE9A08F), L.stages.awake)
        assertEquals(Color(0xFFE9A08F), D.stages.awake)
    }

    @Test fun tableTennisDark() {
        assertEquals(Color(0xFF3FA564), D.tableTennis.fill)
        assertEquals(Color(0xFF1C3324), D.tableTennis.tint)
        assertEquals(Color(0xFF8FD4A6), D.tableTennis.ink)
    }

    @Test fun recoveryDarkInk() {
        assertEquals(Color(0xFF7FD0D8), D.meditation.ink)
        assertEquals(Color(0xFF143236), D.meditation.tint)
    }

    @Test fun focusPanel() {
        assertEquals(Color(0xFF1D241F), L.focus.bg)
        assertEquals(Color(0xFF1B2E22), D.focus.bg)
        assertEquals(Color(0x299AD3AA), D.focus.ring)
    }

    @Test fun nightPalette() {
        assertEquals(L.night, D.night)
        assertEquals(Color(0xFF131217), L.night.bg)
        assertEquals(Color(0xFF1E1D25), L.night.card)
    }

    @Test fun snackbarFlips() {
        assertEquals(Color(0xFF1D241F), L.snackbar.bg)
        assertEquals(Color(0xFFF2F0E9), D.snackbar.bg)
        assertEquals(Color(0xFF1F6B3C), D.snackbar.accent)
    }

    @Test fun isDark() {
        assertFalse(L.isDark)
        assertTrue(D.isDark)
    }

    @Test fun coreValues() {
        assertEquals(Color(0xFFEEEEEA), L.sunk)
        assertEquals(Color(0xFF2B2A25), D.sunk)
        assertEquals(Color(0xFF34332D), D.card2)
        assertEquals(Color(0xFF8A938D), L.text3)
        assertEquals(Color(0xFFD6D3CA), D.text2Strong)
        assertEquals(Color(0xFFB8BDB9), L.everyday)
        assertEquals(Color(0xFF6E6B64), D.everyday)
        assertEquals(Color(0xFFF2F0E9), D.pill)
        assertEquals(Color(0xFF1D241F), D.pillInk)
        assertEquals(Color(0x1F1D241F), L.chipRing)
        assertEquals(Color(0x1AF2F0E9), D.grid)
        assertEquals(Color(0x7A0A0A08), L.sheetScrim)
        assertEquals(Color(0x7A0A0A08), D.sheetScrim)
        assertEquals(Color(0x141D241F), L.divider)
        assertEquals(Color(0x40F2F0E9), D.reserve)
    }

    @Test fun ruleDefaultsToInkAt15Percent() {
        assertEquals(L.sleep.ink.copy(alpha = 0.15f), L.sleep.rule)
        assertEquals(D.walk.ink.copy(alpha = 0.15f), D.walk.rule)
    }

    @Test fun walkAndRunDark() {
        assertEquals(Color(0xFF3D201B), D.walk.tint)
        assertEquals(Color(0xFF2A0E08), D.walk.pillInk)
        assertEquals(Color(0xFFD65A92), D.run.fill)
    }
}
