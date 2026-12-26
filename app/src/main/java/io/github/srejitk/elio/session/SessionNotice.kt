package io.github.srejitk.elio.session

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.elapsedClock
import io.github.srejitk.elio.ui.state.LiveMode
import io.github.srejitk.elio.ui.state.LiveSessionState
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.Format
import kotlin.math.roundToInt

/**
 * What the session's notification says, and what its progress bar draws. On Android 16 and up it is a Live Update: it
 * sits at the top of the lock screen and on the always-on display, with a chip by the clock once unlocked. Pure, so
 * it is tested without a device; [SessionService] turns it into a notification.
 *
 * The bar is the session screen's ribbon in miniature: the points so far in the zones they were earned in, then the
 * session's colour up to the ease-off line, then amber to the plan. The one point is the ease-off line.
 */
internal data class SessionNotice(
    /** Beside the app name in the header: "Table tennis", or "Table tennis · paused at 24:00". */
    val subText: String,
    val title: String,
    val text: String,
    /** The bar's length: the plan, or the points spent once past it. */
    val max: Int,
    val progress: Int,
    val segments: List<Segment>,
    val point: Point?,
    /** The small icon's and the tracker's colour: the activity's, grey while the strap is lost. */
    val accent: Int,
    val action: Action,
    /** The header and the status bar chip count up from here while it runs; null stops them (paused, or over). */
    val chronometerFromMs: Long?,
    /** The chip's words when there is no chronometer. */
    val chipText: String?,
    /** False once the session is over: a plain notification that swipes away. */
    val ongoing: Boolean,
) {
    data class Segment(val pts: Int, val color: Int)
    data class Point(val pts: Int, val color: Int)
    enum class Action { PAUSE, RESUME, SUMMARY }

    companion object {
        /** A ribbon band under this share of the plan joins the one before it: a notification's bar is a few dp wide. */
        const val MIN_SHARE = 0.065f

        /** The running session, from the same state the session screen draws. [nowMs] is wall-clock now. */
        fun live(s: LiveSessionState, nowMs: Long, dark: Boolean): SessionNotice {
            val c = if (dark) EbColors.Dark else EbColors.Light
            val ac = c.activity(s.activity)
            val name = Format.activityName(s.activity)
            val plan = s.planPts.coerceAtLeast(1)
            val spent = s.spentPts.coerceAtLeast(0)
            val lost = s.mode == LiveMode.STRAP_LOST
            val paused = s.mode == LiveMode.PAUSED
            // no strap at all (a watch-only session) or a lost one: the points are an estimate until the watch's HR lands
            val est = if (lost || s.zonesPending) "~" else ""
            val past = spent >= s.easeOffPts
            val ofPlan = "$est${Format.count(spent)} of ${Format.count(plan)} pts"
            val title = when {
                paused -> "Paused"
                past -> "Ease off now"
                lost -> "Strap lost"
                s.easeOffMin != null -> "Ease off in ${s.easeOffMin} min"
                else -> "${Format.count(s.easeOffPts - spent)} pts to ease off"
            }
            val text = when {
                paused -> "Points stop while you rest · $ofPlan"
                lost -> "$ofPlan, estimated"
                s.zonesPending -> "No strap · $ofPlan, estimated"
                s.bpm != null && s.zone != null -> "Zone ${s.zone} · ${s.bpm} bpm · $ofPlan"
                else -> "Waiting for your heart rate · $ofPlan"
            }
            val elapsed = elapsedClock(s.elapsedSec)
            val grey = c.text3.toArgb()
            return SessionNotice(
                subText = if (paused) "$name · paused at $elapsed" else name,
                title = title, text = text,
                max = maxOf(plan, spent), progress = spent,
                segments = segments(s, c, dark),
                point = Point(s.easeOffPts, (if (past) c.caffeine.fill else c.caffeine.ink).toArgb()),
                accent = if (lost) grey else ac.fill.toArgb(),
                action = if (paused) Action.RESUME else Action.PAUSE,
                chronometerFromMs = if (paused) null else nowMs - s.elapsedSec * 1000,
                chipText = if (paused) "Paused" else null,
                ongoing = true,
            )
        }

        /** The session is over and saved: a quiet, dismissible pointer to its summary. */
        fun ended(activity: Activity, pts: Int, planPts: Int?, startLabel: String, endLabel: String, dark: Boolean): SessionNotice {
            val c = if (dark) EbColors.Dark else EbColors.Light
            val name = Format.activityName(activity)
            val verdict = when {
                planPts == null || planPts <= 0 -> null
                pts > planPts -> "${Format.count(pts - planPts)} pts over the plan."
                pts >= (planPts * 0.85).toInt() -> "Right on plan."
                else -> "An easy one, under the plan."
            }
            val plan = planPts?.takeIf { it > 0 } ?: pts.coerceAtLeast(1)
            return SessionNotice(
                subText = "$name · $startLabel–$endLabel",
                title = "$name · ${Format.count(pts)} pts",
                text = listOfNotNull(verdict, "See how it went.").joinToString(" "),
                max = maxOf(plan, pts), progress = pts,
                segments = listOf(Segment(pts, c.activity(activity).fill.toArgb())) + rest(pts, plan, (plan * 0.85).toInt(), c),
                point = if (planPts != null && planPts > 0) Point((planPts * 0.85).toInt(), c.caffeine.fill.toArgb()) else null,
                accent = c.activity(activity).fill.toArgb(),
                action = Action.SUMMARY,
                chronometerFromMs = null, chipText = null, ongoing = false,
            )
        }

        /**
         * The ribbon's bands, folded to three shades (easy, zone 3, hard) so they read at a few dp, then what is left:
         * the session's colour to the ease-off line, amber to the plan. Unreached segments are faded by the system.
         */
        internal fun segments(s: LiveSessionState, c: EbColors, dark: Boolean): List<Segment> {
            val ac = c.activity(s.activity)
            val ramp = if (s.activity == Activity.TABLE_TENNIS && !dark) ColorMath.ttLightRamp
            else ColorMath.zoneRamp(ac.fill, ac.ink, c.card, dark)
            val plan = s.planPts.coerceAtLeast(1)
            val spent = s.spentPts.coerceAtLeast(0)
            val bands = mutableListOf<Pair<Int, Float>>() // shade index, pts
            s.ribbon.forEach { r ->
                val shade = when { r.zone <= 2 -> 1; r.zone == 3 -> 2; else -> 3 }
                val last = bands.lastOrNull()
                if (last != null && last.first == shade) bands[bands.size - 1] = shade to last.second + r.pts else bands += shade to r.pts
            }
            // a band too thin to see joins the one before it (the first one joins the next)
            val min = MIN_SHARE * plan
            var i = 0
            while (i < bands.size && bands.size > 1) {
                if (bands[i].second >= min) { i++; continue }
                val into = if (i == 0) 1 else i - 1
                bands[into] = bands[into].first to bands[into].second + bands[i].second
                bands.removeAt(i)
                // neighbours may now share a shade
                var j = 1
                while (j < bands.size) {
                    if (bands[j].first == bands[j - 1].first) { bands[j - 1] = bands[j - 1].first to bands[j - 1].second + bands[j].second; bands.removeAt(j) } else j++
                }
                i = 0
            }
            val done = if (bands.isEmpty()) {
                if (spent > 0) listOf(Segment(spent, ac.fill.toArgb())) else emptyList()
            } else {
                // whole points that add up to exactly what was spent
                var acc = 0f; var given = 0
                bands.map { (shade, pts) ->
                    acc += pts
                    val upTo = (acc * spent / bands.sumOf { it.second.toDouble() }.toFloat()).roundToInt()
                    Segment(upTo - given, ramp[shade].toArgb()).also { given = upTo }
                }.filter { it.pts > 0 }
            }
            return done + rest(spent, plan, s.easeOffPts, c, ac.fill)
        }

        private fun rest(spent: Int, plan: Int, easeOff: Int, c: EbColors, fill: Color = c.caffeine.fill): List<Segment> = buildList {
            if (spent < easeOff) add(Segment(easeOff - spent, fill.toArgb()))
            val from = maxOf(spent, easeOff)
            if (from < plan) add(Segment(plan - from, c.caffeine.fill.toArgb()))
        }
    }
}
