package io.github.srejitk.elio.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R

/** Google Sans Flex variable font, one Font entry per weight used. */
@OptIn(ExperimentalTextApi::class)
val ElioFont = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(
            R.font.google_sans_flex,
            weight = FontWeight(w),
            variationSettings = FontVariation.Settings(FontVariation.weight(w)),
        )
    },
)

object EbType {
    private fun s(size: Int, line: Int, w: Int, track: Double = 0.0) = TextStyle(
        fontFamily = ElioFont, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(w),
        letterSpacing = track.em, fontFeatureSettings = "tnum",
    )

    /** Round-6 roles: tracking is in sp (px from the prototype, 1:1). */
    private fun r(size: Int, line: Int, w: Int, track: Float = 0f) = TextStyle(
        fontFamily = ElioFont, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(w),
        letterSpacing = track.sp, fontFeatureSettings = "tnum",
    )

    val numeralHero = s(56, 52, 600, -0.035)
    val title = s(28, 32, 600, -0.02)
    val rowTitle = s(17, 22, 500, -0.01)
    val caption = s(14, 18, 500)
    val label = s(12, 16, 500)

    val numeralLive = r(72, 76, 600, -2f)
    val numeralNight = r(64, 68, 600, -2f)
    val numeralResult = r(44, 46, 600, -1.2f)
    val figure = r(34, 38, 600, -0.8f)
    val heroLarge = r(30, 35, 600, -0.6f)
    val heroHeadline = r(28, 33, 600, -0.5f)
    val pageTitle = r(26, 32, 600, -0.4f)
    val cardFigure = r(22, 28, 600, -0.3f)
    val stepTitle = r(20, 26, 600)
    val guidance = r(17, 23, 500)
    val buttonLarge = r(17, 22, 600)
    val headerTitle = r(16, 20, 600)
    val button = r(16, 20, 600)
    val body = s(14, 20, 400)
    val bodyLarge = r(16, 22, 400)
    val cardTitle = r(15, 20, 600)
    val headerDetail = r(13, 18, 400)
    val eyebrow = r(13, 18, 600)
    val chip = r(13, 18, 600)

    /** Uppercase by use at the call site, not by style. */
    val caps = r(12, 16, 700, 0.5f)
    val axis = r(12, 16, 500)
    val chartLabel = r(11, 14, 600)
    val chartMicro = r(10, 12, 600)
}
