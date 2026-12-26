package io.github.srejitk.elio.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.GlobalScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundsTest {
    @Test fun log_needs_touch_sounds() = assertFalse(cueAllowed(Cue.LOG, ringerNormal = true, touchSounds = false, soundsOn = true))

    @Test fun bell_ignores_touch_sounds() = assertTrue(cueAllowed(Cue.BELL, ringerNormal = true, touchSounds = false, soundsOn = true))

    @Test fun silent_ringer_blocks() = assertFalse(cueAllowed(Cue.GOAL, ringerNormal = false, touchSounds = true, soundsOn = true))

    @Test fun sounds_off_blocks_all() {
        for (c in Cue.entries) {
            for (r in listOf(true, false)) {
                for (t in listOf(true, false)) {
                    assertFalse(cueAllowed(c, r, t, soundsOn = false))
                }
            }
        }
    }

    @Test fun missing_resource_is_silent() {
        val p = SoundPlayer(ApplicationProvider.getApplicationContext())
        for (c in Cue.entries) p.play(c, true)
        p.release()
    }

    @Test fun feedback_cue_calls_player() {
        val got = mutableListOf<Cue>()
        var haptics = 0
        val h = object : HapticFeedback { override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { haptics++ } }

        @Suppress("OPT_IN_USAGE")
        val fb = SnackbarFeedback(SnackbarHostState(), GlobalScope, h) { got += it }
        fb.cue(Cue.LOG)
        assertEquals(listOf(Cue.LOG), got)
        assertEquals(0, haptics)
    }
}
