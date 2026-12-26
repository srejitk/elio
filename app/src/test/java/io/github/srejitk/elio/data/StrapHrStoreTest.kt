package io.github.srejitk.elio.data

import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.data.db.ElioDatabase
import io.github.srejitk.elio.data.db.HrMinuteRow
import io.github.srejitk.elio.engine.HrSample
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StrapHrStoreTest {
    private val dbs = mutableListOf<ElioDatabase>()
    private fun store() = RoomStore(ElioDatabase.inMemory(ApplicationProvider.getApplicationContext()).also { dbs += it })

    @After fun close() { dbs.forEach { it.close() } }

    private val base = Instant.parse("2026-11-01T06:00:00Z").toEpochMilli()

    @Test fun a_minute_reads_back_at_its_middle_inside_the_window_only() {
        val s = store()
        s.putHrMinutes(listOf(HrMinuteRow(base - 60_000, 50, 60), HrMinuteRow(base, 70, 58), HrMinuteRow(base + 60_000, 72, 60), HrMinuteRow(base + 120_000, 74, 60)))
        val got = s.strapHr(Instant.ofEpochMilli(base), Instant.ofEpochMilli(base + 120_000))
        assertEquals(listOf(HrSample(Instant.ofEpochMilli(base + 30_000), 70), HrSample(Instant.ofEpochMilli(base + 90_000), 72)), got)
    }

    @Test fun writing_a_minute_twice_keeps_the_latest() {
        val s = store()
        s.putHrMinutes(listOf(HrMinuteRow(base, 70, 10)))
        s.putHrMinutes(listOf(HrMinuteRow(base, 71, 60)))
        assertEquals(listOf(71), s.strapHr(Instant.ofEpochMilli(base), Instant.ofEpochMilli(base + 60_000)).map { it.bpm })
    }
}
