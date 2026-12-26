package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class MomentsEngineTest {
    private val p = HrParams(rest = 60.0, max = 190.0, male = true)
    private fun t(h: Int, m: Int) = Instant.parse("2026-11-21T00:00:00Z").plusSeconds(h * 3600L + m * 60L)
    private fun hr(h: Int, m: Int, n: Int, bpm: Int) = (0 until n).map { HrSample(t(h, m + it), bpm) }
    private fun b(h: Int, m: Int, steps: Int) = StepBucket(t(h, m), t(h, m + 10), steps)
    private fun run(hr: List<HrSample>, buckets: List<StepBucket>, busy: List<Pair<Instant, Instant>> = emptyList()) =
        MomentsEngine.moments(hr, buckets, p, busy, hr.maxOfOrNull { it.at } ?: t(0, 0))

    @Test fun moving_example() {
        assertEquals(listOf(Moment(t(9, 0), t(9, 20), MomentKind.MOVING, 750, 70)), run(hr(9, 0, 30, 70), listOf(b(9, 0, 400), b(9, 10, 350))))
    }

    @Test fun still_example() {
        assertEquals(listOf(Moment(t(15, 0), t(15, 20), MomentKind.STILL, 0, 110)), run(hr(15, 0, 20, 110), emptyList()))
    }

    @Test fun active_example() {
        assertEquals(listOf(Moment(t(18, 0), t(18, 10), MomentKind.ACTIVE, 900, 140)), run(hr(18, 0, 10, 140), listOf(b(18, 0, 900))))
    }

    @Test fun bout_with_no_steps_is_still() {
        val r = run(hr(15, 0, 20, 140), emptyList())
        assertEquals(1, r.size)
        assertEquals(MomentKind.STILL, r[0].kind)
    }

    @Test fun busy_excluded() {
        assertEquals(emptyList<Moment>(), run(hr(9, 0, 10, 70), listOf(b(9, 0, 400)), listOf(t(8, 55) to t(9, 15))))
    }

    @Test fun slots_after_until_ignored() {
        val h = hr(9, 0, 10, 70)
        assertEquals(emptyList<Moment>(), MomentsEngine.moments(h, listOf(b(9, 30, 500)), p, emptyList(), t(9, 9)))
    }

    @Test fun still_needs_five_samples() {
        assertEquals(emptyList<Moment>(), run(hr(10, 0, 4, 120), emptyList()))
    }

    @Test fun still_does_not_merge_with_moving() {
        val r = run(hr(10, 0, 20, 110), listOf(b(10, 10, 400)))
        assertEquals(listOf(MomentKind.STILL, MomentKind.MOVING), r.map { it.kind })
        assertEquals(listOf(t(10, 0) to t(10, 10), t(10, 10) to t(10, 20)), r.map { it.start to it.end })
    }

    @Test fun active_absorbs_moving() {
        val r = run(hr(18, 0, 10, 140) + hr(18, 10, 10, 70), listOf(b(18, 0, 900), b(18, 10, 400)))
        assertEquals(1, r.size)
        assertEquals(MomentKind.ACTIVE, r[0].kind)
        assertEquals(t(18, 0), r[0].start)
        assertEquals(t(18, 20), r[0].end)
    }

    @Test fun hr_after_until_is_cut() {
        val h = hr(9, 0, 10, 70) + hr(9, 10, 10, 140)
        assertEquals(emptyList<Moment>(), MomentsEngine.moments(h, emptyList(), p, emptyList(), t(9, 9)))
    }

    @Test fun still_dropped_by_overlap_does_not_take_neighbours() {
        val h = hr(9, 40, 20, 110) + hr(10, 0, 5, 110) + hr(10, 5, 10, 140)
        val r = run(h, listOf(b(10, 10, 900)))
        assertEquals(MomentKind.STILL, r.first().kind)
        assertEquals(t(9, 40), r.first().start)
        assertEquals(t(10, 0), r.first().end)
    }

    @Test fun empty_hr() {
        assertEquals(emptyList<Moment>(), MomentsEngine.moments(emptyList(), emptyList(), p, emptyList(), t(12, 0)))
    }
}
