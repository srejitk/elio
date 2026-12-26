package io.github.srejitk.elio.ui.state

import kotlin.math.roundToInt

/**
 * The one place a night's HRV is judged against the personal range, and the range is worded. Every screen (Day detail,
 * Why, Body, the HRV chart) asks here, so a reading is above, in or below the range on the whole-number range shown.
 */
internal object HrvRange {
    enum class Band(val phrase: String) { BELOW("below your range"), IN("in your range"), ABOVE("above your range") }

    /** [v] against [r] on the rounded numbers the screens print; null with no range yet. */
    fun band(v: Double, r: ClosedFloatingPointRange<Double>?): Band? {
        r ?: return null
        val x = v.roundToInt()
        return when {
            x < r.start.roundToInt() -> Band.BELOW
            x > r.endInclusive.roundToInt() -> Band.ABOVE
            else -> Band.IN
        }
    }

    /** "52–66": the range as whole numbers, rounded (never cut), the same on every screen. */
    fun text(lo: Double, hi: Double): String = "${lo.roundToInt()}–${hi.roundToInt()}"
}
