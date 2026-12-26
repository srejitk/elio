package io.github.srejitk.elio.ui.screens.session

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.engine.Activity
import io.github.srejitk.elio.ui.components.ActionPill
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.components.HeroCard
import io.github.srejitk.elio.ui.components.KeepScreenOn
import io.github.srejitk.elio.ui.components.StatTile
import io.github.srejitk.elio.ui.components.elapsedClock
import io.github.srejitk.elio.ui.state.LiveMode
import io.github.srejitk.elio.ui.state.LiveSessionState
import io.github.srejitk.elio.ui.theme.ColorMath
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.Format
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.Motion
import kotlinx.coroutines.delay
import java.time.LocalTime

private const val UNDO_MS = 5_000L

/** Where the bpm would be when no strap was ever connected. */
internal const val NO_STRAP = "No strap. Your watch's heart rate fills in later."

/** Shown under the guidance when no strap is feeding the session. */
internal const val ZONES_LATER = "Zones fill in when your watch syncs to Health Connect."

@Composable
fun LiveSessionScreen(
    state: LiveSessionState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
    onUndo: () -> Unit,
    onBack: () -> Unit,
    onDiscard: () -> Unit = {},
    startedLabel: String? = null,
    onRetryStrap: () -> Unit = {},
) {
    val c = ElioTheme.colors
    var ended by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val lost = state.mode == LiveMode.STRAP_LOST
    val paused = state.mode == LiveMode.PAUSED
    val hero = heroText(state)
    // read mid-effort, hands busy: the screen must not sleep under it
    KeepScreenOn()
    LaunchedEffect(ended) {
        if (ended) { delay(UNDO_MS); ended = false }
    }
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        val started = startedLabel ?: remember(state.title) { LocalTime.now().minusSeconds(state.elapsedSec).let { "Started %02d:%02d".format(it.hour, it.minute) } }
        ElioHeader(title = state.title, lead = HeaderLead.DOWN, onLead = onBack, detail = started, leadLabel = stringResource(R.string.back_to_now_session_keeps_running), trailing = {
            StrapPill(lost, onRetryStrap)
            MoreButton { confirmDiscard = true }
        })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LiveHeroCard(hero, state.guidance, state.activity)
            HeartRateCard(state, state.activity)
            LivePointsCard(state)
            Row(Modifier.fillMaxWidth().alpha(if (paused) 0.5f else 1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!paused) StatTile("Elapsed", elapsedClock(state.elapsedSec), Modifier.weight(1f))
                StatTile("Average", if (lost) "—" else state.avgBpm?.toString() ?: "—", Modifier.weight(1f), unit = if (!lost && state.avgBpm != null) "bpm" else null)
                StatTile("Peak", state.peakBpm?.toString() ?: "—", Modifier.weight(1f), unit = if (state.peakBpm != null) "bpm" else null)
            }
            if (paused) Text(stringResource(R.string.paused_not_counting), style = EbType.headerDetail, color = c.text2)
            state.steps?.let { Text("${Format.count(it)} steps", style = EbType.body, color = c.text2, modifier = Modifier.padding(horizontal = 8.dp)) }
            if (state.zonesPending) {
                Text(NO_STRAP, style = EbType.body, color = c.text2, modifier = Modifier.padding(horizontal = 8.dp))
                Text(ZONES_LATER, style = EbType.caption, color = c.text2, modifier = Modifier.padding(horizontal = 8.dp).testTag("zonesLater"))
            } else {
                val tip = state.tip.ifEmpty { state.tips.firstOrNull().orEmpty() }
                if (tip.isNotEmpty()) Text(tip, style = EbType.body, color = c.text2, modifier = Modifier.padding(horizontal = 8.dp))
            }
            Box(Modifier.size(4.dp))
        }
        val off = LocalAnimationsOff.current
        AnimatedVisibility(
            visible = ended,
            enter = if (off) EnterTransition.None else fadeIn(tween(200, easing = Motion.EaseOut)) + expandVertically(tween(200, easing = Motion.EaseOut)),
            exit = if (off) ExitTransition.None else fadeOut(tween(150)) + shrinkVertically(tween(150)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp)).background(c.pill)
                    .heightIn(min = 48.dp).clickable(role = Role.Button) { onUndo(); ended = false }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.ended_undo), style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.pillInk)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = if (paused) "Resume" else "Pause"
            val click = if (paused) onResume else onPause
            if (hero.caution) CautionPill(label, click, Modifier.weight(1f))
            else ActionPill(label, null, onClick = click, modifier = Modifier.weight(1f), activity = state.activity, tall = true)
            HoldToEndButton(onEnd = { onEnd(); ended = true }, modifier = Modifier.weight(1f))
        }
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard this ${state.title.lowercase()}?",
            text = "It stops now and is not saved. Nothing counts toward today.",
            confirmLabel = "Discard session",
            destructive = true,
            onConfirm = { confirmDiscard = false; ended = false; onDiscard() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

/** "Strap on" with a green dot, or an amber "Reconnecting" chip while the strap is lost; tapping it retries the scan. */
@Composable
private fun StrapPill(lost: Boolean, onRetry: () -> Unit) {
    val c = ElioTheme.colors
    val bg = if (lost) c.caffeine.tint else c.card
    val ink = if (lost) c.caffeine.ink else c.text1
    Box(
        Modifier.heightIn(min = 48.dp).then(if (lost) Modifier.clickable(role = Role.Button, onClick = onRetry) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (lost) c.caffeine.fill else if (c.isDark) c.okInk else c.tableTennis.fill))
            Text(if (lost) "Reconnecting" else "Strap on", style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1)
        }
    }
}

/** Hero card: activity tint while running, neutral tint while paused, with the pause glyph beside "Paused". */
@Composable
private fun LiveHeroCard(hero: HeroText, guidance: String, activity: Activity) {
    val c = ElioTheme.colors
    val ac = c.activity(activity)
    val eyebrow = when {
        hero.caution -> c.caffeine.ink
        hero.paused -> c.text2
        else -> ac.ink
    }
    val ink = if (hero.caution) c.caffeine.ink else c.text1
    HeroCard(tint = if (hero.paused) c.sunk else ac.tint, modifier = Modifier.testTag("liveHero")) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hero.paused) PauseGlyph(eyebrow)
                Text(hero.label, style = EbType.eyebrow, color = eyebrow)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hero.number, style = EbType.numeralLive, color = ink)
                if (hero.unit.isNotEmpty()) Text(hero.unit, style = EbType.cardFigure.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp), color = c.text2, modifier = Modifier.padding(bottom = 10.dp))
            }
            Text(guidance, style = EbType.guidance, color = c.text1, modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

/** Two rounded vertical bars, the pause mark beside "Paused". */
@Composable
private fun PauseGlyph(color: Color) {
    Canvas(Modifier.size(12.dp)) {
        val corner = CornerRadius(1.dp.toPx())
        val w = 3.dp.toPx()
        val h = 10.dp.toPx()
        drawRoundRect(color, Offset(2.dp.toPx(), 1.dp.toPx()), Size(w, h), corner)
        drawRoundRect(color, Offset(7.dp.toPx(), 1.dp.toPx()), Size(w, h), corner)
    }
}

/** Points card with the caption "N left · ease off at E". */
@Composable
private fun LivePointsCard(state: LiveSessionState) {
    val c = ElioTheme.colors
    val activity = state.activity
    val a = c.activity(activity)
    val ramp = if (activity == Activity.TABLE_TENNIS && !c.isDark) ColorMath.ttLightRamp
    else ColorMath.zoneRamp(a.fill, a.ink, c.card, c.isDark)
    val lost = state.strapLost
    val plan = maxOf(1, state.planPts)
    val tilde = if (lost) "~" else ""
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.points), style = EbType.cardTitle, color = c.text1)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$tilde${state.spentPts}", style = EbType.cardFigure.copy(letterSpacing = 0.sp), color = c.text1)
                Text(" of $plan planned", style = EbType.bodyLarge.copy(fontSize = 15.sp), color = c.text2)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = maxWidth
            val easeX = w * (state.easeOffPts.toFloat() / plan).coerceIn(0f, 1f)
            Column {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(16.dp).clip(RoundedCornerShape(8.dp)).background(c.sunk)) {
                        Row(Modifier.fillMaxHeight()) {
                            if (state.ribbon.isEmpty()) {
                                val f = (state.spentPts.toFloat() / plan).coerceIn(0f, 1f)
                                if (f > 0f) Box(Modifier.fillMaxHeight().width(w * f).background(if (lost) c.text3 else a.fill))
                            } else {
                                var used = 0f
                                for (sl in state.ribbon) {
                                    val f = (sl.pts / plan).coerceAtMost(1f - used)
                                    if (f <= 0f) continue
                                    used += f
                                    val col = when {
                                        lost -> c.text3
                                        sl.zone in 1..5 -> ramp[sl.zone - 1]
                                        else -> lerp(c.sunk, c.text3, 0.25f)
                                    }
                                    Box(Modifier.fillMaxHeight().width(w * f).background(col))
                                }
                            }
                        }
                    }
                    Box(Modifier.offset(x = easeX - 1.dp).width(2.dp).height(24.dp).clip(RoundedCornerShape(1.dp)).background(c.text1))
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().heightIn(min = 14.dp)) {
                    Text("Ease off · ${state.easeOffPts}", style = EbType.chartLabel, color = c.text1, maxLines = 1, softWrap = false,
                        modifier = Modifier.centredAt(with(LocalDensity.current) { easeX.toPx() }))
                }
            }
        }
        Text(pointsCaption(state), style = EbType.headerDetail, color = c.text2)
    }
}

private fun pointsCaption(s: LiveSessionState): String {
    val plan = s.planPts
    val left = maxOf(0, plan - s.spentPts)
    val over = s.spentPts - plan
    val tilde = if (s.strapLost) "~" else ""
    return when {
        over > 0 -> "$over over the plan. Tomorrow starts below usual."
        s.spentPts >= s.easeOffPts -> "Past the ease-off line. $left left before the plan runs out."
        else -> "$tilde${maxOf(0, s.easeOffPts - s.spentPts)} left · ease off at ${s.easeOffPts}"
    }
}

/** Places its child centred on x, whatever its width, without changing the parent's width. */
private fun Modifier.centredAt(x: Float): Modifier = layout { m, cs ->
    val p = m.measure(cs.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
    layout(0, p.height) { p.place(x.toInt() - p.width / 2, 0) }
}

/** The overflow button: three dots in a 48 dp target, opening the discard confirm. */
@Composable
private fun MoreButton(onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(
        Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "More: discard session" },
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) { Box(Modifier.size(4.dp).clip(CircleShape).background(c.text1)) }
        }
    }
}

/** Pause in amber while the screen says to ease off. */
@Composable
private fun CautionPill(label: String, onClick: () -> Unit, modifier: Modifier) {
    val a = ElioTheme.colors.caffeine
    Row(
        modifier.heightIn(min = 60.dp).clip(RoundedCornerShape(50)).background(a.fill)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = EbType.buttonLarge, color = a.pillInk)
    }
}

@Preview(showBackground = true) @Composable private fun LiveLight() = ElioTheme(false) {
    LiveSessionScreen(LiveDesign.story, {}, {}, {}, {}, {}, startedLabel = "Started 20:00")
}

@Preview(showBackground = true) @Composable private fun LiveDark() = ElioTheme(true) {
    LiveSessionScreen(LiveDesign.pastLine, {}, {}, {}, {}, {}, startedLabel = "Started 20:00")
}
