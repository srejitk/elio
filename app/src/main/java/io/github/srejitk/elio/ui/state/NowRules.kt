package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.Activity
import kotlinx.serialization.Serializable

enum class SessionPhase { NONE, PLANNED, RUNNING, DONE, MISSED }

/** [untilMin] is the latest start for a session with no set time, only room for it; null when it is planned for [startMin]. */
@Serializable data class PlannedSession(val activity: Activity, val title: String, val startMin: Int, val durMin: Int, val planPts: Int,
    val untilMin: Int? = null)

/** What the rules read. Every time is in minutes since the day's midnight, so the hours after midnight until you sleep run past 1440. */
@Serializable data class NowInput(
    val nowMin: Int,
    val session: PlannedSession? = null,
    val phase: SessionPhase = SessionPhase.NONE,
    val runningMin: Int = 0,
    val donePts: Int = 0,
    val spare: Int = 0,
    val lastCallMin: Int? = null,
    /** Caffeine left at bed if one more cup is drunk now. */
    val coffeeNowMg: Int? = null,
    val windDownMin: Int = 1365,
    val bedMin: Int = 1410,
    val alarmMin: Int = 410,
    val needMin: Int = 442,
    /** The most caffeine that may still be in the body at bed. */
    val safeMg: Int = 40,
    /** The afternoon dip as the chart draws it. */
    val dipStartMin: Int = 870,
    val dipEndMin: Int = 990,
    /** When today's finished walks ended. */
    val walkEnds: List<Int> = emptyList(),
)

/** The next step for this moment. */
object NowRules {
    private const val MORNING_END = 660
    private const val MIDDAY_END = 870
    private const val NOON = 720
    private const val AFTERNOON_END = 990
    private const val NAP_BEFORE = 17 * 60
    private const val NAP_MIN = 20
    private const val EVENING_START = 1185
    private const val MISSED_FROM = 1260
    private const val MISSED_LAST = 1320

    private fun hm(min: Int): String {
        val t = ((min % 1440) + 1440) % 1440
        return "%02d:%02d".format(t / 60, t % 60)
    }

    private fun hAndMin(min: Int) = "${min / 60}h ${"%02d".format(min % 60)}"

    private fun walk(eyebrow: String, title: String, why: String) =
        NowHeroUi(eyebrow, title, why, "Start walk", NowAction.START_WALK, NowTint.ACTIVITY, Activity.WALK)

    private fun sleepHero(eyebrow: String, title: String, why: String, cta: String? = null, action: NowAction = NowAction.NONE) =
        NowHeroUi(eyebrow, title, why, cta, action, NowTint.SLEEP)

    /** A planned session counts as missed this long after its start, and not at all from [MISSED_UNTIL_MIN]. */
    const val MISSED_AFTER_MIN = 60
    const val MISSED_UNTIL_MIN = 22 * 60

    /**
     * [i] moved on to [min] (minutes since the day's midnight; past 1440 after midnight) without a new reading: the
     * clock, the running minutes and the session's phase move, the rest stands. For a widget drawn between refreshes.
     */
    fun at(i: NowInput, min: Int): NowInput {
        val d = min - i.nowMin
        if (d <= 0) return i
        val s = i.session
        val phase = when (i.phase) {
            SessionPhase.PLANNED -> when {
                s?.untilMin != null -> if (min <= s.untilMin) SessionPhase.PLANNED else SessionPhase.NONE
                s == null || min < s.startMin + MISSED_AFTER_MIN -> SessionPhase.PLANNED
                min < MISSED_UNTIL_MIN -> SessionPhase.MISSED
                else -> SessionPhase.NONE
            }
            SessionPhase.MISSED -> if (min < MISSED_UNTIL_MIN) SessionPhase.MISSED else SessionPhase.NONE
            else -> i.phase
        }
        return i.copy(nowMin = min, phase = phase, session = if (phase == SessionPhase.NONE) null else s,
            runningMin = if (i.phase == SessionPhase.RUNNING) i.runningMin + d else i.runningMin)
    }

    /**
     * The first minute after [i]'s when the widget's hero changes, within a day; null if it holds. Asked of the rules
     * themselves, so a refresh lands exactly where the words change.
     */
    fun nextChange(i: NowInput): Int? {
        fun key(h: NowHeroUi) = listOf(h.eyebrow, h.title, h.cta, h.action)
        val now = key(hero(i, widget = true))
        return (i.nowMin + 1..i.nowMin + 1440).firstOrNull { key(hero(at(i, it), widget = true)) != now }
    }

    /** "a walk" in "Room for a walk". */
    private fun phrase(s: PlannedSession): String = when (s.activity) {
        Activity.WALK -> "a walk"
        Activity.RUN -> "a run"
        else -> s.title.lowercase()
    }

    /** Coffee advice stops at the dip, and by 14:30 on a day whose dip comes later. */
    private fun middayEnd(i: NowInput) = minOf(i.dipStartMin, MIDDAY_END)

    private fun inDip(i: NowInput) = i.nowMin >= i.dipStartMin && i.nowMin < i.dipEndMin

    /**
     * The next step for this moment. [widget] says it in clock times only ("Tonight at 20:00", never "in 1h 20"): a
     * widget is redrawn in steps, so a countdown on it would be wrong between them.
     */
    fun hero(i: NowInput, widget: Boolean = false): NowHeroUi {
        val s = i.session
        val now = i.nowMin
        val sleepLine = "Lights low from ${hm(i.windDownMin)} gets you to bed by ${hm(i.bedMin)}."

        if (i.phase == SessionPhase.RUNNING && s != null) {
            return NowHeroUi(
                if (widget) "${s.title} · since ${hm(s.startMin)}" else "${s.title} · ${i.runningMin} min in", "Your session is running",
                "Elio is reading your strap and will tell you when to ease off." +
                    if (s.durMin > 0) " Ends around ${hm(s.startMin + s.durMin)}." else "",
                "Back to session", NowAction.BACK_TO_SESSION, NowTint.ACTIVITY, s.activity,
            )
        }
        if (i.phase == SessionPhase.RUNNING) {
            return NowHeroUi(
                if (widget) "Session running" else "Session · ${i.runningMin} min in", "Your session is running",
                "Elio is reading your strap and will tell you when to ease off.",
                "Back to session", NowAction.BACK_TO_SESSION, NowTint.ACTIVITY,
            )
        }

        if (s != null && i.phase == SessionPhase.MISSED && now >= MISSED_FROM) {
            if (now <= MISSED_LAST) {
                val from = (now + 14) / 15 * 15
                val planned = "Planned for ${hm(s.startMin)} · not started"
                return NowHeroUi(
                    planned, "Still time for ${s.title.lowercase()}",
                    "${s.durMin} min from ${hm(from)} ends at ${hm(from + s.durMin)}, before your ${hm(i.windDownMin)} wind-down. After 22:00 it would run into it.",
                    "Start session", NowAction.START_SESSION, NowTint.ACTIVITY, s.activity,
                )
            }
            return sleepHero(
                "${s.title} didn’t happen", "Too late for it tonight",
                "${s.durMin} min now would run into your ${hm(i.windDownMin)} wind-down. The ${s.planPts} pts went back to spare; tomorrow starts fresh.",
                "See tonight’s plan", NowAction.WIND_DOWN,
            )
        }

        val morningWalk = i.walkEnds.any { it < MORNING_END }
        if (now < MORNING_END && !morningWalk) {
            return walk("Morning light, until 11:00", "Walk 10 min outside",
                "Daylight before 11:00 moves your body clock earlier, so ${hm(i.bedMin)} comes easier tonight.")
        }

        val last = i.lastCallMin
        val pastLast = last == null || now > last
        val mgLine = i.coffeeNowMg?.let { "~$it mg at ${hm(i.bedMin)}" }
        if (now < middayEnd(i)) {
            val morning = now < MORNING_END
            return NowHeroUi(
                if (pastLast) "Today’s caffeine" else "Room for one more cup",
                if (pastLast) "Coffee is done for today" else "Coffee fits until ${hm(last!!)}",
                (if (morning) "Morning walk done. " else "") +
                    (if (mgLine != null) "A filter coffee now leaves $mgLine. " else "") + "The sleep-safe line is ${i.safeMg} mg.",
                "Log a coffee", NowAction.LOG_COFFEE, NowTint.CAFFEINE,
                alt = walk("After lunch", "Walk 15 min", "Takes the edge off the dip that starts around ${hm(i.dipStartMin)}.")
                    .takeIf { !morning && i.walkEnds.none { it >= NOON } },
            )
        }
        val dipWalk = inDip(i) && i.walkEnds.any { it >= i.dipStartMin }
        if (inDip(i) && !dipWalk) {
            val coffee = when {
                mgLine == null -> ""
                pastLast || last == null -> " Coffee’s last call was ${last?.let { hm(it) } ?: "earlier"}: one now would leave $mgLine."
                else -> " A coffee still fits until ${hm(last)}."
            }
            return walk(if (widget) "In the dip until ${hm(i.dipEndMin)}" else "In the dip until ${hm(i.dipEndMin)} · ${i.dipEndMin - now} min", "Walk 10 min",
                "Lifts you for about an hour, with nothing left at bedtime.$coffee").copy(
                alt = sleepHero("In the dip until ${hm(i.dipEndMin)}", "Nap 20 min, before 17:00",
                    "A short nap clears the dip. Later than 17:00 it starts to cost tonight.").takeIf { now <= NAP_BEFORE - NAP_MIN },
            )
        }
        val walked = if (dipWalk) "Walk done. " else ""

        val until = s?.untilMin
        if (s != null && until != null && i.phase == SessionPhase.PLANNED && now <= until) {
            return NowHeroUi(
                "Fits any time until ${hm(until)}", "Room for ${phrase(s)}",
                "$walked${s.durMin} min uses about ${s.planPts} pts and leaves ${i.spare} spare. Elio tells you when to ease off.",
                "Start session", NowAction.START_SESSION, NowTint.ACTIVITY, s.activity,
            )
        }

        if (s != null && until == null && i.phase != SessionPhase.DONE && now < MISSED_FROM) {
            if (now < EVENING_START) {
                val inMin = (s.startMin - now).coerceAtLeast(0)
                return NowHeroUi(
                    if (widget) "Tonight at ${hm(s.startMin)}" else "Tonight · in ${hAndMin(inMin)}",
                    if (widget) "${s.title} · ${s.durMin} min" else "${s.title} at ${hm(s.startMin)}",
                    "${s.planPts} pts are set aside for ${s.durMin} min. Keep it in zones 2–4 and ${i.spare} stay spare.",
                    null, NowAction.NONE, NowTint.ACTIVITY, s.activity,
                )
            }
            if (now < s.startMin) {
                return NowHeroUi(
                    if (widget) "Starts at ${hm(s.startMin)}" else "Starts at ${hm(s.startMin)} · in ${s.startMin - now} min", "${s.title} · ${s.durMin} min",
                    "${s.planPts} pts set aside. Elio tells you when to ease off.",
                    "Start session", NowAction.START_SESSION, NowTint.ACTIVITY, s.activity,
                )
            }
            return NowHeroUi(
                "Planned for ${hm(s.startMin)} · not started", "Still time for ${s.title.lowercase()}",
                "${s.durMin} min from now ends before your ${hm(i.windDownMin)} wind-down.",
                "Start session", NowAction.START_SESSION, NowTint.ACTIVITY, s.activity,
            )
        }

        if (now < i.windDownMin) {
            val done = if (s != null && i.phase == SessionPhase.DONE) "${s.title} is done, ${i.donePts} pts. " else ""
            return sleepHero(if (widget) "Wind-down at ${hm(i.windDownMin)}" else "Wind-down at ${hm(i.windDownMin)} · in ${i.windDownMin - now} min",
                if (now < AFTERNOON_END) "An easy afternoon" else "An easy evening",
                walked + done + sleepLine, "See tonight’s plan", NowAction.WIND_DOWN)
        }
        if (now > i.bedMin) {
            // a widget is redrawn in steps, so it leaves out the hours that are left
            val left = i.alarmMin + 1440 - now
            return sleepHero("Past your ${hm(i.bedMin)} bedtime", "Lights out now",
                if (widget || left <= 0) "Phone down, lights low. Your alarm is at ${hm(i.alarmMin)}."
                else "Phone down, lights low. That leaves ${hAndMin(left)} before your ${hm(i.alarmMin)} alarm.",
                "Open wind-down", NowAction.WIND_DOWN)
        }
        val rest = (i.alarmMin + 1440 - i.bedMin) % 1440
        return sleepHero(if (widget) "Lights out at ${hm(i.bedMin)}" else "Bed in ${(i.bedMin - now).coerceAtLeast(0)} min", "Wind down now",
            "Lights out at ${hm(i.bedMin)} gives you ${hAndMin(rest)} before your ${hm(i.alarmMin)} alarm.",
            "Open wind-down", NowAction.WIND_DOWN)
    }

    fun moment(i: NowInput): String {
        val now = i.nowMin
        val s = i.session
        val live = s != null && s.untilMin == null && (i.phase == SessionPhase.PLANNED || i.phase == SessionPhase.RUNNING)
        return when {
            i.phase == SessionPhase.RUNNING -> "Game time"
            i.phase == SessionPhase.MISSED && s != null && now in MISSED_FROM..MISSED_LAST -> "Evening"
            now < MORNING_END -> "Morning light"
            now < middayEnd(i) -> "Midday"
            inDip(i) -> "Afternoon dip"
            now < AFTERNOON_END -> "Afternoon"
            now < EVENING_START -> "Late afternoon"
            live && now < MISSED_FROM -> "Game time"
            now < i.windDownMin -> "Evening"
            else -> "Wind-down"
        }
    }
}
