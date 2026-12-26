package io.github.srejitk.elio.ui.theme

import io.github.srejitk.elio.engine.Activity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Format {
    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

    /** 440 -> "7h 20", 425 -> "7h 05", 45 -> "45 min". */

    /** A whole number with thousands separators, e.g. 1,240. */
    fun count(n: Int): String = "%,d".format(java.util.Locale.US, n)

    /** One decimal with a point, whatever the phone's language: the app's words are English. */
    fun oneDecimal(v: Float): String = "%.1f".format(java.util.Locale.US, v)

    /** Water volume as "2,400 ml". */
    fun ml(n: Int): String = "${count(n)} ml"

    fun duration(min: Int): String {
        val m = min.coerceAtLeast(0)
        return if (m < 60) "$m min" else "${m / 60}h ${(m % 60).toString().padStart(2, '0')}"
    }

    fun time(t: Instant, zone: ZoneId): String = hhmm.format(t.atZone(zone))

    fun activityName(a: Activity): String = when (a) {
        Activity.WALK -> "Walk"
        Activity.RUN -> "Run"
        Activity.TABLE_TENNIS -> "Table tennis"
        Activity.BADMINTON -> "Badminton"
        Activity.MEDITATION -> "Meditation"
        Activity.STRENGTH -> "Strength"
        Activity.OTHER -> "Other"
        Activity.EVERYDAY -> "Everyday activity"
    }
}
