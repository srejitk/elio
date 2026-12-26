package io.github.srejitk.elio.ui.theme

import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MotionTest {
    @Test fun spatial_values() {
        val s = ElioMotion.spatial<Float>()
        assertEquals(0.9f, s.dampingRatio, 0f)
        assertEquals(700f, s.stiffness, 0f)
    }

    @Test fun spatialFast_values() {
        val s = ElioMotion.spatialFast<Float>()
        assertEquals(0.9f, s.dampingRatio, 0f)
        assertEquals(1400f, s.stiffness, 0f)
    }

    @Test fun effects_values() {
        val s = ElioMotion.effects<Float>()
        assertEquals(1f, s.dampingRatio, 0f)
        assertEquals(1600f, s.stiffness, 0f)
    }

    @Test fun effectsFast_values() {
        val s = ElioMotion.effectsFast<Float>()
        assertEquals(1f, s.dampingRatio, 0f)
        assertEquals(3800f, s.stiffness, 0f)
    }

    @Test fun animations_off() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Settings.Global.putFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertTrue(ElioMotion.animationsOff(ctx))
        Settings.Global.putFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertFalse(ElioMotion.animationsOff(ctx))
    }

    @Test fun motionTokens() {
        assertEquals(0.97f, MotionTokens.PRESS_SCALE_PILL, 0f)
        assertEquals(300, MotionTokens.PRESS_MS)
        assertEquals(500, MotionTokens.ENTER_MS)
        assertEquals(10, MotionTokens.ENTER_RISE_DP)
        assertEquals(60, MotionTokens.STAGGER_MS)
        assertEquals(6, MotionTokens.STAGGER_CAP)
        assertEquals(700, MotionTokens.BAR_GROW_MS)
        assertEquals(30, MotionTokens.BAR_STAGGER_MS)
        assertEquals(800, MotionTokens.FILL_SWEEP_MS)
        assertEquals(0.6f, MotionTokens.POP_FROM, 0f)
        assertEquals(450, MotionTokens.POP_MS)
        assertEquals(2400, MotionTokens.BELL_MS)
        assertEquals(900, MotionTokens.MARKER_MS)
        assertEquals(1200, MotionTokens.PAGE_TINT_MS)
    }
}
