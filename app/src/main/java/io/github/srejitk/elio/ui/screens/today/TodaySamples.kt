package io.github.srejitk.elio.ui.screens.today

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.*
import io.github.srejitk.elio.ui.theme.ElioTheme

/** Wed 21 Oct story. */
object TodaySamples {
    val normal = TodayState(
        TodayMode.NORMAL, "Wednesday 21 Oct · slept 7h 20", "Save your legs for 19:00", 840, 900, Tone.NORMAL,
        listOf(Segment(Activity.WALK, 60, false), Segment(Activity.TABLE_TENNIS, 560, true), Segment(null, 280, true)),
        listOf(
            SessionRowUi("w", Activity.WALK, "Walk", "07:30 · 20 min · done", 60, true),
            SessionRowUi("tt", Activity.TABLE_TENNIS, "Table tennis", "19:00 · 75 min · main event", 560, false),
        ),
        "Room for 20 min of walking", listOf(Activity.WALK, Activity.RUN, Activity.MEDITATION), null, 7, null,
    )
    val firstWeek = normal.copy(mode = TodayMode.FIRST_WEEK, tone = Tone.ESTIMATED, nightsLearned = 2,
        learning = io.github.srejitk.elio.ui.state.LearningUi("Learning your baseline \u00b7 night 2 of 14",
            "Sleep need is a standard 8h 00 until night 3. Points are estimated for the first week."))

    /** The baseline in its three stages, for the 4.1 screenshots: no nights, night 3, night 10. */
    val learning0 = firstWeek.copy(nightsLearned = 0, learning = io.github.srejitk.elio.ui.state.LearningUi("Learning your baseline \u00b7 no nights yet", "Sleep need is a standard 8h 00 until night 3. Points are estimated for the first week."))
    val learning3 = firstWeek.copy(nightsLearned = 3, learning = io.github.srejitk.elio.ui.state.LearningUi("Learning your baseline \u00b7 night 3 of 14", "Sleep need 7h 50, from your nights so far. Points are estimated for the first week."))
    val learning10 = normal.copy(nightsLearned = 10, learning = io.github.srejitk.elio.ui.state.LearningUi("Learning your baseline \u00b7 night 10 of 14", "Sleep need 7h 45, from your nights so far. Recovery signals start at night 14."))
    val loading = normal.copy(mode = TodayMode.LOADING)
    val notSynced = normal.copy(mode = TodayMode.NOT_SYNCED, tone = Tone.ESTIMATED, directive = "Rest day. Nothing to hit.")
}

/** The five design states (Sat 7 Nov): 0750, 1625, 1830, 2140, 2210. */
object TodayDesignSamples {
    // x = (hour - 6) / 18 over the 06..24 waking span; the design's alertness curve (hour, 0..1)
    private val pts = listOf(6f to .16f, 7.5f to .36f, 9f to .78f, 10.3f to .95f, 11.5f to .86f, 13f to .68f, 14.5f to .6f,
        16.25f to .44f, 17.6f to .36f, 19f to .46f, 20.5f to .72f, 21.7f to .74f, 23f to .52f, 25f to .22f, 26.4f to .1f, 27f to .05f)

    private fun curve() = (0..126).map { i ->
        val h = 6f + i * 0.1667f
        val k = pts.indexOfLast { it.first <= h }.coerceAtMost(pts.size - 2)
        val (h0, v0) = pts[k]; val (h1, v1) = pts[k + 1]
        (h - 6f) / 18f to v0 + (v1 - v0) * ((h - h0) / (h1 - h0)).coerceIn(0f, 1f)
    }

    private fun wins() = listOf(
        Triple("Warm-up", 6f, 9f), Triple("Sharp", 9f, 11.5f), Triple("Steady", 11.5f, 16.25f),
        Triple("Dip", 16.25f, 20f), Triple("Second wind", 20f, 25f),
    ).map { (n, a, b) -> WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, n, (a - 6f) / 18f, (b - 6f) / 18f) }

    private fun strip(nowH: Float) = EnergyStripUi("Energy", curve(), (nowH - 6f) / 18f, wins(), emptyList(),
        (19.92f - 6f) / 18f, (26.42f - 6f) / 18f, "")

    private fun day(nowH: Float, left: Int, directive: String, sub: String, segs: List<Segment>, rows: List<SessionRowUi>, ml: Int) =
        TodayState(TodayMode.NORMAL, "Saturday 7 Nov \u00b7 slept 7h 29", directive, left, 300, Tone.NORMAL, segs, rows, sub,
            emptyList(), strip(nowH), 7, null, WaterUi(ml, 2900, "%,d of 2,900 ml".format(ml), "", ml / 2900f))

    private val ttAsk = SessionRowUi("tt", Activity.TABLE_TENNIS, "Table tennis", "20:00 \u00b7 25 min", 0, false)
    private val ttDone = SessionRowUi("td", Activity.TABLE_TENNIS, "Table tennis", "20:12 \u00b7 done", 280, true)

    val s0750 = day(7.833f, 300, "Warm up, then go sharp", "A 20-min walk at 08:40 sets\u00a0you\u00a0up. Coffee\u00a0from\u00a008:30.",
        listOf(Segment(Activity.WALK, 50, true), Segment(null, 230, true), Segment(null, 20, true)),
        listOf(SessionRowUi("w", Activity.WALK, "Walk", "08:40 \u00b7 20 min", 0, false)), 0)
    val s1625 = day(16.417f, 300, "Easy until the evening", "Room for 25 min of table tennis or 35 min of running.",
        listOf(Segment(Activity.TABLE_TENNIS, 280, true), Segment(null, 20, true)), listOf(ttAsk), 0)
    val s1830 = day(18.5f, 160, "Good start. Save the rest.", "12 min of table tennis is done. Another 13 min at 20:00 finishes the day.",
        listOf(Segment(Activity.TABLE_TENNIS, 140, false), Segment(Activity.TABLE_TENNIS, 140, true), Segment(null, 20, true)),
        listOf(SessionRowUi("td", Activity.TABLE_TENNIS, "Table tennis", "16:30 \u00b7 12 min \u00b7 done", 140, true),
            ttAsk.copy(subtitle = "20:00 \u00b7 13 min")), 1000)
    val s2140 = day(21.667f, 20, "Nicely done. Ease off now.", "Table tennis done, budget met. Your phone buzzes softly when it's time to wind down.",
        listOf(Segment(Activity.TABLE_TENNIS, 280, false), Segment(null, 20, true)), listOf(ttDone), 1750)
    val s2210 = day(22.167f, -30, "A full day. Rest counts too.", "An early night keeps tomorrow steady.",
        listOf(Segment(Activity.TABLE_TENNIS, 280, false), Segment(Activity.WALK, 20, false)), listOf(ttDone), 2250)
}

/** The Now story for Mon 14 Dec (made up): hero, note and moment come from [NowRules] and [TodayBuilder], never typed here. */
object NowSamples {
    private fun x(min: Int) = (min / 60f - 6f) / 18f
    private val tt = PlannedSession(Activity.TABLE_TENNIS, "Table tennis", 1200, 45, 280)

    private fun hhmm(min: Int) = "%02d:%02d".format(min / 60, min % 60)

    /**
     * One moment of the day: [phase] of the 20:00 table tennis, with whatever edge-state ingredients are given.
     * Points follow the story: walks 240 (08:45, 13:15), everyday movement climbing to 73, table tennis planned 280 and scored 264.
     */
    fun at(
        min: Int, phase: SessionPhase = SessionPhase.PLANNED, mode: TodayMode = TodayMode.NORMAL, staleAt: String? = null,
        sync: SyncNoteUi? = null, check: SleepCheckUi? = null, runningMin: Int = 0, ml: Int = 1250, slept: Boolean = true,
        session: PlannedSession = tt, walkEnds: List<Int> = emptyList(),
    ): TodayState {
        val input = NowInput(min, session, phase, runningMin, donePts = 264, spare = 323, lastCallMin = 860, coffeeNowMg = 12, walkEnds = walkEnds)
        val base = TodayDesignSamples.s1625
        val strip = base.strip!!.copy(
            nowX = x(min), lastCallX = x(860), bedX = x(1410), coffeeXs = if (min > 510) listOf(x(510)) else emptyList(),
            windows = listOf(WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, "Warm-up", 0f, x(540)),
                WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, "Dip", x(870), x(990)),
                WindowUi(io.github.srejitk.elio.engine.WindowKind.SHARP, "Second wind", x(1200), 1f)))
        val running = phase == SessionPhase.RUNNING
        val done = phase == SessionPhase.DONE
        val missed = phase == SessionPhase.MISSED
        val fresh = min < 525
        val walks = if (min >= 1065) 240 else if (min >= 795) 240 else if (min >= 525) 120 else 0
        val everyday = when { min < 525 -> 0; min < 1000 -> 45; min < 1300 -> 70; else -> 73 }
        val ttPts = if (done) 264 else 280
        val segs = buildList {
            if (fresh) add(Segment(Activity.WALK, 240, true)) else add(Segment(Activity.WALK, walks, false))
            if (everyday > 0) add(Segment(Activity.EVERYDAY, everyday, false))
            val used = (if (fresh) 0 else walks) + everyday
            val planned = if (fresh) 240 else 0
            if (!missed) add(Segment(Activity.TABLE_TENNIS, ttPts, !done))
            add(Segment(null, 900 - used - planned - (if (missed) 0 else ttPts), true))
        }
        val left = 900 - (if (fresh) 0 else walks) - everyday - (if (done) ttPts else 0)
        val room = when {
            fresh -> "Two walks and table tennis fit today."
            running -> "Table tennis is running. Elio counts its points live."
            done -> "Table tennis is done, 264 of 280 planned. The rest stays spare."
            missed -> "Table tennis hasn\u2019t started. 45 min still fits before wind-down."
            min >= 1100 -> "280 pts are set aside for table tennis at 20:00."
            else -> "Room for 25 min of walking before table tennis."
        }
        val date = "Mon 14 Dec"
        val dateLine = if (!slept) "$date \u00b7 no sleep recorded" else if (mode == TodayMode.NOT_SYNCED) date else "$date \u00b7 slept 7h 29"
        val dataAge = staleAt?.let { DataAgeUi("No new readings since $it. Open Zepp to sync your strap; the plan is from older data.", true) }
        val tone = if (mode == TodayMode.NORMAL) Tone.NORMAL else Tone.ESTIMATED
        val bpm = when { running -> 142; min >= 1260 -> 64; min < 600 -> 61; else -> 73 }
        return TodayState(mode, dateLine, "", left, 900, tone, segs,
            listOf(SessionRowUi("tt", Activity.TABLE_TENNIS, "Table tennis", "20:00 \u00b7 45 min", ttPts, done)),
            room, listOf(Activity.WALK, Activity.RUN, Activity.MEDITATION),
            strip, 60, if (running) "tt" else null,
            WaterUi(ml, 2900, "%,d of 2,900 ml".format(ml), if (ml == 1250) "250 ml behind pace" else "", ml / 2900f),
            sleepCheck = check, dataAge = dataAge, syncNote = sync, nowMin = min,
            moment = NowRules.moment(input), hero = NowRules.hero(input), heartBpm = bpm,
            note = TodayBuilder.nowNote(mode, staleAt, sync, check),
        )
    }

    val s1530 = at(930)
    val s0750 = at(470, SessionPhase.NONE, ml = 0)
    val s1950 = at(1190, ml = 1750)
    val s2015 = at(1215, SessionPhase.RUNNING, runningMin = 15, ml = 1750)
    val s2250 = at(1370, SessionPhase.DONE, ml = 2250)
    val syncing = at(930, mode = TodayMode.NOT_SYNCED)
    val noSleep = at(930, slept = false, check = SleepCheckUi("No sleep recorded last night", "Elio is treating it as a night awake."))
    val noReadings = at(930, staleAt = "yesterday 08:40")
    val syncPaused = at(930, sync = SyncNoteUi("Background sync is paused", "Elio can't refresh in the background. Open the app to catch up."))
    val syncFailed = at(930, sync = SyncNoteUi("Background sync didn\u2019t finish", "The last one, at 14:10, stopped partway. Elio tries again within the hour, or you can refresh now.", failed = true))

    /** What the plan really offers: room for a session, with a latest start and no set time. */
    val s1700Room = at(1020, session = tt.copy(startMin = 1020, untilMin = 1290))
    val s0830Walked = at(510, SessionPhase.NONE, ml = 250, walkEnds = listOf(505))
    val s0020 = at(1460, SessionPhase.DONE, ml = 2250)
    val missed2110 = at(1270, SessionPhase.MISSED, ml = 1750)
}

@Composable private fun Show(dark: Boolean, s: TodayState) = ElioTheme(dark) { TodayScreen(s, {}, {}, {}, {}, {}, {}, {}) }

@Preview(showBackground = true) @Composable private fun TodayLight() = Show(false, TodaySamples.normal)

@Preview(showBackground = true, backgroundColor = 0xFF151411) @Composable private fun TodayDark() = Show(true, TodaySamples.normal)
