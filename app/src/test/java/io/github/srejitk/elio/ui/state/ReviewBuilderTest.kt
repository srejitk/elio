package io.github.srejitk.elio.ui.state

import io.github.srejitk.elio.engine.Moment
import io.github.srejitk.elio.engine.MomentKind
import io.github.srejitk.elio.engine.MomentLabel
import io.github.srejitk.elio.engine.MomentLabelRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class ReviewBuilderTest {
    private val z = ZoneOffset.UTC
    private fun t(h: Int, m: Int) = Instant.parse("2026-11-21T%02d:%02d:00Z".format(h, m))
    private fun mo(h: Int, m: Int, eh: Int, em: Int, steps: Int = 0, bpm: Int = 110, k: MomentKind = MomentKind.STILL) = Moment(t(h, m), t(eh, em), k, steps, bpm)
    private fun rec(h: Int, m: Int, eh: Int, em: Int, l: MomentLabel) = MomentLabelRecord(t(h, m), t(eh, em), MomentKind.MOVING, l)
    private fun run(ms: List<Moment>, ls: List<MomentLabelRecord> = emptyList(), newest: Instant? = t(21, 50)) = ReviewBuilder.review(ms, ls, newest, t(22, 0), z)

    @Test fun example_row() {
        val s = run(listOf(mo(15, 0, 15, 20)))
        assertEquals(ReviewState(null, listOf(MomentUi(t(15, 0).epochSecond.toString(), "15:00–15:20", MomentKind.STILL, "Still, heart up", "0 steps · avg 110 bpm", null)), 0, null, "Sat 21 Nov"), s)
    }

    @Test fun labelled_row_hides_overlapping_moment() {
        val s = run(listOf(mo(15, 5, 15, 25)), listOf(rec(15, 0, 15, 20, MomentLabel.WALK)))
        assertEquals(1, s.rows.size)
        assertEquals(MomentLabel.WALK, s.rows[0].label)
        assertEquals("15:00–15:20", s.rows[0].time)
    }

    @Test fun private_counted_not_listed() {
        val s = run(listOf(mo(15, 5, 15, 25)), listOf(rec(15, 0, 15, 20, MomentLabel.PRIVATE)))
        assertEquals(1, s.privateCount)
        assertEquals(0, s.rows.size)
        assertNull(s.emptyLine)
    }

    @Test fun ignore_hidden() {
        val s = run(emptyList(), listOf(rec(15, 0, 15, 20, MomentLabel.IGNORE)))
        assertEquals(0, s.rows.size)
        assertEquals(0, s.privateCount)
    }

    @Test fun rows_sorted_by_start() {
        val s = run(listOf(mo(18, 0, 18, 10), mo(9, 0, 9, 10)), listOf(rec(12, 0, 12, 10, MomentLabel.WALK)))
        assertEquals(listOf("09:00–09:10", "12:00–12:10", "18:00–18:10"), s.rows.map { it.time })
    }

    @Test fun steps_grouped() {
        assertEquals("1,240 steps · avg 110 bpm", run(listOf(mo(15, 0, 15, 20, steps = 1240))).rows[0].detail)
    }

    @Test fun newest_null_shows_sync() {
        val s = run(emptyList(), newest = null)
        assertNotNull(s.syncLine)
        assertEquals("No moments yet today.", s.emptyLine)
    }

    @Test fun stale_newest_shows_time() {
        val s = run(emptyList(), newest = t(13, 38))
        assertEquals("Open Zepp so today's moments are complete. Newest reading 13:38.", s.syncLine)
    }

    @Test fun dateLine() {
        val now = Instant.parse("2026-12-14T12:00:00Z")
        val s = ReviewBuilder.review(emptyList(), emptyList(), now, now, z)
        assertEquals("Mon 14 Dec", s.dateLine)
    }

    @Test fun toLabelCountsUnlabelled() {
        fun mui(label: MomentLabel?) = MomentUi("k", "15:00–15:20", MomentKind.STILL, "Still, heart up", "0 steps · avg 110 bpm", label)
        val s = ReviewState(null, listOf(mui(MomentLabel.WALK), mui(null), mui(null)), 0, null)
        assertEquals(2, s.toLabel())
    }

    @Test fun toLabelEmptyIsZero() {
        assertEquals(0, ReviewState(null, emptyList(), 0, null).toLabel())
    }
}
