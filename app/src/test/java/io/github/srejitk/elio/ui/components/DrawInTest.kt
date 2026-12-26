package io.github.srejitk.elio.ui.components

import androidx.compose.runtime.State
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DrawInTest {
    @get:Rule val rule = createComposeRule()

    @Test fun off_snaps() {
        lateinit var s: State<Float>
        rule.setContent { s = rememberReveal(play = true, animationsOff = true) }
        assertEquals(1f, s.value, 0f)
    }

    @Test fun play_starts_zero() {
        lateinit var s: State<Float>
        rule.mainClock.autoAdvance = false
        rule.setContent { s = rememberReveal(play = true, animationsOff = false) }
        assertEquals(0f, s.value, 0f)
        rule.mainClock.advanceTimeBy(600)
        assertEquals(1f, s.value, 0f)
    }

    @Test fun pending_is_pure() {
        val g = DrawInGate()
        assertTrue(g.pending(1, "a")); assertTrue(g.pending(1, "a"))
        g.markPlayed(1, "a"); assertFalse(g.pending(1, "a")); assertTrue(g.pending(1, "b"))
    }

    @Test fun unsettled_pending_reads_zero() {
        lateinit var s: State<Float>
        rule.setContent { s = rememberReveal(play = false, animationsOff = false, hold = true) }
        rule.waitForIdle()
        assertEquals(0f, s.value, 0f)
    }

    @Test fun played_reads_one() {
        lateinit var s: State<Float>
        rule.setContent { s = rememberReveal(play = false, animationsOff = false, hold = false) }
        rule.waitForIdle()
        assertEquals(1f, s.value, 0f)
    }
}
