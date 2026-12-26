package io.github.srejitk.elio.ui.screens.session

import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.LiveMode
import io.github.srejitk.elio.ui.state.LiveSessionState
import io.github.srejitk.elio.ui.state.RibbonSlice

/** Wed 21 Oct story: table tennis at 19:24, 210 of 560 pts spent. */
object LiveSessionSamples {
    val live = LiveSessionState(
        activity = Activity.TABLE_TENNIS, title = "Table tennis", mode = LiveMode.LIVE,
        elapsedSec = 24 * 60L, spentPts = 210, easeOffPts = 480, leftPts = 350, bpm = 128, zone = 3,
        guidance = "Right where you want to be.",
        tips = listOf("Drink between games. A few sips each time."),
    )
    val strapLost = live.copy(mode = LiveMode.STRAP_LOST, bpm = null, zone = null, guidance = "Strap signal lost. Keep playing.",
        tips = listOf("Drink between games. A few sips each time.", "Strap not connected. Keep it on, Elio reconnects on its own."))

    /** No strap: a watch-only walk, zones come later. */
    val noStrap = live.copy(mode = LiveMode.LIVE, bpm = null, zone = null, zonesPending = true,
        guidance = "No strap. Points are estimated.", tips = listOf("Drink between games. A few sips each time."))
    val paused = live.copy(mode = LiveMode.PAUSED, guidance = "Paused. Points are not counting.")
    val run = live.copy(activity = Activity.RUN, title = "Run")
    val strength = live.copy(activity = Activity.STRENGTH, title = "Strength")
}

/** The round-6 live boards on the made-up sample story: table tennis, 14:35 in, 82 of 280 pts, ease off at 238. */
object LiveDesign {
    private val bounds = listOf(125, 137, 150, 162)
    private val wave = listOf(118, 121, 126, 131, 135, 139, 142, 145, 148, 152, 147, 143, 140, 138, 141, 144, 149, 155, 158, 151)
    private val bars = List(60) { i -> wave[i % wave.size] + (i * 7 % 5) - 2 }

    /** Table tennis at 14:35: 142 bpm in zone 3, 82 of 280, about 11 min to the line. */
    val story = LiveSessionState(
        activity = Activity.TABLE_TENNIS, title = "Table tennis", mode = LiveMode.LIVE,
        elapsedSec = 14 * 60 + 35L, spentPts = 82, easeOffPts = 238, leftPts = 198, bpm = 142, zone = 3,
        guidance = "Hard but fine. Keep it here.", tips = listOf("Drink between games"), tip = "Drink between games",
        ribbon = listOf(RibbonSlice(2, 14f), RibbonSlice(3, 40f), RibbonSlice(4, 12f), RibbonSlice(3, 16f)),
        easeOffMin = 11, planPts = 280, hrBars = bars, zoneBounds = bounds, targetZones = 2..4, avgBpm = 142, peakBpm = 158,
    )
    val default = story
    val paused = story.copy(mode = LiveMode.PAUSED, bpm = null, zone = null, guidance = "Points stop until you resume. 156 pts left before you should ease off.", easeOffMin = null)
    val strapLost = story.copy(mode = LiveMode.STRAP_LOST, bpm = null, zone = null, avgBpm = null, hrBars = bars.take(40),
        guidance = "Strap lost. Points are estimated until it reconnects.")
    val easeOffSoon = story.copy(spentPts = 224, leftPts = 56, easeOffMin = 2, bpm = 150, zone = 4,
        guidance = "Ease off soon. About 2 min at this pace.",
        ribbon = story.ribbon + RibbonSlice(4, 140f))
    val pastLine = story.copy(elapsedSec = 21 * 60 + 10L, spentPts = 252, leftPts = 28, easeOffMin = 0, bpm = 152, zone = 4,
        guidance = "Ease off now. You've reached today's line.",
        ribbon = listOf(RibbonSlice(3, 120f), RibbonSlice(4, 100f), RibbonSlice(2, 32f)))
    val easyRun = story.copy(activity = Activity.RUN, title = "Easy run", elapsedSec = 10 * 60L, spentPts = 64, planPts = 190, easeOffPts = 162,
        leftPts = 126, bpm = 132, zone = 2, targetZones = 2..2, easeOffMin = 14, guidance = "Right in zone 2. Hold this pace.",
        tips = listOf("Walk 30 s if you go over zone 2"), tip = "Walk 30 s if you go over zone 2", avgBpm = 131, peakBpm = 138,
        ribbon = listOf(RibbonSlice(2, 50f), RibbonSlice(3, 14f)))
    val walk = story.copy(activity = Activity.WALK, title = "Walk", elapsedSec = 15 * 60L, spentPts = 38, planPts = 90, easeOffPts = 77,
        leftPts = 52, bpm = 114, zone = 1, targetZones = 1..2, easeOffMin = 20, guidance = "Good pace. Keep it here.",
        tips = listOf("Brisk enough to talk, not to sing"), tip = "Brisk enough to talk, not to sing", avgBpm = 112, peakBpm = 121, steps = 1_620,
        ribbon = listOf(RibbonSlice(1, 38f)))

    /** Real use before the strap wiring lands: no bars, no bounds. */
    val emptyHr = story.copy(hrBars = emptyList(), zoneBounds = emptyList(), targetZones = null, avgBpm = null, peakBpm = null)
}
