package io.github.srejitk.elio.ui.state

/** The word after the points figure, shared by the Today card and the home-screen widget so they never disagree. */
object PtsUnit {
    /**
     * The reserve is the last unspent segment when something sits before it (free budget, or the plan is done and spent);
     * a lone unspent segment next to planned work is just the points left.
     */
    fun reserveOf(segments: List<Segment>): Int {
        val nulls = segments.filter { it.activity == null && it.pts > 0 }
        val planned = segments.any { it.activity != null && it.planned }
        val spent = segments.any { it.activity != null && !it.planned }
        return if (nulls.size >= 2 || (nulls.size == 1 && !planned && spent)) nulls.last().pts else 0
    }

    /** "pts over" past the budget, "pts in reserve" once only the reserve is left, else "pts left". Shown after |leftPts|. */
    fun of(leftPts: Int, segments: List<Segment>): String {
        val reserve = reserveOf(segments)
        return when {
            leftPts < 0 -> "pts over"
            reserve > 0 && leftPts <= reserve -> "pts in reserve"
            else -> "pts left"
        }
    }
}
