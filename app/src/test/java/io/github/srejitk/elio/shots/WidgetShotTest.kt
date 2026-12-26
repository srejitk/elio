package io.github.srejitk.elio.shots

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import io.github.srejitk.elio.app.CachedToday
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.state.GlanceUi
import io.github.srejitk.elio.ui.state.NowInput
import io.github.srejitk.elio.ui.state.PlannedSession
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.state.SessionPhase
import io.github.srejitk.elio.ui.state.TodayMode
import io.github.srejitk.elio.ui.state.TodayState
import io.github.srejitk.elio.ui.state.Tone
import io.github.srejitk.elio.widget.CoffeeBody
import io.github.srejitk.elio.widget.TodayBody
import io.github.srejitk.elio.widget.TonightBody
import io.github.srejitk.elio.widget.WidgetModel
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The three widgets as Glance draws them (RemoteViews inflated and drawn), on a home screen's wallpaper, through the
 * day and in each state: design/compose-shots/widgets-<theme>-<state>.png.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WidgetShotTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 15)
    private fun at(h: Int, m: Int = 0) = day.atTime(h, m).toInstant(zone).toEpochMilli()

    private val tt = PlannedSession(Activity.TABLE_TENNIS, "Table tennis", 20 * 60, 45, 280)
    private fun input(min: Int, phase: SessionPhase = SessionPhase.PLANNED) =
        NowInput(min, tt, phase, runningMin = (min - 1200).coerceAtLeast(0), spare = 323, lastCallMin = 860, coffeeNowMg = 12,
            windDownMin = 1365, bedMin = 1410, alarmMin = 410, needMin = 442)
    private val segs = listOf(Segment(Activity.WALK, 240, false), Segment(Activity.EVERYDAY, 50, false),
        Segment(Activity.TABLE_TENNIS, 280, true), Segment(null, 330, true))
    private fun cached(min: Int, phase: SessionPhase = SessionPhase.PLANNED, left: Int = 610, cups: Int = 1) = CachedToday(day,
        TodayState(TodayMode.NORMAL, "Tue 15 Dec", "", left, 900, Tone.NORMAL, segs, emptyList(), "", emptyList(), null, 14, null,
            glance = GlanceUi(input(min, phase), listOf(414, 205, 232, 402, 399, 434, 449), "Tue 8", "Mon 14", 860, 12, 45, cups, 40)),
        at(min / 60, min % 60))

    // a launcher cell, as on the board: 4 columns across 358 dp with 12 dp gaps, rows 84 dp
    private val small = DpSize(173.dp, 180.dp)
    private val wide = DpSize(358.dp, 180.dp)
    private val tall = DpSize(358.dp, 276.dp)

    private fun today(min: Int, phase: SessionPhase = SessionPhase.PLANNED, savedMin: Int = min) =
        WidgetModel.today(cached(savedMin, phase), day, zone, at(min / 60, min % 60), setUp = true)

    @Test fun day() {
        home("morning") { ctx -> listOf(wide to { TodayBody(ctx, today(9 * 60)) }, small to { TonightBody(ctx, WidgetModel.tonight(cached(540), day, zone, at(9))) },
            small to { CoffeeBody(ctx, WidgetModel.coffee(cached(540, cups = 0), day, zone, at(9))) }) }
        home("afternoon") { ctx -> listOf(wide to { TodayBody(ctx, today(15 * 60 + 30)) }, small to { TonightBody(ctx, WidgetModel.tonight(cached(930), day, zone, at(15, 30))) },
            small to { CoffeeBody(ctx, WidgetModel.coffee(cached(930), day, zone, at(15, 30))) }) }
        home("session") { ctx -> listOf(wide to { TodayBody(ctx, today(20 * 60 + 24, SessionPhase.RUNNING)) }, small to { TonightBody(ctx, WidgetModel.tonight(cached(1224), day, zone, at(20, 24))) },
            small to { CoffeeBody(ctx, WidgetModel.coffee(cached(1224), day, zone, at(20, 24))) }) }
        home("winddown") { ctx -> listOf(wide to { TodayBody(ctx, today(23 * 60, SessionPhase.DONE)) }, small to { TonightBody(ctx, WidgetModel.tonight(cached(1380), day, zone, at(23))) },
            small to { CoffeeBody(ctx, WidgetModel.coffee(cached(1380), day, zone, at(23))) }) }
    }

    @Test fun sizesAndStates() {
        home("sizes") { ctx -> listOf(tall to { TodayBody(ctx, today(19 * 60 + 50)) }, small to { TodayBody(ctx, today(12 * 60)) },
            small to { TodayBody(ctx, today(12 * 60 + 10, savedMin = 8 * 60)) }) }
        home("empty") { ctx -> listOf(wide to { TodayBody(ctx, WidgetModel.today(null, day, zone, at(9), setUp = false)) },
            small to { TonightBody(ctx, WidgetModel.tonight(null, day, zone, at(9))) }, small to { CoffeeBody(ctx, WidgetModel.coffee(null, day, zone, at(9))) }) }
    }

    /** Lays [widgets] out as a launcher would (wide ones on their own row, small ones in pairs) and records both themes. */
    private fun home(state: String, widgets: (Context) -> List<Pair<DpSize, @Composable () -> Unit>>) {
        val dir = File(System.getProperty("elio.shotsDir") ?: "design/compose-shots").apply { mkdirs() }
        for (dark in listOf(false, true)) {
            RuntimeEnvironment.setQualifiers("w390dp-h844dp-" + (if (dark) "night" else "notnight") + "-xhdpi")
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            val d = ctx.resources.displayMetrics.density
            val list = widgets(ctx)
            val rows = mutableListOf<List<Pair<DpSize, @Composable () -> Unit>>>()
            list.forEach { w -> if (w.first.width > 200.dp || rows.lastOrNull()?.let { it.size == 2 || it[0].first.width > 200.dp } != false) rows += listOf(w) else rows[rows.size - 1] = rows.last() + w }
            val heightDp = 16 + rows.sumOf { it.maxOf { w -> w.first.height.value.toInt() } + 12 } + 4
            val bmp = Bitmap.createBitmap((390 * d).toInt(), (heightDp * d).toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val top = if (dark) 0xFF1B1E1C.toInt() else 0xFFD9E0D6.toInt()
            val bottom = if (dark) 0xFF101110.toInt() else 0xFFEFE7DB.toInt()
            canvas.drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(),
                Paint().apply { shader = LinearGradient(0f, 0f, 0f, bmp.height.toFloat(), top, bottom, Shader.TileMode.CLAMP) })
            var y = 16f
            rows.forEach { row ->
                var x = 16f
                row.forEach { (size, content) ->
                    val rv = runBlocking { GlanceRemoteViews().compose(ctx, size) { content() } }.remoteViews
                    val host = FrameLayout(ctx)
                    val v: View = rv.apply(ctx, host)
                    val wPx = (size.width.value * d).toInt()
                    val hPx = (size.height.value * d).toInt()
                    v.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
                    v.layout(0, 0, wPx, hPx)
                    canvas.save(); canvas.translate(x * d, y * d); v.draw(canvas); canvas.restore()
                    x += size.width.value + 12
                }
                y += row.maxOf { it.first.height.value } + 12
            }
            File(dir, "widgets-${if (dark) "dark" else "light"}-$state.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
