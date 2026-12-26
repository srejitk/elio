package io.github.srejitk.elio.app

import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.theme.EbColors
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The window colour shown before Compose paints must be the theme's own base, light and dark. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WindowBackgroundTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test @Config(qualifiers = "+notnight") fun lightWindowIsTheLightBase() =
        assertEquals(EbColors.Light.base.toArgb(), ctx.getColor(R.color.window_bg))

    @Test @Config(qualifiers = "+night") fun darkWindowIsTheDarkBase() =
        assertEquals(EbColors.Dark.base.toArgb(), ctx.getColor(R.color.window_bg))
}
