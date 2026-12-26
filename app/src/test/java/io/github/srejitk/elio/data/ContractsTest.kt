package io.github.srejitk.elio.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ContractsTest {

    @Test
    fun profileDefaults() {
        val p = Profile(35, true, 70.0)
        assertEquals(5.0, p.caffeineHalfLifeH, 0.0)
        assertEquals(ThemePref.SYSTEM, p.theme)
    }
}
