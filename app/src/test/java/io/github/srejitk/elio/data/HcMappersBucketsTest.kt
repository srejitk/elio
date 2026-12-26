package io.github.srejitk.elio.data

import io.github.srejitk.elio.engine.StepBucket
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class HcMappersBucketsTest {
    private val z = HcMappers.ZEPP_PACKAGE
    private fun t(m: Int) = Instant.parse("2026-11-21T09:00:00Z").plusSeconds(m * 60L)

    @Test fun non_zepp_dropped() {
        val r = HcMappers.zeppBuckets(listOf(Triple(z, t(0), t(10)), Triple("com.google.android.apps.fitness", t(0), t(10))), listOf(400, 400))
        assertEquals(listOf(StepBucket(t(0), t(10), 400)), r)
    }

    @Test fun sorted_by_start() {
        val r = HcMappers.zeppBuckets(listOf(Triple(z, t(10), t(20)), Triple(z, t(0), t(10))), listOf(5, 7))
        assertEquals(listOf(t(0), t(10)), r.map { it.start })
    }

    @Test fun zero_count_dropped() {
        assertEquals(emptyList<StepBucket>(), HcMappers.zeppBuckets(listOf(Triple(z, t(0), t(10))), listOf(0)))
    }

    @Test fun duplicate_slot_not_double_counted() {
        val r = HcMappers.zeppBuckets(listOf(Triple(z, t(0), t(10)), Triple(z, t(0), t(10))), listOf(300, 300))
        assertEquals(listOf(StepBucket(t(0), t(10), 300)), r)
    }
}
