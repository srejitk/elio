package io.github.srejitk.elio.ui.screens.session

import io.github.srejitk.elio.ui.components.elapsedClock
import io.github.srejitk.elio.ui.state.LiveMode
import io.github.srejitk.elio.ui.state.LiveSessionState

/** What the hero says: label, big figure, unit. Past the ease-off line it reads "Now"; paused it shows active time. */
internal data class HeroText(
    val label: String,
    val number: String,
    val unit: String,
    val caution: Boolean,
    val paused: Boolean,
)

internal fun heroText(s: LiveSessionState): HeroText {
    val past = s.spentPts >= s.easeOffPts
    val soon = s.easeOffMin != null && s.easeOffMin <= 3
    val lost = s.mode == LiveMode.STRAP_LOST
    return when {
        s.mode == LiveMode.PAUSED -> HeroText("Paused", elapsedClock(s.elapsedSec), "active", false, true)
        past -> HeroText("Ease off", "Now", "", true, false)
        else -> {
            val m = s.easeOffMin
            val figure = when { m == null -> "—"; m >= 90 -> "90+"; else -> m.toString() }
            HeroText(
                if (lost) "Until ease off, estimated" else "Until you should ease off",
                (if (lost && m != null) "~" else "") + figure,
                if (m == null) "" else "min",
                soon,
                false,
            )
        }
    }
}
