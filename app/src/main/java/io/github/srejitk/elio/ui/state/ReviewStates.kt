package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.MomentKind
import io.github.srejitk.elio.engine.MomentLabel
import kotlinx.serialization.Serializable

/** The review screen: [syncLine] when Zepp needs opening, today's [rows], how many were [privateCount] (hidden), [emptyLine] when there is nothing, and [dateLine] for the header. */
@Serializable data class ReviewState(val syncLine: String?, val rows: List<MomentUi>, val privateCount: Int, val emptyLine: String?, val dateLine: String = "") {
    companion object
}

/** How many visible moments still have no label. */
fun ReviewState.toLabel(): Int = rows.count { it.label == null }

/** One moment row; [key] identifies it for labelling, [label] is the chosen label or null. */
@Serializable data class MomentUi(val key: String, val time: String, val kind: MomentKind, val title: String, val detail: String, val label: MomentLabel?)

val ReviewState.Companion.sample: ReviewState
    get() = ReviewState(
        syncLine = null,
        rows = listOf(
            MomentUi("1", "15:00–15:20", MomentKind.STILL, "Still, heart up", "0 steps · avg 110 bpm", null),
            MomentUi("2", "17:10–17:40", MomentKind.ACTIVE, "Active", "1,240 steps · avg 128 bpm", MomentLabel.WALK),
        ),
        privateCount = 0,
        emptyLine = null,
    )
