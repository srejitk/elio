package io.github.srejitk.elio.engine

import java.time.Instant

/** Steps counted in [start]..[end]. */
data class StepBucket(val start: Instant, val end: Instant, val steps: Int)

enum class MomentKind { ACTIVE, MOVING, STILL }

data class Moment(val start: Instant, val end: Instant, val kind: MomentKind, val steps: Int, val avgBpm: Int)

enum class MomentLabel { WALK, WORKOUT, STRESSED, PRIVATE, IGNORE }

data class MomentLabelRecord(val start: Instant, val end: Instant, val kind: MomentKind, val label: MomentLabel)
