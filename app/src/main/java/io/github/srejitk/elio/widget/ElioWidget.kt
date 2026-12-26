package io.github.srejitk.elio.widget

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.srejitk.elio.MainActivity
import io.github.srejitk.elio.R
import io.github.srejitk.elio.app.AppContainer
import io.github.srejitk.elio.app.ElioApp
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.notify.NudgeScheduler
import io.github.srejitk.elio.ui.components.ChartMath
import io.github.srejitk.elio.ui.state.Segment
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbColors
import io.github.srejitk.elio.ui.theme.WidgetInk
import java.time.ZoneId
import androidx.glance.unit.ColorProvider as GlanceColor

/*
 * The three home-screen widgets, one subject each, in the same tokens as the app and following the system's light or
 * dark setting. What they say comes from WidgetModel; this file only draws it. Glance draws no dashes, hatching or
 * motion, and a row or column keeps only its first ten children.
 */

private val LIGHT = EbColors.Light
private val DARK = EbColors.Dark

private fun cp(light: Color, dark: Color) = ColorProvider(day = light, night = dark)
private fun cp(pick: (EbColors) -> Color) = cp(pick(LIGHT), pick(DARK))
private fun fam(pick: (EbColors) -> ActivityColors, part: (ActivityColors) -> Color) = cp(part(pick(LIGHT)), part(pick(DARK)))

/** The body text under a title: a step quieter than the title, louder than a caption. */
private val WHY = cp(WidgetInk.whyLight, WidgetInk.whyDark)

/** The bar's and the quiet button's track on a tinted card. */
private val TRACK = cp(WidgetInk.trackLight, WidgetInk.trackDark)
private val QUIET = cp(WidgetInk.quietLight, WidgetInk.quietDark)

/** The cached Today, the logical day, and whether Elio is set up at all; null before the app has a container. */
private class Source(val container: AppContainer) {
    val cached = container.todayCache.load()
    val day = container.publisher.cachedDay()
    val setUp = container.store.profile() != null
}

private fun source(context: Context): Source? = (context.applicationContext as? ElioApp)?.container?.let(::Source)

/** Opens Elio on the screen [tap] names. */
private fun open(context: Context, tap: WidgetModel.Tap): Action {
    val route = when (tap) {
        WidgetModel.Tap.SESSION -> "session"
        WidgetModel.Tap.WIND_DOWN -> "winddown"
        WidgetModel.Tap.SLEEP -> "sleep"
        WidgetModel.Tap.ENERGY -> "energy"
        WidgetModel.Tap.OPEN_APP, WidgetModel.Tap.FIRST_RUN -> null
    }
    val i = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    route?.let { i.putExtra(NudgeScheduler.EXTRA_ROUTE, it).setAction("elio.widget.$it") }
    return actionStartActivity(i)
}

private fun press(context: Context, b: WidgetModel.Button): Action = when (b) {
    is WidgetModel.Button.Start -> actionStartActivity(WidgetActionActivity.start(context, b.activity))
    WidgetModel.Button.Coffee -> actionStartActivity(WidgetActionActivity.coffee(context))
    is WidgetModel.Button.Open -> open(context, b.tap)
}

/** The card every widget sits on: the system's widget radius from Android 12, its own colour, a tap through. */
@Composable
private fun Card(bg: GlanceColor, tap: Action, pad: Dp, content: @Composable ColumnScope.() -> Unit) {
    val m = GlanceModifier.fillMaxSize().appWidgetBackground().let {
        if (Build.VERSION.SDK_INT >= 31) it.cornerRadius(android.R.dimen.system_app_widget_background_radius) else it.cornerRadius(24.dp)
    }.background(bg).clickable(tap).padding(pad)
    Column(m) { content() }
}

@Composable
private fun Pill(label: String, bg: GlanceColor, ink: GlanceColor, action: Action, modifier: GlanceModifier, height: Dp = 40.dp, size: TextUnit = 14.sp, icon: Int? = null) {
    Box(modifier.height(height).background(bg).cornerRadius(height / 2).clickable(action), contentAlignment = Alignment.Center) {
        Row(GlanceModifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Image(ImageProvider(icon), null, GlanceModifier.size(16.dp), colorFilter = ColorFilter.tint(ink))
                Spacer(GlanceModifier.width(6.dp))
            }
            Text(label, style = TextStyle(color = ink, fontSize = size, fontWeight = FontWeight.Medium), maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------------------------------------------------ Today

/** Now's next step in miniature: what to do, in the colour of it, the points left and one button. */
class ElioWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val src = source(context)
        val now = System.currentTimeMillis()
        val t = WidgetModel.today(src?.cached, src?.day ?: java.time.LocalDate.MIN, ZoneId.systemDefault(), now, src?.setUp ?: true)
        provideContent { TodayBody(context, t) }
    }
}

private fun familyColors(f: WidgetModel.Family, a: Activity?): ((EbColors) -> ActivityColors)? = when (f) {
    WidgetModel.Family.WALK -> { c -> c.walk }
    WidgetModel.Family.ACTIVITY -> { c -> c.activity(a ?: Activity.WALK) }
    WidgetModel.Family.CAFFEINE -> { c -> c.caffeine }
    WidgetModel.Family.SLEEP -> { c -> c.sleep }
    WidgetModel.Family.RECOVERY -> { c -> c.meditation }
    WidgetModel.Family.PLAIN -> null
}

@Composable
internal fun TodayBody(context: Context, t: WidgetModel.Today) {
    val size = LocalSize.current
    val wide = size.width.value >= 250f
    val tall = size.height.value >= 200f
    val f = familyColors(t.family, t.activity)
    val bg = f?.let { fam(it) { a -> a.tint } } ?: cp { it.card }
    val accent = f?.let { fam(it) { a -> a.fill } } ?: cp { it.text1 }
    val eyeInk = if (t.stale || f == null) cp { it.text2 } else fam(f) { a -> a.ink }
    val pillBg = f?.let { fam(it) { a -> a.fill } } ?: cp { it.pill }
    val pillInk = f?.let { fam(it) { a -> a.pillInk } } ?: cp { it.pillInk }
    val text1 = cp { it.text1 }
    val action = t.button?.let { press(context, it) }
    Card(bg, open(context, t.tap), 16.dp) {
        // one child of the card, not five: Glance keeps only a column's first ten, and the tall card's button came eleventh
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.size(7.dp).background(accent).cornerRadius(4.dp)) {}
                Spacer(GlanceModifier.width(6.dp))
                // "As of 08:00 · open Elio to update" fits only the wide card; the small one keeps the time
                val eyebrow = if (t.stale && !wide) t.eyebrow.substringBefore(" · ") else t.eyebrow
                Text(eyebrow, style = TextStyle(color = eyeInk, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            }
            Spacer(GlanceModifier.height(6.dp))
            Text(t.title, style = TextStyle(color = text1, fontSize = if (wide) 22.sp else 17.sp, fontWeight = FontWeight.Medium),
                maxLines = if (wide) 2 else 3)
            // the reason fits only when the card is tall, or there is nothing else to say (not set up)
            if (t.why.isNotBlank() && (tall || (t.pts == null && wide))) {
                Spacer(GlanceModifier.height(6.dp))
                Text(t.why, style = TextStyle(color = WHY, fontSize = 13.sp), maxLines = 2)
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        val pts = t.pts
        if (pts != null) {
            val side = wide && !tall && action != null && t.cta != null
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.Bottom) {
                    Text(pts, style = TextStyle(color = text1, fontSize = if (tall) 26.sp else if (wide) 24.sp else 22.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    Spacer(GlanceModifier.width(5.dp))
                    Text(t.ptsUnit, style = TextStyle(color = WHY, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.padding(bottom = 3.dp))
                }
                if (side && action != null && t.cta != null) {
                    Spacer(GlanceModifier.width(12.dp))
                    Pill(t.cta, pillBg, pillInk, action, GlanceModifier)
                }
            }
            // full width, so every segment's width is exact: Glance cannot measure the button beside it
            if (t.segments.isNotEmpty()) {
                Spacer(GlanceModifier.height(8.dp))
                Bar(t.segments, size.width.value - 32f)
            }
        } else if (action != null && t.cta != null && !tall) {
            Pill(t.cta, pillBg, pillInk, action, GlanceModifier)
        }
        if (tall && action != null && t.cta != null) {
            Spacer(GlanceModifier.height(12.dp))
            Pill(t.cta, pillBg, pillInk, action, GlanceModifier.fillMaxWidth(), height = 44.dp, size = 15.sp)
        }
    }
}

/**
 * The budget as one row on the track: spent in each activity's colour, planned as its colour a third of the way onto
 * the card (Glance has no hatching), spare as the track itself. Each segment carries its own gap; the last takes the rest.
 */
@Composable
private fun Bar(segments: List<Segment>, widthDp: Float) {
    val gap = 2f
    val widths = ChartMath.segmentWidths(segments, widthDp, gap)
    Row(GlanceModifier.fillMaxWidth().height(8.dp).background(TRACK).cornerRadius(4.dp)) {
        segments.forEachIndexed { i, s ->
            val last = i == segments.lastIndex
            val outer = (if (last) GlanceModifier.defaultWeight() else GlanceModifier.width((widths[i] + gap).dp))
                .fillMaxHeight().padding(end = if (last) 0.dp else gap.dp)
            val a = s.activity
            val color = when {
                a == null -> TRACK
                s.planned -> cp(ColorMath.mix(LIGHT.card, LIGHT.activity(a).fill, 0.38f), ColorMath.mix(DARK.card, DARK.activity(a).fill, 0.38f))
                else -> cp(LIGHT.activity(a).fill, DARK.activity(a).fill)
            }
            Box(outer) { if (a != null) Box(GlanceModifier.fillMaxSize().background(color).cornerRadius(2.dp)) {} }
        }
    }
}

class ElioWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ElioWidget()
}

// ---------------------------------------------------------------------------------------------------------- Tonight

/** Lights out and the alarm by day, last night in the morning, and the last seven nights against the need. */
class TonightWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val src = source(context)
        val n = WidgetModel.tonight(src?.cached, src?.day ?: java.time.LocalDate.MIN, ZoneId.systemDefault(), System.currentTimeMillis())
        provideContent { TonightBody(context, n) }
    }
}

private const val BARS_DP = 30f

@Composable
internal fun TonightBody(context: Context, n: WidgetModel.Tonight) {
    val s: (EbColors) -> ActivityColors = { it.sleep }
    Card(fam(s) { it.tint }, open(context, n.tap), 14.dp) {
        Text(n.eyebrow, style = TextStyle(color = fam(s) { it.ink }, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Text(n.big, style = TextStyle(color = cp { it.text1 }, fontSize = if (n.bigIsWord) 22.sp else 34.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Text(n.line, style = TextStyle(color = WHY, fontSize = 12.sp), maxLines = 3)
        Spacer(GlanceModifier.defaultWeight())
        if (n.nights.isNotEmpty()) {
            val top = maxOf(540, n.nights.filterNotNull().maxOrNull() ?: 0, n.needMin + 30)
            Box(GlanceModifier.fillMaxWidth().height(BARS_DP.dp)) {
                Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                    n.nights.forEachIndexed { i, m ->
                        val h = ((m ?: 0).toFloat() / top * BARS_DP).coerceAtLeast(if (m == null) 2f else 3.6f)
                        val color = when {
                            m == null -> TRACK
                            m >= n.needMin -> fam(s) { it.fill }
                            else -> cp { it.sleepLight }
                        }
                        Box(GlanceModifier.defaultWeight().fillMaxHeight().padding(end = if (i == n.nights.lastIndex) 0.dp else 4.dp), contentAlignment = Alignment.BottomStart) {
                            Box(GlanceModifier.fillMaxWidth().height(h.dp).background(color).cornerRadius(2.dp)) {}
                        }
                    }
                }
                // the need, as a hairline across the bars
                Column(GlanceModifier.fillMaxSize()) {
                    Spacer(GlanceModifier.height((BARS_DP - n.needMin.toFloat() / top * BARS_DP).dp))
                    Box(GlanceModifier.fillMaxWidth().height(1.dp).background(cp(WidgetInk.needLight, WidgetInk.needDark))) {}
                }
            }
            Spacer(GlanceModifier.height(3.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                Text(n.from, style = TextStyle(color = cp { it.text2 }, fontSize = 10.sp), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                Text(n.to, style = TextStyle(color = cp { it.text2 }, fontSize = 10.sp), maxLines = 1)
            }
        }
    }
}

class TonightWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TonightWidget()
}

// ----------------------------------------------------------------------------------------------------------- Coffee

/** When the next cup fits, what is in you at bedtime, and one tap to log a cup. */
class CoffeeWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val src = source(context)
        val c = WidgetModel.coffee(src?.cached, src?.day ?: java.time.LocalDate.MIN, ZoneId.systemDefault(), System.currentTimeMillis())
        provideContent { CoffeeBody(context, c) }
    }
}

@Composable
internal fun CoffeeBody(context: Context, c: WidgetModel.Coffee) {
    val k: (EbColors) -> ActivityColors = { it.caffeine }
    Card(fam(k) { it.tint }, open(context, WidgetModel.Tap.ENERGY), 14.dp) {
        Text(c.eyebrow, style = TextStyle(color = fam(k) { it.ink }, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Text(c.big, style = TextStyle(color = cp { it.text1 }, fontSize = if (c.bigIsWord) 22.sp else 34.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Spacer(GlanceModifier.height(2.dp))
        Text(c.line, style = TextStyle(color = WHY, fontSize = 12.sp), maxLines = 3)
        // a 3-line reason on a short 2×2 would otherwise touch the button
        Spacer(GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.height(8.dp))
        // past last call the button stays, but quiet: Elio logs what you drink, it doesn't push the next one
        Pill("Log coffee", if (c.loud) fam(k) { it.fill } else QUIET, if (c.loud) fam(k) { it.pillInk } else cp { it.text1 },
            actionStartActivity(WidgetActionActivity.coffee(context)), GlanceModifier.fillMaxWidth(), icon = R.drawable.ic_widget_coffee)
    }
}

class CoffeeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CoffeeWidget()
}
