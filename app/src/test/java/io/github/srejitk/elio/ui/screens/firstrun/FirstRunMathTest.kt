package io.github.srejitk.elio.ui.screens.firstrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class FirstRunMathTest {
    @Test fun zonesDefaultAge() {
        // age 35 until typed: max = round(208 - 24.5) = 184
        assertEquals(184, FirstRunMath.maxBpm(35))
        assertEquals(184, FirstRunMath.maxBpm(null))
        assertEquals(listOf(122, 134, 147, 159), FirstRunMath.zones(null, 60))
        assertEquals(FirstRunMath.zones(35, 60), FirstRunMath.zones(null, 60))
        assertEquals(listOf(124, 136, 148, 160), FirstRunMath.zones(35, 64))
    }

    @Test fun zonesTyped() {
        assertEquals(173, FirstRunMath.maxBpm(50))
        assertEquals(listOf(117, 128, 139, 150), FirstRunMath.zones(50, 60))
    }

    @Test fun waterClamp() {
        assertEquals(2900, FirstRunMath.waterMl(90.5))
        assertNull(FirstRunMath.waterMl(null))
        assertEquals(1000, FirstRunMath.waterMl(30.0))
        assertEquals(4000, FirstRunMath.waterMl(300.0))
        assertEquals(2250, FirstRunMath.waterMl(70.0)) // 2240 -> nearest 50
        assertEquals("2,900 ml", FirstRunMath.waterText(2900))
    }

    @Test fun waterComma() {
        assertEquals(90.5, FirstRunMath.weight("90,5")!!, 0.0)
        assertEquals(2900, FirstRunMath.waterMl(FirstRunMath.weight("90,5")))
    }

    @Test fun lightsOutRounds() {
        assertEquals(LocalTime.of(23, 30), FirstRunMath.lightsOut(LocalTime.of(6, 50), 442))
        assertEquals(LocalTime.of(23, 15), FirstRunMath.lightsOut(LocalTime.of(6, 47), 450))
        assertEquals(LocalTime.of(23, 20), FirstRunMath.lightsOut(LocalTime.of(6, 48), 450))
        assertEquals(LocalTime.of(0, 30), FirstRunMath.lightsOut(LocalTime.of(8, 0), 450))
    }

    @Test fun ageInvalid() {
        assertNull(FirstRunMath.age("12")); assertEquals(13, FirstRunMath.age("13"))
        assertEquals(100, FirstRunMath.age(" 100 ")); assertNull(FirstRunMath.age("101")); assertNull(FirstRunMath.age("3x"))
        assertNull(FirstRunMath.weight("29.9")); assertEquals(30.0, FirstRunMath.weight("30")!!, 0.0)
        assertEquals(300.0, FirstRunMath.weight("300")!!, 0.0); assertNull(FirstRunMath.weight("300,1")); assertNull(FirstRunMath.weight("abc"))
        assertEquals("7h 22", FirstRunMath.dur(442)); assertEquals("7h 05", FirstRunMath.dur(425))
    }
}
