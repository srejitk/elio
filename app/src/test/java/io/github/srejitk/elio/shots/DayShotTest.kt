package io.github.srejitk.elio.shots

import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.screens.week.DayDetailScreen
import io.github.srejitk.elio.ui.screens.week.DayLine
import io.github.srejitk.elio.ui.screens.week.DayMark
import io.github.srejitk.elio.ui.state.DayBlockKind
import io.github.srejitk.elio.ui.state.DayBlockUi
import io.github.srejitk.elio.ui.state.DayDetailState
import io.github.srejitk.elio.ui.state.DayTileUi
import io.github.srejitk.elio.ui.state.DayTone
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.state.SessionRowUi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Past-day samples: the made-up Thu 10 Dec and two quieter days. */
object DayShotStates {
    private fun d(n: Int) = LocalDate.of(2026, 12, n)
    private fun tiles(on: Int, pts: Map<Int, Int>) = listOf(8 to "Tue", 9 to "Wed", 10 to "Thu", 11 to "Fri", 12 to "Sat", 13 to "Sun", 14 to "Mon").map { (n, dow) ->
        val p = pts[n] ?: 0
        DayTileUi(d(n), dow, n.toString(), (p / 900f).coerceIn(0f, 1f), p > 900, n == 14, selected = n == on)
    }
    private fun row(id: String, a: Activity, t: String, sub: String, pts: Int, open: Boolean = true) = SessionRowUi(id, a, t, sub, pts, true, canOpen = open)
    private val pts = mapOf(8 to 820, 9 to 640, 10 to 910, 11 to 700, 12 to 1020, 13 to 560)

    /** Thu 10 Dec: 910 pts after a 3h 52 night. */
    val bigDay = DayDetailState(
        "Thursday 10 December",
        listOf(row("w1", Activity.WALK, "Walk", "08:45 · 30 min", 120), row("w2", Activity.WALK, "Walk", "13:15 · 30 min", 120),
            row("b", Activity.BADMINTON, "Badminton", "19:00 · 1h 00", 560), row("e", Activity.EVERYDAY, "Everyday movement", "10,450 steps across the day", 110, open = false)),
        "", "", 910, 900, listOf(Segment(Activity.WALK, 120, false), Segment(Activity.WALK, 120, false), Segment(Activity.BADMINTON, 560, false), Segment(Activity.EVERYDAY, 110, false)),
        "Night into Thursday", "3h 52", "00:36", "04:50", nightSub = "Up 04:50 · 3h 30 short",
        headline = "A big day, after a short night.", sub = "The night before ran 3h 30 under your need.",
        tone = DayTone.AMBER, eyebrow = "Thu 10 Dec · 910 pts · 3h 52 asleep", strip = tiles(10, pts),
        blocks = listOf(
            DayBlockUi(DayBlockKind.NIGHT, .6f, 4.83f, 0f, null, null, null, "Night into Thursday · in bed 00:36, up 04:50 · 3h 52 asleep, 3h 30 short."),
            DayBlockUi(DayBlockKind.SESSION, 8.75f, 9.25f, 4f, Activity.WALK, "w1", null, "08:45 · Walk · 30 min · 120 pts. Easy."),
            DayBlockUi(DayBlockKind.SESSION, 13.25f, 13.75f, 4f, Activity.WALK, "w2", null, "13:15 · Walk · 30 min · 120 pts. Easy."),
            DayBlockUi(DayBlockKind.SESSION, 19f, 20f, 9.33f, Activity.BADMINTON, "b", "Longest badminton", "19:00 · Badminton · 1h 00 · 560 pts. Hard going for most of it."),
            DayBlockUi(DayBlockKind.BED, 23.6f, 28f, 0f, null, null, "Bed 23:36", "Bed 23:36, on time.")),
        readingDefault = "Longest: badminton, 1h 00 at 19:00. Taller blocks were harder going.",
        pointsNote = "10 over budget, on a short night. Elio would have said keep it easy.",
        nightShortMin = 210, needMin = 442, asleepMin = 232,
        metrics = listOf("Steps" to "10,450", "HRV" to "49 ms · below your range", "Resting heart" to "66 bpm"),
    )

    /** Sun 13 Dec: a steady day after a night close to the need. */
    val steady = DayDetailState(
        "Sunday 13 December", listOf(row("w", Activity.WALK, "Walk", "10:00 · 1h 30", 360), row("e", Activity.EVERYDAY, "Everyday movement", "12,050 steps across the day", 200, open = false)),
        "", "", 560, 900, listOf(Segment(Activity.WALK, 360, false), Segment(Activity.EVERYDAY, 200, false)),
        "Night into Sunday", "7h 14", "23:18", "07:45", nightSub = "Up 07:45 · 8 min short",
        headline = "A steady day.", sub = "After a night close to your need.", tone = DayTone.OK, eyebrow = "Sun 13 Dec · 560 pts · 7h 14 asleep",
        strip = tiles(13, pts),
        blocks = listOf(
            DayBlockUi(DayBlockKind.NIGHT, 0f, 7.75f, 0f, null, null, null, "Night into Sunday · in bed 23:18, up 07:45 · 7h 14 asleep, 8 min short."),
            DayBlockUi(DayBlockKind.SESSION, 10f, 11.5f, 4f, Activity.WALK, "w", null, "10:00 · Walk · 1h 30 · 360 pts. Easy."),
            DayBlockUi(DayBlockKind.BED, 23.67f, 28f, 0f, null, null, "Bed 23:40", "Bed 23:40, on time.")),
        readingDefault = "One session: walk, 1h 30. Taller blocks were harder going.", pointsNote = "340 left at bedtime.",
        needMin = 442, asleepMin = 434, metrics = listOf("Steps" to "12,050", "HRV" to "58 ms · in your range", "Resting heart" to "60 bpm"),
    )

    /** Fri 11 Dec made quiet: three light walks and a 6h 39 night. */
    val quiet = DayDetailState(
        "Friday 11 December", listOf(row("a", Activity.WALK, "Walk", "08:30 · 20 min", 45), row("b", Activity.WALK, "Walk", "13:15 · 16 min", 30), row("e", Activity.EVERYDAY, "Everyday movement", "6,100 steps across the day", 50, open = false)),
        "", "", 125, 900, listOf(Segment(Activity.WALK, 75, false), Segment(Activity.EVERYDAY, 50, false)),
        "Night into Friday", "6h 39", "23:36", "06:45", nightSub = "Up 06:45 · 43 min short",
        headline = "A quiet day. Room to spare.", sub = "After a night close to your need.", tone = DayTone.OK, eyebrow = "Fri 11 Dec · 125 pts · 6h 39 asleep",
        strip = tiles(11, pts + (11 to 125)),
        blocks = listOf(
            DayBlockUi(DayBlockKind.NIGHT, 0f, 6.75f, 0f, null, null, null, "Night into Friday · in bed 23:36, up 06:45 · 6h 39 asleep, 43 min short."),
            DayBlockUi(DayBlockKind.SESSION, 8.5f, 8.83f, 2.2f, Activity.WALK, "a", "Longest walk", "08:30 · Walk · 20 min · 45 pts. Easy."),
            DayBlockUi(DayBlockKind.SESSION, 13.25f, 13.5f, 1.9f, Activity.WALK, "b", null, "13:15 · Walk · 16 min · 30 pts. Easy."),
            DayBlockUi(DayBlockKind.BED, 23.8f, 28f, 0f, null, null, "Bed 23:48", "Bed 23:48, a little late.")),
        readingDefault = "Longest: walk, 20 min at 08:30. Taller blocks were harder going.", pointsNote = "775 left at bedtime.",
        nightShortMin = 43, needMin = 442, asleepMin = 399, metrics = listOf("Steps" to "6,100", "HRV" to "56 ms · in your range", "Resting heart" to "62 bpm"),
    )
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DayShotTest {
    private fun fc() = DayDetailState("Sunday 8 Nov", emptyList(), "", "", 0, 330, listOf(Segment(Activity.STRENGTH, 150, true)),
        stats = listOf("Left over" to "180 pts", "Reserve" to "20 pts", "Strength" to "45 min"))

    @Test fun bigDay() = shoot("day", "big-day", height = 1230) { DayDetailScreen(DayShotStates.bigDay, {}) }

    @Test fun steady() = shoot("day", "steady", height = 1130) { DayDetailScreen(DayShotStates.steady, {}) }

    @Test fun quiet() = shoot("day", "quiet", height = 1130) { DayDetailScreen(DayShotStates.quiet, {}) }

    @Test fun font130() = shoot("day", "font130", fontScale = 1.3f, height = 1600) { DayDetailScreen(DayShotStates.bigDay, {}) }

    @Test fun longTitleShot() = shoot("day", "long-title", fontScale = 1.3f, height = 1600) {
        DayDetailScreen(DayShotStates.bigDay.copy(title = "Wednesday 30 September"), {})
    }

    @Test fun longSubtitleLargeText() = shoot("day", "long-subtitle-large-text", fontScale = 1.3f, height = 1600) {
        DayDetailScreen(DayShotStates.bigDay.copy(title = "Wednesday 30 September"), {})
    }

    @Test fun longTagLargeText() = shoot("day", "long-tag-large-text", fontScale = 1.3f, height = 1600) {
        DayDetailScreen(DayShotStates.bigDay, {})
    }

    @Test fun forecast() = shoot("day", "forecast", height = 844) {
        DayDetailScreen(fc(), {}, forecast = true, line = DayLine(listOf(DayMark(11f, 45, Activity.STRENGTH)), 26f + 25 / 60f, "Bed by 02:25"),
            headline = "Strength fits Sunday.", sub = "Your budget is a forecast until you wake up.", plannedLabel = "Strength · 150 pts",
            why = "Strength uses less than half of the day, so a walk after it still fits.")
    }
}
