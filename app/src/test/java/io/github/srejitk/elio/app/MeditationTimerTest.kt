package io.github.srejitk.elio.app

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MeditationTimerTest {
    @get:Rule val rule = createComposeRule()

    @Test fun remainingTimeSurvivesARestore() {
        val tester = StateRestorationTester(rule)
        var timer: MeditationTimer? = null
        tester.setContent {
            val t = rememberMeditationTimer()
            timer = t
            Text("left ${t.left}")
        }
        rule.runOnIdle {
            timer?.left = 480
            timer?.ended = true
            timer?.hrStart = 72
        }
        val before = timer
        tester.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("left 480").assertExists()
        rule.runOnIdle {
            assertTrue(timer !== before)
            assertEquals(600, timer?.total)
            assertEquals(480, timer?.left)
            assertEquals(true, timer?.ended)
            assertEquals(72, timer?.hrStart)
        }
    }

    @Test fun ticksAgainstTheClockNotACounter() = runBlocking {
        val t = MeditationTimer(total = 600, left = 600, running = true)
        // each look at the clock is 90 s later: a counter would need 600 steps, the deadline needs 7
        var now = 0L
        var looks = 0
        val finished = t.tick(nowMs = { looks++; now.also { now += 90_000 } }, stepMs = 1)
        assertTrue(finished)
        assertEquals(0, t.left)
        assertFalse(t.running)
        assertTrue("looked $looks times", looks <= 9)
    }

    @Test fun aStoppedTimerDoesNotFinish() = runBlocking {
        val t = MeditationTimer(left = 480)
        assertFalse(t.tick(nowMs = { 0L }, stepMs = 1))
        assertEquals(480, t.left)
    }

    @Test fun endEarlyKeepsTheTimeAndResetClearsIt() {
        val t = MeditationTimer(left = 480, running = true)
        t.noteHr(null)
        assertNull(t.hrStart)
        t.noteHr(72)
        t.noteHr(64) // only the first counts
        assertEquals(72, t.hrStart)
        t.endEarly()
        assertTrue(t.ended)
        assertFalse(t.running)
        assertEquals(480, t.left)
        t.noteHr(60) // not running: ignored
        t.reset()
        assertEquals(600, t.left)
        assertFalse(t.ended)
        assertNull(t.hrStart)
    }
}
