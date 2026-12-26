package io.github.srejitk.elio.widget

import io.github.srejitk.elio.app.CachedToday
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.GlanceUi
import io.github.srejitk.elio.ui.state.NowAction
import io.github.srejitk.elio.ui.state.NowRules
import io.github.srejitk.elio.ui.state.NowTint
import io.github.srejitk.elio.ui.state.PtsUnit
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.state.TodayMode
import io.github.srejitk.elio.ui.state.Tone
import io.github.srejitk.elio.ui.theme.Format
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What the three home-screen widgets say at a given minute, from the cached Today. Pure, so it is tested without a
 * launcher. Today tells Now's next step; Tonight, lights out or last night; Coffee, when the next cup fits.
 *
 * The cache holds Now's input as well as its hero: moved on to the minute the widget is drawn at, NowRules gives the
 * same next step Now would, in clock times. A widget is redrawn in steps, so it never counts down.
 */
object WidgetModel {
    /** Points left drift as the day goes; past three hours the saved figure is shown as a guess. */
    const val STALE_AFTER_MS = 3 * 60 * 60 * 1000L

    /** Glance keeps only the first 10 children of a row; the bar stays under that. */
    const val MAX_BAR_SEGMENTS = 9

    /** Until this minute Tonight looks back at last night; after it, ahead to lights out. */
    const val MORNING_END_MIN = 660

    const val OPEN = "Open Elio for today's plan"

    /** Where a tap goes: the app opens on that route ([OPEN_APP] = wherever it was). */
    enum class Tap { OPEN_APP, SESSION, WIND_DOWN, SLEEP, ENERGY, FIRST_RUN }

    /** What a widget's button does. */
    sealed interface Button {
        data class Start(val activity: Activity) : Button
        data object Coffee : Button
        data class Open(val tap: Tap) : Button
    }

    /** The colour family a widget is drawn in. */
    enum class Family { WALK, ACTIVITY, CAFFEINE, SLEEP, RECOVERY, PLAIN }

    data class Today(
        val family: Family, val activity: Activity?,
        val eyebrow: String, val title: String, val why: String,
        /** "420" with [ptsUnit] "pts left · of 900"; null draws no points or bar (not set up). */
        val pts: String?, val ptsUnit: String,
        val segments: List<Segment>,
        val cta: String?, val button: Button?, val tap: Tap,
        /** Old points: the eyebrow says how old and the button goes. */
        val stale: Boolean,
    )

    data class Tonight(
        val eyebrow: String, val big: String, val line: String,
        /** The last seven nights, oldest first, in minutes; null for none. Empty draws no bars. */
        val nights: List<Int?>, val needMin: Int, val from: String, val to: String,
        /** True when [big] is a word ("Nothing yet"), drawn smaller than a time. */
        val bigIsWord: Boolean, val tap: Tap,
    )

    data class Coffee(
        val eyebrow: String, val big: String, val line: String,
        /** Before last call the button is the coffee colour; after it, quiet. */
        val loud: Boolean, val bigIsWord: Boolean,
    )

    /** Minutes since the cached day's midnight at [nowMs]; past 1440 after midnight, as Now's evening clock is. */
    fun minuteOf(cached: CachedToday, nowMs: Long, zone: ZoneId): Int {
        val t = Instant.ofEpochMilli(nowMs).atZone(zone)
        val min = t.hour * 60 + t.minute
        return if (t.toLocalDate().isAfter(cached.date)) min + 1440 else min
    }

    private fun hm(min: Int): String {
        val t = ((min % 1440) + 1440) % 1440
        return "%02d:%02d".format(t / 60, t % 60)
    }

    private fun usable(cached: CachedToday?, day: LocalDate): CachedToday? =
        cached?.takeIf { it.date == day && it.state.mode != TodayMode.LOADING }

    fun today(cached: CachedToday?, day: LocalDate, zone: ZoneId, nowMs: Long, setUp: Boolean): Today {
        if (!setUp) {
            return Today(Family.PLAIN, null, "Elio", "Set up Elio to plan your day",
                "It reads your sleep and heart rate from Health Connect, then tells you what each part of the day is good for.",
                null, "", emptyList(), "Open Elio", Button.Open(Tap.FIRST_RUN), Tap.FIRST_RUN, stale = false)
        }
        val c = usable(cached, day)
            ?: return Today(Family.PLAIN, null, "Elio", OPEN, "", null, "", emptyList(), null, null, Tap.OPEN_APP, stale = false)
        val s = c.state
        val stale = c.savedAtMs > 0 && nowMs - c.savedAtMs > STALE_AFTER_MS
        val g = s.glance
        val hero = g?.let { NowRules.hero(NowRules.at(it.input, minuteOf(c, nowMs, zone)), widget = true) } ?: s.hero
        val estimated = s.mode != TodayMode.NORMAL || s.tone == Tone.ESTIMATED
        val pts = when {
            estimated -> "~${Format.count(s.totalPts)}"
            stale -> "~${Format.count(kotlin.math.abs(s.leftPts))}"
            else -> Format.count(kotlin.math.abs(s.leftPts))
        }
        val unit = if (estimated) "pts today" else "${PtsUnit.of(s.leftPts, s.segments)} · of ${Format.count(s.totalPts)}"
        val asOf = "As of ${Format.time(Instant.ofEpochMilli(c.savedAtMs), zone)} · open Elio to update"
        if (hero == null) {
            return Today(Family.PLAIN, null, if (stale) asOf else "Elio", s.directive, s.roomFor, pts, unit,
                barSegments(s.segments), null, null, Tap.OPEN_APP, stale)
        }
        val family = when (hero.tint) {
            NowTint.ACTIVITY -> if (hero.activity == null || hero.activity == Activity.WALK) Family.WALK else Family.ACTIVITY
            NowTint.CAFFEINE -> Family.CAFFEINE
            NowTint.SLEEP -> Family.SLEEP
            NowTint.RECOVERY -> Family.RECOVERY
        }
        val button = button(hero.action, hero.activity)
        val running = hero.action == NowAction.BACK_TO_SESSION
        return Today(
            family, hero.activity,
            eyebrow = if (stale) asOf else hero.eyebrow, title = hero.title, why = hero.why,
            pts = pts, ptsUnit = unit, segments = barSegments(s.segments),
            // an old suggestion may no longer be the right one: the tap still opens Elio, the button goes
            cta = hero.cta.takeIf { !stale && button != null }, button = button.takeIf { !stale },
            tap = if (running) Tap.SESSION else Tap.OPEN_APP, stale = stale,
        )
    }

    private fun button(a: NowAction, activity: Activity?): Button? = when (a) {
        NowAction.START_WALK -> Button.Start(Activity.WALK)
        NowAction.LOG_COFFEE -> Button.Coffee
        NowAction.START_SESSION -> activity?.let { Button.Start(it) }
        NowAction.BACK_TO_SESSION -> Button.Open(Tap.SESSION)
        NowAction.WIND_DOWN -> Button.Open(Tap.WIND_DOWN)
        NowAction.OPEN_ZEPP, NowAction.ALLOW_SYNC, NowAction.REFRESH, NowAction.HIDE_SYNC_NOTE, NowAction.STAYED_UP, NowAction.SLEPT -> Button.Open(Tap.OPEN_APP)
        NowAction.NONE -> null
    }

    fun tonight(cached: CachedToday?, day: LocalDate, zone: ZoneId, nowMs: Long): Tonight {
        val c = usable(cached, day)
        val g = c?.state?.glance
            ?: return Tonight("Sleep", "Nothing yet", "Your nights show here once Elio can read them.", emptyList(), 0, "", "",
                bigIsWord = true, tap = if (c == null) Tap.OPEN_APP else Tap.SLEEP)
        val i = g.input
        val now = minuteOf(c, nowMs, zone)
        val windDown = now >= i.windDownMin
        val last = g.nights.lastOrNull()
        val base = Tonight("", "", "", g.nights, i.needMin, g.nightsFrom, g.nightsTo, bigIsWord = false,
            tap = if (windDown) Tap.WIND_DOWN else Tap.SLEEP)
        if (now < MORNING_END_MIN && last != null) {
            val diff = last - i.needMin
            return base.copy(eyebrow = "Last night", big = dur(last, tight = true),
                line = "${gap(diff)} ${if (diff >= 0) "over" else "under"} your ${dur(i.needMin)} need")
        }
        return base.copy(eyebrow = if (windDown) "Wind-down · lights out" else "Lights out", big = hm(i.bedMin),
            line = "Wind-down ${hm(i.windDownMin)} · alarm ${hm(i.alarmMin)}")
    }

    fun coffee(cached: CachedToday?, day: LocalDate, zone: ZoneId, nowMs: Long): Coffee {
        val c = usable(cached, day)
        val g = c?.state?.glance
            ?: return Coffee("Coffee", "Log a cup", "Elio shows when the next one fits, and what’s left at bedtime.", loud = true, bigIsWord = true)
        val now = minuteOf(c, nowMs, zone)
        val last = g.lastCallMin
        val bed = hm(g.input.bedMin)
        if (last != null && now <= last) {
            return Coffee("Coffee fits until", hm(last),
                if (g.cups == 0) "Nothing in you yet. The sleep-safe line is ${g.safeMg} mg at $bed."
                else "~${g.atBedMg} mg at $bed so far. Safe under ${g.safeMg}.",
                loud = true, bigIsWord = false)
        }
        return Coffee("Coffee", "Done for today", "A cup now leaves ~${g.cupNowMg} mg at bed, over the ${g.safeMg} line.",
            loud = false, bigIsWord = true)
    }

    /**
     * The next moment any widget's words change: Now's hero (asked of the rules), the morning turning to the evening,
     * wind-down, and last call. Null when nothing changes before tomorrow's refresh.
     */
    fun nextChangeMs(cached: CachedToday?, zone: ZoneId, nowMs: Long): Long? {
        val g: GlanceUi = cached?.state?.glance ?: return null
        val now = minuteOf(cached, nowMs, zone)
        val i = NowRules.at(g.input, now)
        val candidates = listOfNotNull(NowRules.nextChange(i), MORNING_END_MIN, i.windDownMin, g.lastCallMin?.plus(1))
            .filter { it > now }
        val next = candidates.minOrNull() ?: return null
        return cached.date.atStartOfDay(zone).plusMinutes(next.toLong()).toInstant().toEpochMilli()
    }

    private fun dur(min: Int, tight: Boolean = false): String = "${min / 60}h${if (tight) "" else " "}${"%02d".format(min % 60)}"

    private fun gap(min: Int): String {
        val m = kotlin.math.abs(min)
        return if (m < 60) "$m min" else dur(m)
    }

    /**
     * [segments] cut to at most [max]: the reserve (no activity) stays, and the two neighbouring sessions with the fewest
     * points together are merged, taking the look of the larger, until it fits.
     */
    fun barSegments(segments: List<Segment>, max: Int = MAX_BAR_SEGMENTS): List<Segment> {
        val out = segments.filter { it.pts > 0 }.toMutableList()
        while (out.size > max) {
            var best = -1
            var bestPts = Int.MAX_VALUE
            for (i in 0 until out.size - 1) {
                if (out[i].activity == null || out[i + 1].activity == null) continue
                val sum = out[i].pts + out[i + 1].pts
                if (sum < bestPts) { best = i; bestPts = sum }
            }
            if (best < 0) break
            val larger = if (out[best].pts >= out[best + 1].pts) out[best] else out[best + 1]
            out[best] = Segment(larger.activity, bestPts, larger.planned)
            out.removeAt(best + 1)
        }
        return out
    }
}
