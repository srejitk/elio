package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff

enum class StepState { DONE, NEXT, LATER }

/** A mark on a [DayStrip]: [hour] on the 24h clock (fractions allowed), an optional glyph, a short label. */
data class StripMark(val hour: Float, val glyph: ImageVector?, val label: String, val ghost: Boolean = false)

/** The r5 `.card`: radius 28, card fill, inset 1dp ring, padding 20. Flat; no shadow. */
@Composable
fun FlatCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    val shape = RoundedCornerShape(28.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(20.dp), content = content)
}

/** Three label/value cells under a hairline. Items beyond three are ignored. */
@Composable
fun Stat3(items: List<Pair<String, String>>) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.take(3).forEach { (label, value) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, style = EbType.label, color = c.text2)
                    Text(value, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1)
                }
            }
        }
    }
}

/** Time, title with optional sub-line, and a state marker (done = filled check, next = ring, later = faint ring). */
@Composable
fun TimelineRow(time: String, title: String, sub: String?, state: StepState) {
    val c = ElioTheme.colors
    val done = state == StepState.DONE
    val lavender = c.sleep
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(time, Modifier.widthIn(min = 52.dp), style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text2, maxLines = 1, softWrap = false)
        Column(Modifier.weight(1f)) {
            Text(title, style = EbType.rowTitle.copy(fontWeight = if (state == StepState.NEXT) FontWeight.Bold else FontWeight.Medium), color = if (done) c.text2 else c.text1)
            if (sub != null) Text(sub, style = EbType.body, color = c.text2)
        }
        Box(
            Modifier.size(24.dp).clip(CircleShape).then(
                when (state) {
                    StepState.DONE -> Modifier.background(lavender.fill)
                    StepState.NEXT -> Modifier.border(4.dp, lavender.fill, CircleShape)
                    StepState.LATER -> Modifier.border(1.5.dp, c.reserveStrong.copy(alpha = 0.35f), CircleShape)
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Glyphs.check, null, tint = lavender.glyph, modifier = Modifier.size(14.dp))
        }
    }
}

/** Quiet inline notice on card2. No alarm hue. */
@Composable
fun Banner(text: String) {
    val c = ElioTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.card2).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Glyphs.info, null, tint = c.text2, modifier = Modifier.size(20.dp))
        Text(text, Modifier.weight(1f), style = EbType.body.copy(fontWeight = FontWeight.Medium), color = c.text1)
    }
}

/** Gap between a snackbar and the bottom bar below it. */
val SnackbarGap = 12.dp

/** Toast on the snackbar tokens: a dark bar on light, a light bar on dark. Callers inset it 12dp from the edges and place it [SnackbarGap] above a [BottomBar]. */
@Composable
fun ElioSnackbar(text: String, action: String?, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val s = ElioTheme.colors.snackbar
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().shadow(8.dp, shape, ambientColor = s.shadow, spotColor = s.shadow).clip(shape).background(s.bg)
            .heightIn(min = 52.dp).padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = EbType.body.copy(fontWeight = FontWeight.Medium), color = s.ink)
        if (action != null) SnackbarAction(action, s.accent, onAction)
    }
}

@Composable
private fun SnackbarAction(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = EbType.body.copy(fontWeight = FontWeight.Bold), color = color) }
}

/** "Undo · 5": the action label with the seconds left (middle dot U+00B7). */
internal fun undoLabel(secondsLeft: Int): String = "Undo \u00B7 ${secondsLeft.coerceAtLeast(0)}"

/** Undo toast for the 5-second window after an action: text, "Undo · N" in the accent, and a 3dp bar that drains continuously over the 5 s (per-second steps under reduced motion). */
@Composable
fun UndoSnackbar(text: String, secondsLeft: Int, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val s = ElioTheme.colors.snackbar
    val shape = RoundedCornerShape(16.dp)
    val frac = (secondsLeft / 5f).coerceIn(0f, 1f)
    val off = LocalAnimationsOff.current
    var startedAtMs by remember(text) { mutableStateOf<Long?>(null) }
    var lastSeconds by remember(text) { mutableStateOf<Int?>(null) }
    LaunchedEffect(text, secondsLeft) {
        val cur = secondsLeft.coerceIn(0, 5)
        val prev = lastSeconds
        // A new undo window restarts the bar; ticks inside the window leave the continuous drain alone.
        if (startedAtMs == null || prev == null || cur > prev) {
            startedAtMs = withFrameMillis { it } - (5 - cur) * 1000L
        }
        lastSeconds = cur
    }
    Box(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().shadow(8.dp, shape, ambientColor = s.shadow, spotColor = s.shadow).clip(shape).background(s.bg)
            .heightIn(min = 52.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, Modifier.weight(1f), style = EbType.body, color = s.ink)
            SnackbarAction(undoLabel(secondsLeft), s.accent, onUndo)
        }
        val start = startedAtMs
        if (off || start == null) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(frac).height(3.dp).background(s.accent))
        } else {
            DrainLine(start, 5000, s.accent, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** Sticky bottom group: fades from transparent to base over 28dp, actions stacked 4dp apart. */
@Composable
fun BottomBar(content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    Column(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to c.base.copy(alpha = 0f), 0.34f to c.base, 1f to c.base))
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 22.dp).navigationBarsPadding().testTag("bottomBar"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp), content = content,
    )
}

/** Modal bottom sheet over a scrim: radius 28 top, grab handle, card fill. */
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SheetBody(onDismiss, content)
    }
}

/** The sheet drawing without a window, so shots and previews can host it inline. */
@Composable
fun SheetBody(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = ElioTheme.colors
    Box(Modifier.fillMaxSize().background(c.sheetScrim).clickable(onClick = onDismiss)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(c.card).clickable(enabled = false) {}.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.reserveStrong))
            Box(Modifier.height(16.dp))
            content()
        }
    }
}

/** Five heart-rate zone rows (Z1..Z5): label, bar scaled to the longest, minutes. Fewer than five rows are drawn as given. */
@Composable
fun ZoneBars(minutes: List<Int>) {
    val c = ElioTheme.colors
    val ink = c.tableTennis.fill
    val max = (minutes.maxOrNull() ?: 0).coerceAtLeast(1)
    val mix = listOf(0.35f, 0.5f, 0.7f, 0.85f, 1f)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        minutes.take(5).forEachIndexed { i, m ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Z${i + 1}", Modifier.width(28.dp), style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = c.text2)
                Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(c.track)) {
                    Box(
                        Modifier.fillMaxSize().layout { mm, cs ->
                            val w = maxOf((cs.maxWidth * m / max.toFloat()).toInt(), 4.dp.roundToPx())
                            val p = mm.measure(androidx.compose.ui.unit.Constraints.fixed(w, cs.maxHeight))
                            layout(cs.maxWidth, cs.maxHeight) { p.place(0, 0) }
                        }.clip(RoundedCornerShape(7.dp)).background(lerp(c.track, ink, mix[i])),
                    )
                }
                Text("$m min", Modifier.width(64.dp), style = EbType.body.copy(fontWeight = FontWeight.SemiBold), color = c.text1, textAlign = TextAlign.End, maxLines = 1)
            }
        }
    }
}

private fun lerp(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

/**
 * Where each mark's circle sits along a strip [width] wide: its own hour, except that circles closer than [minGap] are pushed
 * apart (evenly, so the pair stays centred on where they belong) and kept inside [0, width]. Far-apart marks do not move.
 */
internal fun stripMarkXs(hours: List<Float>, fromH: Int, span: Float, width: Float, minGap: Float): List<Float> {
    val xs = hours.map { width * ((it - fromH) / span).coerceIn(0f, 1f) }.toMutableList()
    val order = xs.indices.sortedBy { xs[it] }
    repeat(order.size) {
        for (k in 0 until order.size - 1) {
            val a = order[k]; val b = order[k + 1]
            val d = xs[b] - xs[a]
            if (d < minGap) { val push = (minGap - d) / 2f; xs[a] -= push; xs[b] += push }
        }
        for (i in xs.indices) xs[i] = xs[i].coerceIn(0f, width)
    }
    return xs
}

/** A card with an hour axis from [fromH] to [toH] and marks hung on it (bedtime, caffeine cut-off, etc.). */
@Composable
fun DayStrip(fromH: Int, toH: Int, marks: List<StripMark>) {
    val c = ElioTheme.colors
    val tm = rememberTextMeasurer()
    val hourStyle = EbType.label
    val lblStyle = EbType.label.copy(fontWeight = FontWeight.SemiBold)
    val span = (toH - fromH).coerceAtLeast(1).toFloat()
    val shape = RoundedCornerShape(20.dp)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val circleGap = 24.dp
    Column(Modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.ring, shape).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            // the 16dp label sits above its circle; larger text wraps and needs more room, so the strip grows rather than overlap
            val labelH = marks.filter { !it.ghost && it.label.isNotEmpty() }.maxOfOrNull {
                with(density) { tm.measure(it.label, lblStyle, constraints = androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxWidth)).size.height.toDp() }
            } ?: 0.dp
            val lift = (labelH - 16.dp).coerceAtLeast(0.dp)
            Box(Modifier.fillMaxWidth().height((if (marks.any { it.ghost }) 80.dp else 64.dp) + lift)) {
                Canvas(Modifier.fillMaxSize()) {
                    val inset = 12.dp.toPx()
                    val w = size.width - 2 * inset
                    val liftPx = lift.toPx()
                    val markX = stripMarkXs(marks.map { it.hour }, fromH, span, w, circleGap.toPx())
                    val axisY = 38.dp.toPx() + liftPx
                    drawLine(c.reserveStrong, Offset(inset, axisY), Offset(inset + w, axisY), 1.5.dp.toPx(), StrokeCap.Round)
                    val step = if (span > 12) 4 else if (span > 6) 2 else 1
                    var h = fromH
                    while (h <= toH) {
                        val x = inset + w * (h - fromH) / span
                        drawLine(c.reserveStrong, Offset(x, axisY - 3.dp.toPx()), Offset(x, axisY + 3.dp.toPx()), 1.dp.toPx())
                        val t = tm.measure("%02d".format(h % 24), hourStyle.copy(color = c.text2))
                        drawText(t, topLeft = Offset(x - t.size.width / 2f, axisY + 8.dp.toPx()))
                        h += step
                    }
                    marks.forEachIndexed { mi, m ->
                        val x = inset + markX[mi]
                        val col = if (m.glyph == null) c.text2 else c.sleep.ink
                        val a = if (m.ghost) 0.4f else 1f
                        val r = 11.dp.toPx()
                        val cy = axisY - 14.dp.toPx()
                        drawCircle(c.card, r, Offset(x, cy))
                        drawCircle(
                            col.copy(alpha = a), r, Offset(x, cy),
                            style = Stroke(1.5.dp.toPx(), pathEffect = if (m.ghost) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())) else null),
                        )
                        val t = tm.measure(m.label, lblStyle.copy(color = col.copy(alpha = a)), constraints = androidx.compose.ui.unit.Constraints(maxWidth = size.width.toInt()))
                        drawText(t, topLeft = Offset((x - t.size.width / 2f).coerceIn(0f, (size.width - t.size.width).coerceAtLeast(0f)), if (m.ghost) axisY + 8.dp.toPx() + 14.dp.toPx() else 0f))
                    }
                }
                // glyphs sit inside the mark circles
                marks.forEachIndexed { mi, m ->
                    val g = m.glyph ?: return@forEachIndexed
                    Box(
                        Modifier.fillMaxSize().layout { mm, cs ->
                            val p = mm.measure(cs)
                            layout(p.width, p.height) { p.place(0, 0) }
                        }.drawBehind {},
                    ) {
                        Box(
                            Modifier.layout { mm, cs ->
                                val p = mm.measure(cs)
                                val inset = 12.dp.roundToPx()
                                val w = cs.maxWidth - 2 * inset
                                val x = inset + stripMarkXs(marks.map { it.hour }, fromH, span, w.toFloat(), circleGap.toPx())[mi].toInt()
                                layout(cs.maxWidth, cs.maxHeight) { p.place(x - p.width / 2, 24.dp.roundToPx() + lift.roundToPx() - p.height / 2) }
                            }.size(14.dp).alpha(if (m.ghost) 0.4f else 1f),
                        ) { Icon(g, null, tint = c.sleep.ink, modifier = Modifier.fillMaxSize()) }
                    }
                }
            }
        }
    }
}

/** Small three-way range switch: pill outline, selected segment tinted. */
@Composable
fun RangeMini(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = ElioTheme.colors
    Row(
        Modifier.widthIn(min = 136.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max).heightIn(min = 30.dp)
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min).border(1.dp, c.reserve, CircleShape).padding(2.dp),
    ) {
        options.forEachIndexed { i, o ->
            Box(
                Modifier.weight(1f).fillMaxSize().clip(CircleShape)
                    .background(if (i == selected) c.text1.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(i) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(o, style = EbType.label.copy(fontWeight = FontWeight.SemiBold), color = if (i == selected) c.text1 else c.text2, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Static loading block (text1 at 8%), no numbers, no shimmer. */
@Composable
fun Skeleton(height: Dp, radius: Dp = 12.dp) {
    val c = ElioTheme.colors
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(radius)).background(c.text1.copy(alpha = 0.08f)))
}

/** Calm empty state for use inside a Scene: neutral glyph, title, one plain line, one filled pill. No container, no red. */
@Composable
fun StateEmpty(title: String, sub: String, action: String, onAction: () -> Unit, glyph: ImageVector = Glyphs.cloudOff) {
    val c = ElioTheme.colors
    Column(Modifier.fillMaxWidth().padding(28.dp).testTag("stateEmpty"), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(glyph, null, tint = c.text2, modifier = Modifier.size(24.dp))
        Box(Modifier.height(14.dp))
        Text(title, style = EbType.title, color = c.text1, textAlign = TextAlign.Center)
        Text(sub, Modifier.padding(top = 8.dp), style = EbType.body, color = c.text2, textAlign = TextAlign.Center)
        Box(Modifier.height(20.dp))
        Box(
            Modifier.heightIn(min = 64.dp).clip(CircleShape).background(c.pill).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center,
        ) { Text(action, style = EbType.rowTitle.copy(fontWeight = FontWeight.Bold), color = c.pillInk) }
    }
}
