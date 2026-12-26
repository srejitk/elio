package io.github.srejitk.elio

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.TimeZone

/** The `-Pelio.testAbroad` run must really be abroad, or it proves nothing. Passes trivially at home. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TestPlaceTest {
    private val abroad = System.getProperty("user.timezone") == "Asia/Kathmandu"

    private fun check() {
        if (!abroad) return
        assertEquals(Locale.GERMANY, Locale.getDefault())
        assertEquals("Asia/Kathmandu", TimeZone.getDefault().id)
    }

    @Test fun plain() = check()

    @Test @Config(qualifiers = "+w390dp-h844dp-xhdpi")
    fun withItsOwnScreen() = check()
}
