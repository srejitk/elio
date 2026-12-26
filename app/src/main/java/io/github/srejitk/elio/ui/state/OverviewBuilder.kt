package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.data.DayModel
import io.github.srejitk.elio.ui.theme.Format
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Reads coffee, sleep, recovery and activity together and picks the one thing to change. The first rule that fits wins:
 * still learning, too few nights, late coffee ahead of shorter nights, short sleep, activity ahead of low recovery,
 * low recovery with no cause in sight, and otherwise nothing.
 */
object OverviewBuilder {
    const val LEARN_NIGHTS = DayModel.LEARNED_NIGHTS
    private const val MIN_NIGHTS = 3

    /** A night this far under the need stands out, as in RecoveryEngine. */
    private const val SHORT_BY = 60

    /** The weekly average may sit this far under the need, as in WeeklyCoach. */
    private const val AVG_SLACK = 30
    private const val MIN_LATE_NIGHTS = 2
    private const val MIN_OTHER_NIGHTS = 2

    /** Nights after late coffee must be at least this much shorter than the others. */
    private const val COFFEE_GAP = 60

    /** Days before today in which a day over budget can explain low recovery. */
    private const val OVER_LOOKBACK = 3
    private val COUNT = listOf("no", "one", "two", "three", "four", "five", "six", "seven")

    private fun avg(v: List<Int>): Int = v.average().roundToInt()
    private fun clock(min: Int): String = "%02d:%02d".format(min / 60 % 24, min % 60)

    /** "7h 05" always with hours, so two durations read alike. */
    private fun dur(min: Int) = "${min / 60}h ${"%02d".format(min % 60)}"
    private fun n(count: Int, one: String, many: String = one + "s") = "$count ${if (count == 1) one else many}"
    private fun dayName(d: OverviewDay) = d.name.substringBefore(' ')

    fun build(i: OverviewInput): OverviewUi {
        val learning = i.nightsLearned < LEARN_NIGHTS
        val idx = i.days.indices
        val last = i.days.lastIndex
        val sleep = i.days.map { it.sleepMin }
        val short = idx.map { k -> !learning && sleep[k]?.let { it < i.needMin - SHORT_BY } == true }
        val low = i.days.map { d -> !learning && i.hrvLow != null && d.hrv != null && d.hrv < i.hrvLow }
        val over = i.days.map { d -> !learning && (d.pts ?: 0) > i.usualBudget }
        val late = i.days.map { it.lateCoffee && !learning }

        val nights = sleep.filterNotNull()
        val avgSleep = if (nights.isEmpty()) null else avg(nights)
        val afterLate = idx.filter { late[it] }.mapNotNull { sleep[it] }
        val afterEarly = idx.filter { !late[it] }.mapNotNull { sleep[it] }
        val coffeeCosts = afterLate.size >= MIN_LATE_NIGHTS && afterEarly.size >= MIN_OTHER_NIGHTS && avg(afterEarly) - avg(afterLate) >= COFFEE_GAP

        // the unbroken run of low mornings that ends at the latest reading, if that reading is from today or yesterday
        val readings = idx.filter { i.days[it].hrv != null }
        val lowRun = if ((readings.lastOrNull() ?: -1) < last - 1) emptyList() else readings.takeLastWhile { low[it] }
        val recoveryLow = lowRun.size >= 2
        val overBefore = (maxOf(0, last - OVER_LOOKBACK) until last).filter { over[it] && recoveryLow && it < lowRun.last() }

        val kind = when {
            learning -> OverviewKind.LEARNING
            nights.size < MIN_NIGHTS -> OverviewKind.NO_NIGHTS
            coffeeCosts -> OverviewKind.COFFEE
            avgSleep!! < i.needMin - AVG_SLACK -> OverviewKind.SLEEP
            recoveryLow && overBefore.isNotEmpty() -> OverviewKind.ACTIVITY
            recoveryLow -> OverviewKind.WATCH
            else -> OverviewKind.STEADY
        }
        val anyFlag = (short + low + over + late).any { it }

        val link = when (kind) {
            OverviewKind.SLEEP -> longestRun(idx.map { short[it] && low[it] })?.let { OverviewLinkUi(it.first, it.last, OverviewLane.SLEEP, OverviewLane.RECOVERY) }
            OverviewKind.COFFEE -> longestRun(idx.map { late[it] && short[it] })?.let { r ->
                OverviewLinkUi(r.first, r.last, OverviewLane.COFFEE, if (r.any { low[it] }) OverviewLane.RECOVERY else OverviewLane.SLEEP)
            }
            OverviewKind.ACTIVITY -> OverviewLinkUi(overBefore.first(), lowRun.last(), OverviewLane.RECOVERY, OverviewLane.ACTIVITY)
            else -> null
        }

        return OverviewUi(
            kind = kind, range = i.range,
            hero = hero(kind, i, avgSleep, nights.size, afterLate, afterEarly, overBefore, lowRun.size, late.any { it }, anyFlag),
            line = line(kind, short, low, late, overBefore.size, anyFlag, sleep, i.needMin),
            days = i.days,
            stories = idx.map { story(i.days[it], short[it], low[it], over[it], late[it], i) },
            lanes = listOf(
                OverviewLaneUi(OverviewLane.COFFEE, "Coffee, day before", coffeeValue(i, late.count { it }), i.days.map(::coffeeDay), late),
                OverviewLaneUi(OverviewLane.SLEEP, "Sleep", avgSleep?.let { "${dur(it)} a night, need ${dur(i.needMin)}" } ?: "Not recorded",
                    i.days.map { sleepDay(it, i.needMin) }, short),
                OverviewLaneUi(OverviewLane.RECOVERY, "Recovery", recoveryValue(i, low, readings, learning), i.days.map { recoveryDay(it, i) }, low),
                OverviewLaneUi(OverviewLane.ACTIVITY, "Activity", activityValue(i, over, learning), i.days.map { activityDay(it, i) }, over),
            ),
            link = link, needMin = i.needMin, hrvLow = i.hrvLow, hrvHigh = i.hrvHigh, budget = i.usualBudget, lastCallMin = i.lastCallMin,
            nightsLearned = i.nightsLearned.takeIf { learning },
        )
    }

    private fun hero(
        kind: OverviewKind, i: OverviewInput, avgSleep: Int?, nights: Int, afterLate: List<Int>, afterEarly: List<Int>,
        overBefore: List<Int>, lowMornings: Int, anyLate: Boolean, anyFlag: Boolean,
    ): OverviewHeroUi {
        val change = "The one thing to change"
        return when (kind) {
            OverviewKind.LEARNING -> OverviewHeroUi("Learning your baseline", "Keep wearing your strap",
                "Elio needs $LEARN_NIGHTS nights to learn what’s usual for you. Until then it won’t tell you to change anything.", null, OverviewAction.NONE)
            OverviewKind.NO_NIGHTS -> OverviewHeroUi(change, "Wear your strap to bed",
                (if (nights == 0) "No nights were recorded this week." else "Only ${n(nights, "night")} ${if (nights == 1) "was" else "were"} recorded this week.") +
                    " Elio needs $MIN_NIGHTS to see how your days fit together.", null, OverviewAction.NONE)
            OverviewKind.COFFEE -> OverviewHeroUi(change, "Last coffee by ${clock(i.lastCallMin)}",
                "You slept ${dur(avg(afterLate))} after the ${COUNT[afterLate.size]} later cups, and ${dur(avg(afterEarly))} on other nights. " +
                    (if (afterLate.size < 4) "${COUNT[afterLate.size].replaceFirstChar(Char::uppercase)} nights isn’t proof, so Elio keeps checking." else "It’s the clearest pattern this week."),
                "Make it this week’s focus", OverviewAction.SET_FOCUS,
                if (i.lastCallNudge) "Set. Elio reminds you at last call." else "Set. The last call reminder is off in You.")
            OverviewKind.SLEEP -> {
                val gain = i.targetAsleepMin - avgSleep!!
                if (i.hasSleepGoal && i.targetAsleepMin < i.needMin - AVG_SLACK) {
                    OverviewHeroUi(change, "Make room for more sleep",
                        "Your sleep goal leaves about ${dur(i.targetAsleepMin.coerceAtLeast(0))} asleep, and you need ${dur(i.needMin)}.",
                        "Change sleep goal", OverviewAction.SLEEP_GOAL)
                } else {
                    val more = if (abs(gain - 60) <= 5) "an hour more" else "${Format.duration(gain)} more"
                    val first = if (gain >= 15) "That gives you about ${dur(i.targetAsleepMin)} asleep, $more than you get now."
                    else "You sleep ${dur(avgSleep)} a night, and need ${dur(i.needMin)}."
                    val second = when {
                        i.tonightBed != i.targetBed -> " Start with ${i.tonightBed} tonight."
                        !anyLate && i.days.count { it.coffeeMin != null } >= MIN_NIGHTS -> " Your coffee times are already fine."
                        else -> ""
                    }
                    OverviewHeroUi(change, "Lights out by ${i.targetBed}", first + second, "Make it this week’s focus", OverviewAction.SET_FOCUS,
                        setFocusLine(i.windDownAt))
                }
            }
            OverviewKind.ACTIVITY -> {
                val names = overBefore.map { dayName(i.days[it]) }
                val went = when (names.size) {
                    1 -> "${names[0]} went over budget"
                    2 -> "${names[0]} and ${names[1]} both went over budget"
                    else -> "The last ${COUNT[names.size]} days all went over budget"
                }
                val spent = (i.days.last().pts ?: 0) >= i.todayBudget
                OverviewHeroUi(change, if (spent) "Rest for the rest of today" else "Keep today under ${Format.count(i.todayBudget)} pts",
                    "$went, and recovery has been low since. " +
                        if (spent) "Today’s ${Format.count(i.todayBudget)} pts are spent too." else "Your sleep is fine, so try an easy day next.",
                    "See today’s plan", OverviewAction.TODAY_PLAN)
            }
            OverviewKind.WATCH -> OverviewHeroUi("Worth watching", "Take today easy",
                "Recovery has been below your usual for ${n(lowMornings, "morning")}, and sleep, coffee and activity don’t explain it.",
                "See today’s plan", OverviewAction.TODAY_PLAN)
            OverviewKind.STEADY -> OverviewHeroUi("This week", "Nothing to change",
                if (anyFlag) "The odd day stood out, but it isn’t a pattern. Keep your routine."
                else "${steadySignals(i)} where they should. Keep your routine.", null, OverviewAction.NONE)
        }
    }

    /** Names only the signals that have data: "Sleep, recovery and activity all sit". */
    private fun steadySignals(i: OverviewInput): String {
        val names = listOfNotNull("sleep", "recovery".takeIf { i.hrvLow != null && i.days.any { it.hrv != null } },
            "activity".takeIf { i.days.any { it.pts != null } }, "coffee".takeIf { i.days.any { it.coffeeMin != null } })
        val text = if (names.size == 1) "sleep sits" else names.dropLast(1).joinToString(", ") + " and ${names.last()} " + if (names.size == 2) "both sit" else "all sit"
        return text.replaceFirstChar(Char::uppercase)
    }

    private fun line(kind: OverviewKind, short: List<Boolean>, low: List<Boolean>, late: List<Boolean>, overBefore: Int, anyFlag: Boolean, sleep: List<Int?>, need: Int): String {
        val shortCount = short.count { it }
        val both = short.indices.count { short[it] && low[it] }
        return when (kind) {
            OverviewKind.LEARNING -> "Each day shows up here as it’s recorded."
            OverviewKind.NO_NIGHTS -> "Too few nights to see a pattern."
            OverviewKind.COFFEE -> if (short.indices.any { late[it] && short[it] && low[it] }) "Late coffee, short nights and low recovery lined up."
            else "Nights after late coffee ran shorter."
            OverviewKind.SLEEP -> when {
                both > 0 && both == shortCount -> if (both == 1) "Recovery dipped with your shortest night." else "Recovery dipped with your ${COUNT[both]} shortest nights."
                both > 0 -> "Recovery dipped on ${COUNT[both]} of ${COUNT[shortCount]} short nights."
                shortCount == 0 -> "No single bad night. Most ran a little short."
                else -> "${n(sleep.count { it != null && it < need }, "night")} ran under your need."
            }
            OverviewKind.ACTIVITY -> "Recovery fell after ${if (overBefore == 1) "a day" else "${COUNT[overBefore]} days"} over budget."
            OverviewKind.WATCH -> "Recovery is low without a clear reason."
            OverviewKind.STEADY -> if (anyFlag) "A few days stood out, but nothing repeats." else "Nothing stands out on any day."
        }
    }

    private fun coffeeValue(i: OverviewInput, late: Int): String {
        val cups = i.days.mapNotNull { it.coffeeMin }
        return when {
            cups.isEmpty() -> "None logged"
            late > 0 -> "Past ${clock(i.lastCallMin)} on ${n(late, "day")}"
            cups.all { it <= i.lastCallMin } -> "All before ${clock(i.lastCallMin)}"
            else -> "Low enough by bedtime"
        }
    }

    private fun recoveryValue(i: OverviewInput, low: List<Boolean>, readings: List<Int>, learning: Boolean): String {
        val run = readings.takeLastWhile { low[it] }.size
        return when {
            readings.isEmpty() -> "No HRV recorded"
            learning -> "Usual range from night $LEARN_NIGHTS"
            i.hrvLow == null -> "Still learning your range"
            run > 0 -> "Below usual for ${n(run, "morning")}"
            low.any { it } -> "Dipped, now back to usual"
            readings.any { i.hrvHigh != null && i.days[it].hrv!! > i.hrvHigh } -> "At or above your usual"
            else -> "Inside your usual range"
        }
    }

    private fun activityValue(i: OverviewInput, over: List<Boolean>, learning: Boolean): String {
        val b = Format.count(i.usualBudget)
        val names = i.days.indices.filter { over[it] }.map { i.days[it].name.take(3) }
        return when {
            i.days.all { it.pts == null } -> "Not recorded"
            learning || i.budgetEstimated -> "Budget is an estimate, ~$b"
            names.isEmpty() -> "Inside $b every day"
            names.size <= 2 -> "Over $b on ${names.joinToString(" and ")}"
            else -> "Over $b on ${names.size} days"
        }
    }

    private fun coffeeDay(d: OverviewDay) = d.coffeeMin?.let { "Last cup ${d.coffeeDay} ${clock(it)}" } ?: "None logged ${d.coffeeDay}"

    private fun sleepDay(d: OverviewDay, need: Int): String {
        val m = d.sleepMin ?: return "Not recorded"
        return "${dur(m)} asleep, " + if (m >= need) "need met" else "${Format.duration(need - m)} short"
    }

    private fun recoveryDay(d: OverviewDay, i: OverviewInput): String {
        val v = d.hrv ?: return "Not recorded"
        return "HRV $v ms" + if (i.hrvLow != null && i.hrvHigh != null) ", usual ${i.hrvLow}–${i.hrvHigh}" else ""
    }

    private fun activityDay(d: OverviewDay, i: OverviewInput): String {
        val p = d.pts ?: return "Not recorded"
        return if (d.today) "${Format.count(p)} of ${Format.count(i.todayBudget)} pts so far" else "${Format.count(p)} pts, usual ${Format.count(i.usualBudget)}"
    }

    private fun story(d: OverviewDay, short: Boolean, low: Boolean, over: Boolean, late: Boolean, i: OverviewInput): String = when {
        d.sleepMin == null && d.hrv == null && d.pts == null -> "Nothing recorded."
        late && short && low -> "Late coffee, a short night, low recovery."
        late && short -> "Late coffee, then a short night."
        over && short -> "A big day on a short night."
        over && low -> "A big day while recovery was low."
        short && low -> "A short night, and recovery dipped with it."
        short -> "A short night, but recovery held up."
            .takeIf { i.hrvLow != null && d.hrv != null } ?: "A short night."
        low -> "Recovery was below your usual."
        over -> "A big day, ${Format.count((d.pts ?: 0) - i.usualBudget)} pts over budget."
        late -> "Late coffee, but the night held up.".takeIf { d.sleepMin != null } ?: "Late coffee the day before."
        d.sleepMin == null -> "No sleep recorded."
        d.sleepMin >= i.needMin -> "A full night. Nothing stands out."
        else -> "Nothing stands out."
    }

    /** The longest unbroken stretch of true, the latest on a tie; null with none. */
    private fun longestRun(v: List<Boolean>): IntRange? {
        var best: IntRange? = null
        var start = -1
        for (k in 0..v.size) {
            if (k < v.size && v[k]) { if (start < 0) start = k } else if (start >= 0) {
                val r = start until k
                if (best == null || r.count() >= best.count()) best = r
                start = -1
            }
        }
        return best
    }
}
