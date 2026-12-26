package io.github.srejitk.elio.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class ModelsTest {
    @Test
    fun modelsCompile() {
        assertEquals(0, ActivitySession("a", Activity.RUN, Instant.EPOCH, null, Source.ELIO).pts)
    }
}
