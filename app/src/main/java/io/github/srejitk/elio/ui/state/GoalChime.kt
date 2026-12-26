package io.github.srejitk.elio.ui.state

import android.content.Context
import java.time.LocalDate

object GoalChime {
    fun shouldChime(minutes: Int, goal: Int, weekStart: LocalDate, lastChimed: LocalDate?): Boolean =
        minutes >= goal && lastChimed != weekStart
}

class GoalChimeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("elio_cues", Context.MODE_PRIVATE)

    fun lastChimed(): LocalDate? =
        prefs.getString("goal_week", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun markChimed(weekStart: LocalDate) {
        prefs.edit().putString("goal_week", weekStart.toString()).apply()
    }
}
