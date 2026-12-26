package io.github.srejitk.elio.ui.state

import java.time.LocalTime

/** What First run shows beyond [FirstRunState]: what Health Connect found, and what Elio learned from it. */
data class FirstRunExtras(
    /** Nights of sleep read from Health Connect; null until it has been read. */
    val nights: Int? = null,
    /** The lines of the "Connected. Elio found:" card. */
    val found: List<String> = emptyList(),
    /** Sleep need learned from those nights, in minutes. */
    val learnedNeedMin: Int? = null,
    /** Usual wake time over those nights. */
    val learnedWake: LocalTime? = null,
    /** Resting heart rate the zones use, from those nights; null until it has been measured. */
    val restBpm: Int? = null,
    /** True while the history is being read. */
    val reading: Boolean = false,
)
