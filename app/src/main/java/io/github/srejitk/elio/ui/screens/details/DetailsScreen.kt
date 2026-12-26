package io.github.srejitk.elio.ui.screens.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.ui.components.ChipRow
import io.github.srejitk.elio.ui.components.ElioHeader
import io.github.srejitk.elio.ui.components.HeaderLead
import io.github.srejitk.elio.ui.state.DetailHeroUi
import io.github.srejitk.elio.ui.state.DetailMetric
import io.github.srejitk.elio.ui.theme.ActivityColors
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import kotlinx.coroutines.launch

internal enum class DetailFamily { SLEEP, TEAL, AMBER }

internal fun detailFamily(m: DetailMetric): DetailFamily = when (m) {
    DetailMetric.SLEEP, DetailMetric.STAGES, DetailMetric.REGULARITY -> DetailFamily.SLEEP
    DetailMetric.HRV, DetailMetric.VO2 -> DetailFamily.TEAL
    DetailMetric.ENERGY -> DetailFamily.AMBER
}

/** The family's tint (hero) and ink (chosen chip, hero text): sleep, teal (the recovery colours) or amber (caffeine). */
@Composable
internal fun detailPalette(m: DetailMetric): ActivityColors {
    val c = ElioTheme.colors
    return when (detailFamily(m)) {
        DetailFamily.SLEEP -> c.sleep
        DetailFamily.TEAL -> c.meditation
        DetailFamily.AMBER -> c.caffeine
    }
}

/**
 * The six Details as one layout: header with back, a chip row, and a pager over the metrics in chip order holding each
 * metric's hero above its [body] (no navigation, no wrap). Tapping a chip animates the pager; a swipe selects the chip
 * and the chip row keeps it in view; each page opens at its top; the header title follows the page.
 */
@Composable
fun DetailsScreen(
    initial: DetailMetric,
    available: List<DetailMetric>,
    title: (DetailMetric) -> String,
    span: (DetailMetric) -> String,
    hero: (DetailMetric) -> DetailHeroUi?,
    onBack: () -> Unit,
    body: @Composable (DetailMetric) -> Unit,
) {
    val c = ElioTheme.colors
    val off = LocalAnimationsOff.current
    val chips = available.ifEmpty { listOf(initial) }
    val pager = rememberPagerState(initialPage = chips.indexOf(initial).coerceAtLeast(0)) { chips.size }
    val scope = rememberCoroutineScope()
    val current = chips.getOrElse(pager.currentPage) { initial }
    Column(Modifier.fillMaxSize().background(c.base).safeDrawingPadding()) {
        ElioHeader(title(current), HeaderLead.BACK, onBack, detail = span(current), leadLabel = "Back")
        ChipRow(chips.map { it.label }, pager.currentPage, { i ->
            scope.launch { if (off) pager.scrollToPage(i) else pager.animateScrollToPage(i) }
        }, Modifier.fillMaxWidth(), accent = detailPalette(current).ink)
        HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f).semantics { testTag = "details-pager" }, key = { chips[it] }) { page ->
            val m = chips[page]
            val scroll = rememberScrollState()
            LaunchedEffect(pager.settledPage) { if (pager.settledPage == page) scroll.scrollTo(0) }
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                hero(m)?.let { DetailHero(it, m) }
                body(m)
            }
        }
    }
}

/** The hero card: family tint, eyebrow with the key value and unit on the right, two title lines, and the baseline strip when [DetailHeroUi.learning] is set. */
@Composable
fun DetailHero(hero: DetailHeroUi, metric: DetailMetric) {
    val p = detailPalette(metric)
    Column(
        Modifier.fillMaxWidth().semantics { testTag = "detail-hero" }.clip(RoundedCornerShape(28.dp)).background(p.tint)
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(hero.eyebrow, style = EbType.eyebrow, color = p.ink, modifier = Modifier.weight(1f))
            Text(buildAnnotatedString {
                withStyle(SpanStyle(fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)) { append(hero.key) }
                hero.unit?.let { append(" "); append(it) }
            }, style = EbType.headerDetail, color = p.ink)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(hero.title1, style = EbType.heroHeadline.copy(fontSize = 27.sp, lineHeight = 32.sp), color = p.ink)
            Text(hero.title2, style = EbType.heroHeadline.copy(fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = 0.sp), color = p.ink)
        }
        hero.learning?.let { LearningStrip(it, p.ink) }
    }
}

private const val LEARN_SEGMENTS = 14

/** [text]'s first line is the note ("Learning your baseline · night 4 of 14"); the strip fills the night it names. Later lines go under it. */
@Composable
private fun LearningStrip(text: String, ink: Color) {
    val lines = text.lines()
    val night = Regex("night (\\d+) of").find(lines.first())?.groupValues?.get(1)?.toIntOrNull() ?: 0
    Column(Modifier.fillMaxWidth().semantics { testTag = "detail-learning" }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(ink.copy(alpha = 0.15f)))
        Text(lines.first(), style = EbType.eyebrow, color = ink)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(LEARN_SEGMENTS) { i ->
                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i < night) ink else ink.copy(alpha = 0.1f)))
            }
        }
        lines.drop(1).filter { it.isNotBlank() }.forEach { Text(it, style = EbType.body, color = ink) }
    }
}
