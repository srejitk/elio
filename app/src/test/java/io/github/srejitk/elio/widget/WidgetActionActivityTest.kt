package io.github.srejitk.elio.widget

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.MainActivity
import io.github.srejitk.elio.engine.Activity
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetActionActivityTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After fun reset() = PendingWidgetAction.clear()

    private fun launch(intent: Intent) = Robolectric.buildActivity(WidgetActionActivity::class.java, intent).create().get()

    @Test fun coffeeIsRecordedMainActivityStartedAndTrampolineFinishes() {
        val a = launch(WidgetActionActivity.coffee(ctx))
        assertEquals(WidgetAction.Coffee, PendingWidgetAction.pending.value?.action)
        val started = shadowOf(a).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component!!.className)
        assertTrue(a.isFinishing)
    }

    @Test fun startCarriesTheActivity() {
        launch(WidgetActionActivity.start(ctx, Activity.TABLE_TENNIS))
        assertEquals(WidgetAction.Start(Activity.TABLE_TENNIS), PendingWidgetAction.pending.value?.action)
    }

    @Test fun unknownOrMissingExtrasStoreNothingButStillOpenTheApp() {
        val bad = Intent(ctx, WidgetActionActivity::class.java).putExtra("type", "start").putExtra("activity", "NOPE")
        val a = launch(bad)
        assertNull(PendingWidgetAction.pending.value)
        assertNotNull(shadowOf(a).nextStartedActivity)
        launch(Intent(ctx, WidgetActionActivity::class.java))
        assertNull(PendingWidgetAction.pending.value)
    }

    @Test fun everydayIsNeverStarted() {
        launch(WidgetActionActivity.start(ctx, Activity.EVERYDAY))
        assertNull(PendingWidgetAction.pending.value)
    }
}
