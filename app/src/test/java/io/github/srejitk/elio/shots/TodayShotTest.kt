package io.github.srejitk.elio.shots

import io.github.srejitk.elio.ui.screens.today.NowSamples
import io.github.srejitk.elio.ui.screens.today.TodayDesignSamples
import io.github.srejitk.elio.ui.screens.today.TodayScreen
import io.github.srejitk.elio.ui.state.TodayState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TodayShotTest {
    private fun go(state: String, s: TodayState) = shoot("today", state, height = 844) {
        TodayScreen(s, {}, {}, {}, {}, {}, {}, {}, null, {})
    }

    @Test fun s0750() = go("0750", TodayDesignSamples.s0750)

    @Test fun s1625() = go("1625", TodayDesignSamples.s1625)

    @Test fun s1830() = go("1830", TodayDesignSamples.s1830)

    @Test fun s2140() = go("2140", TodayDesignSamples.s2140)

    @Test fun s2210() = go("2210", TodayDesignSamples.s2210)

    private fun now(state: String, s: TodayState, fontScale: Float = 1f) = shoot("now", state, fontScale = fontScale, height = 1500) {
        TodayScreen(s, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun nowS1530() = now("s1530", NowSamples.s1530)

    @Test fun nowS0750() = now("s0750", NowSamples.s0750)

    @Test fun nowS1950Session() = now("s1950-session", NowSamples.s1950)

    @Test fun nowS2015Running() = now("s2015-running", NowSamples.s2015)

    @Test fun nowS2250WindDown() = now("s2250-wind-down", NowSamples.s2250)

    @Test fun nowSyncing() = now("syncing", NowSamples.syncing)

    @Test fun nowNoSleep() = now("no-sleep", NowSamples.noSleep)

    @Test fun nowNoReadings() = now("no-readings", NowSamples.noReadings)

    @Test fun nowSyncPaused() = now("sync-paused", NowSamples.syncPaused)

    @Test fun nowSyncFailed() = now("sync-failed", NowSamples.syncFailed)

    @Test fun nowS1700Room() = now("s1700-room", NowSamples.s1700Room)

    @Test fun nowS0830Walked() = now("s0830-walked", NowSamples.s0830Walked)

    @Test fun nowS0020() = now("s0020-past-bed", NowSamples.s0020)

    @Test fun nowMissed2110() = now("missed-2110", NowSamples.missed2110)

    @Test fun nowFont130() = now("font130", NowSamples.s1530, fontScale = 1.3f)
}
