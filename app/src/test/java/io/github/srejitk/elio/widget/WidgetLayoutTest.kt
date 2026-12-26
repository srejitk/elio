package io.github.srejitk.elio.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.Segment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What each size of the Today widget really puts on screen: Glance drops a column's children past the tenth, silently. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetLayoutTest {
    private val session = WidgetModel.Today(
        WidgetModel.Family.ACTIVITY, Activity.TABLE_TENNIS, "Starts at 20:00", "Table tennis · 45 min", "280 pts set aside.",
        "610", "pts left · of 900", listOf(Segment(Activity.WALK, 290, false), Segment(null, 610, true)),
        "Start session", WidgetModel.Button.Start(Activity.TABLE_TENNIS), WidgetModel.Tap.OPEN_APP, stale = false,
    )

    private fun texts(size: DpSize): List<String> {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val rv = runBlocking { GlanceRemoteViews().compose(ctx, size) { TodayBody(ctx, session) } }.remoteViews
        fun walk(v: View): List<String> = when (v) {
            is TextView -> listOf(v.text.toString())
            is ViewGroup -> (0 until v.childCount).flatMap { walk(v.getChildAt(it)) }
            else -> emptyList()
        }
        return walk(rv.apply(ctx, FrameLayout(ctx)))
    }

    @Test fun theTallCardKeepsItsReasonAndItsButton() =
        assertEquals(listOf("Starts at 20:00", "Table tennis · 45 min", "280 pts set aside.", "610", "pts left · of 900", "Start session"),
            texts(DpSize(358.dp, 276.dp)))

    @Test fun theWideCardHasTheButtonAndNoReason() =
        assertEquals(listOf("Starts at 20:00", "Table tennis · 45 min", "610", "pts left · of 900", "Start session"), texts(DpSize(358.dp, 180.dp)))

    @Test fun theSmallCardHasNoButton() =
        assertEquals(listOf("Starts at 20:00", "Table tennis · 45 min", "610", "pts left · of 900"), texts(DpSize(173.dp, 180.dp)))
}
