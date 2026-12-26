package io.github.srejitk.elio.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.srejitk.elio.engine.Activity

/**
 * Per-activity colours. fill = solid/spent/markers, tint = card or planned background, ink = text and icons on tint.
 * Extras are values the design uses in one place only.
 */
@Immutable
data class ActivityColors(
    val fill: Color,
    val tint: Color,
    val ink: Color,
    val heroText: Color = ink,
    val pillInk: Color = Color.White,
    val zoneLow: Color = tint,
    val zoneMid: Color = fill,
    val tintStrong: Color = tint,
    val line: Color = fill,
    val glyph: Color = Color.Black,
    val rule: Color = ink.copy(alpha = 0.15f),
)

@Immutable
data class SceneColors(
    val top: Color, val bottom: Color, val glow: Color, val glowEdge: Color,
    val ground: Color, val hairline: Color, val curveA: Float, val curveB: Float, val grain: Float,
)

@Immutable
data class StageColors(val light: Color, val deep: Color, val rem: Color, val awake: Color)

@Immutable
data class NightColors(
    val bg: Color, val bgSettled: Color, val card: Color, val divider: Color, val track: Color, val dotNext: Color,
    val textMuted: Color, val faint: Color, val text1: Color, val text2: Color, val accent: Color, val ink: Color,
    val tint: Color, val warnTint: Color, val warnInk: Color, val pillInk: Color, val glow: Color,
    val orbInner: Color, val orbMid: Color, val orbOuter: Color, val barBase: Color,
    val goodnightBg: Color, val goodnightMoon: Color, val goodnightTitle: Color, val goodnightLine: Color,
)

@Immutable
data class FocusColors(
    val bg: Color, val ring: Color, val ink: Color, val accent: Color, val accentInk: Color,
    val dayOff: Color, val dash: Color, val dashFilled: Color, val toast: Color,
)

@Immutable
data class SnackbarColors(val bg: Color, val ink: Color, val accent: Color, val shadow: Color)

@Immutable
class EbColors(
    val isDark: Boolean,
    val base: Color, val card: Color, val sunk: Color, val card2: Color, val ring: Color,
    val text1: Color, val text2: Color, val text2Strong: Color, val text3: Color,
    val disabled: Color, val stepOff: Color, val outline: Color, val reserve: Color,
    val dividerSoft: Color, val chipRing: Color, val grid: Color, val tick: Color, val hatch: Color,
    val holdRing: Color, val scrim: Color, val sheetScrim: Color,
    val pill: Color, val pillInk: Color, val forecastLine: Color,
    val warmBanner: Color, val warmBannerRing: Color, val okTint: Color, val okInk: Color, val onTargetTint: Color,
    val walk: ActivityColors, val run: ActivityColors, val tableTennis: ActivityColors,
    val meditation: ActivityColors, val strength: ActivityColors, val sleep: ActivityColors, val badminton: ActivityColors,
    val caffeine: ActivityColors,
    val sleepLight: Color, val sleepDeep: Color, val sleepTintDeep: Color,
    val sleepTrack: Color, val sleepShortValueInk: Color,
    /** Overview: a night a little under the need, and an ordinary cup (amber there means late). */
    val sleepUnder: Color, val coffeeCup: Color,
    val track: Color, val caffeineLine: Color, val caffeineMid: Color, val caffeineGlyph: Color,
    val dipFuture: Color, val dipBand: Color, val offTargetDot: Color,
    val zoneMid: Color, val pastVeil: Color, val divider: Color, val dividerStrong: Color,
    val outlineStrong: Color, val windowPip: Color, val forecastChipBorder: Color,
    val scene: SceneColors, val stages: StageColors, val reserveStrong: Color, val everyday: Color,
    val focus: FocusColors, val snackbar: SnackbarColors, val night: NightColors,
) {
    fun activity(a: Activity): ActivityColors = when (a) {
        // everyday activity is mostly walking about: it shares the walk colours, told apart by its icon
        Activity.WALK, Activity.EVERYDAY -> walk
        Activity.RUN -> run
        Activity.TABLE_TENNIS -> tableTennis
        Activity.BADMINTON -> badminton
        Activity.MEDITATION -> meditation
        Activity.STRENGTH, Activity.OTHER -> strength
    }

    companion object {
        // Night is always dark: Light and Dark share this palette.
        private val Night = NightColors(
            bg = Color(0xFF131217), bgSettled = Color(0xFF0C0B10), card = Color(0xFF1E1D25),
            divider = Color(0xFF2C2B35), track = Color(0xFF34333F), dotNext = Color(0xFF4A4858),
            textMuted = Color(0xFF8A8796), faint = Color(0xFF8A877F), text1 = Color(0xFFF3F0E9),
            text2 = Color(0xFFB4B1A8), accent = Color(0xFF8F8CD3), ink = Color(0xFFC4C2EE),
            tint = Color(0xFF25233F), warnTint = Color(0xFF352C1A), warnInk = Color(0xFFEBCB85),
            pillInk = Color(0xFF15131C), glow = Color(0x408F8CD3),
            orbInner = Color(0xFFA9A6E6), orbMid = Color(0xFF6F6BC0), orbOuter = Color(0xFF3B3878),
            barBase = Color(0xFF5B5890), goodnightBg = Color(0xFF0B0B0E), goodnightMoon = Color(0xFF5B5890),
            goodnightTitle = Color(0xFF9C99B8), goodnightLine = Color(0xFF6E6C80),
        )

        val Light = EbColors(
            isDark = false,
            base = Color(0xFFF6F4EE), card = Color(0xFFFFFFFF), sunk = Color(0xFFEEEEEA), card2 = Color(0xFFE6E8E5),
            ring = Color(0x0F1D241F),
            text1 = Color(0xFF1D241F), text2 = Color(0xFF566059), text2Strong = Color(0xFF3C4540), text3 = Color(0xFF8A938D),
            disabled = Color(0xFFE2E1DB), stepOff = Color(0xFFDAD9D3), outline = Color(0xFFCFD3CF),
            reserve = Color(0x401D241F),
            dividerSoft = Color(0x0F1D241F), chipRing = Color(0x1F1D241F), grid = Color(0x241D241F),
            tick = Color(0x331D241F), hatch = Color(0x381D241F), holdRing = Color(0x661D241F),
            scrim = Color(0xF0F6F4EE), sheetScrim = Color(0x7A0A0A08),
            pill = Color(0xFF1D241F), pillInk = Color(0xFFFFFFFF), forecastLine = Color(0x991D241F),
            warmBanner = Color(0xFFFFF8E8), warmBannerRing = Color(0xFFEBCB85),
            okTint = Color(0xFFDFF0E0), okInk = Color(0xFF1F6B3C), onTargetTint = Color(0xFFE4F3E8),
            walk = ActivityColors(Color(0xFFE5735F), Color(0xFFFBE3DD), Color(0xFFA63D2C)),
            run = ActivityColors(
                Color(0xFFC2407A), Color(0xFFF8E0EB), Color(0xFF8E2457),
                heroText = Color(0xFF5C2A42), zoneLow = Color(0xFFFFFFFF), zoneMid = Color(0xFFDE8DB2),
            ),
            tableTennis = ActivityColors(Color(0xFF3FA564), Color(0xFFDFF0E0), Color(0xFF1F6B3C), pillInk = Color(0xFF08210F)),
            badminton = ActivityColors(Color(0xFF2E7C95), Color(0xFFDDEDF2), Color(0xFF1D5566)),
            meditation = ActivityColors(
                Color(0xFF1E9AA5), Color(0xFFDDEFF0), Color(0xFF11646C), heroText = Color(0xFF2E4F52),
            ),
            strength = ActivityColors(Color(0xFF8A938D), Color(0xFFE6E8E5), Color(0xFF4A524D)),
            sleep = ActivityColors(Color(0xFF3D3A78), Color(0xFFEFEEF8), Color(0xFF3D3A78)),
            caffeine = ActivityColors(
                Color(0xFFE3A21A), Color(0xFFFBEFD0), Color(0xFF8A5A00), pillInk = Color(0xFF2B1C00),
                line = Color(0xFFB87A00), glyph = Color(0xFF2B1C00),
            ),
            sleepLight = Color(0xFFB9B7E0), sleepDeep = Color(0xFF3D3A78), sleepTintDeep = Color(0xFFEFEEF8),
            sleepTrack = Color(0xFFE6E5EF), sleepShortValueInk = Color(0xFF3D3A78),
            sleepUnder = Color(0xFF9C99D2), coffeeCup = Color(0xFF6B4A12),
            track = Color(0xFFEEEEEA), caffeineLine = Color(0xFFB87A00), caffeineMid = Color(0xFFF3D58E),
            caffeineGlyph = Color(0xFF2B1C00),
            dipFuture = Color(0xFFEBCB85), dipBand = Color(0xFFFBEFD0), offTargetDot = Color(0xFFB87A00),
            zoneMid = Color(0xFFD2D6D3),
            pastVeil = Color(0x99FFFFFF), divider = Color(0x141D241F), dividerStrong = Color(0x261D241F),
            outlineStrong = Color(0x661D241F), windowPip = Color(0x471D241F), forecastChipBorder = Color(0x731D241F),
            scene = SceneColors(
                Color(0xFFE6E8E5), Color(0xFFF6F4EE), Color(0xF7FFFFFF), Color(0x00FFFFFF),
                Color(0x0B1D241F), Color(0x241D241F), 0.30f, 0.05f, 0.05f,
            ),
            stages = StageColors(Color(0xFFB9B7E0), Color(0xFF3D3A78), Color(0xFF7C79C9), Color(0xFFE9A08F)),
            reserveStrong = Color(0x611D241F), everyday = Color(0xFFB8BDB9),
            focus = FocusColors(
                bg = Color(0xFF1D241F), ring = Color.Transparent, ink = Color(0xFFF6F4EE), accent = Color(0xFF9AD3AA),
                accentInk = Color(0xFF0E2A17), dayOff = Color(0xFF8A877F), dash = Color(0x0FFFFFFF),
                dashFilled = Color(0x38FFFFFF), toast = Color(0x249AD3AA),
            ),
            snackbar = SnackbarColors(Color(0xFF1D241F), Color(0xFFFFFFFF), Color(0xFF9AD3AA), Color(0x331D241F)),
            night = Night,
        )

        val Dark = EbColors(
            isDark = true,
            base = Color(0xFF17140F), card = Color(0xFF201F1B), sunk = Color(0xFF2B2A25), card2 = Color(0xFF34332D),
            ring = Color(0x14F3F0E9),
            text1 = Color(0xFFF2F0E9), text2 = Color(0xFFB4B1A8), text2Strong = Color(0xFFD6D3CA), text3 = Color(0xFF7E7B73),
            disabled = Color(0xFF33312C), stepOff = Color(0xFF3A3833), outline = Color(0xFF45433D),
            reserve = Color(0x40F2F0E9),
            dividerSoft = Color(0x0FF2F0E9), chipRing = Color(0x1FF2F0E9), grid = Color(0x1AF2F0E9),
            tick = Color(0x33F2F0E9), hatch = Color(0x29F2F0E9), holdRing = Color(0x59F2F0E9),
            scrim = Color(0xF014120F), sheetScrim = Color(0x7A0A0A08),
            pill = Color(0xFFF2F0E9), pillInk = Color(0xFF1D241F), forecastLine = Color(0xFFA8A59C),
            warmBanner = Color(0xFF2A2416), warmBannerRing = Color(0xFF5A4A22),
            okTint = Color(0xFF1C3324), okInk = Color(0xFF8FD4A6), onTargetTint = Color(0xFF1B261E),
            walk = ActivityColors(
                Color(0xFFE5735F), Color(0xFF3D201B), Color(0xFFF2A596), pillInk = Color(0xFF2A0E08),
            ),
            run = ActivityColors(
                Color(0xFFD65A92), Color(0xFF3A1C2A), Color(0xFFF2A8C9),
                heroText = Color(0xFFEAB8CE), pillInk = Color(0xFF2E0A1B),
                zoneLow = Color(0xFF4A2236), zoneMid = Color(0xFF7A3558), tintStrong = Color(0xFF4A2236),
            ),
            tableTennis = ActivityColors(
                Color(0xFF3FA564), Color(0xFF1C3324), Color(0xFF8FD4A6), pillInk = Color(0xFF08210F),
            ),
            badminton = ActivityColors(Color(0xFF3D97B3), Color(0xFF15303A), Color(0xFF9CD3E4), pillInk = Color(0xFF06222B)),
            meditation = ActivityColors(
                Color(0xFF5CBFC8), Color(0xFF143236), Color(0xFF7FD0D8), pillInk = Color(0xFF0E2B2E),
            ),
            strength = ActivityColors(
                Color(0xFF7E7B73), Color(0xFF2B2D2A), Color(0xFFC9CEC9),
                heroText = Color(0xFFC9CEC9), pillInk = Color(0xFF151411),
            ),
            sleep = ActivityColors(Color(0xFF8F8CD3), Color(0xFF25233F), Color(0xFFC4C2EE), pillInk = Color(0xFF15131C)),
            caffeine = ActivityColors(
                Color(0xFFE3A21A), Color(0xFF3A2F14), Color(0xFFEBCB85), pillInk = Color(0xFF2B1C00),
                line = Color(0xFFE3A21A), glyph = Color(0xFF2B1C00),
            ),
            sleepLight = Color(0xFF5E5BA0), sleepDeep = Color(0xFF6A67B8), sleepTintDeep = Color(0xFF1E1D33),
            sleepTrack = Color(0xFF2C2B38), sleepShortValueInk = Color(0xFFE4E2F5),
            sleepUnder = Color(0xFF6A67B8), coffeeCup = Color(0xFFA98B52),
            track = Color(0xFF2B2A25), caffeineLine = Color(0xFFE3A21A), caffeineMid = Color(0xFF6E5420),
            caffeineGlyph = Color(0xFF2B1C00),
            dipFuture = Color(0xFF6E5420), dipBand = Color(0xFF2E2614), offTargetDot = Color(0xFFEBCB85),
            zoneMid = Color(0xFF44463F), pastVeil = Color(0x9917140F) /* unverified */,
            divider = Color(0x14F2F0E9), dividerStrong = Color(0x2EF3F0E9),
            outlineStrong = Color(0x73F3F0E9), windowPip = Color(0x47F3F0E9), forecastChipBorder = Color(0x73F3F0E9),
            scene = SceneColors(
                Color(0xFF27241E), Color(0xFF151411), Color(0x16F3F0E9), Color(0x00F3F0E9),
                Color(0x0AF3F0E9), Color(0x29F3F0E9), 0.22f, 0.02f, 0.07f,
            ),
            stages = StageColors(Color(0xFF5E5BA0), Color(0xFFC4C2EE), Color(0xFF7C79C9), Color(0xFFE9A08F)),
            reserveStrong = Color(0x85F3F0E9), everyday = Color(0xFF6E6B64),
            focus = FocusColors(
                bg = Color(0xFF1B2E22), ring = Color(0x299AD3AA), ink = Color(0xFFF6F4EE), accent = Color(0xFF9AD3AA),
                accentInk = Color(0xFF0E2A17), dayOff = Color(0xFF8A877F), dash = Color(0x0FFFFFFF),
                dashFilled = Color(0x38FFFFFF), toast = Color(0x249AD3AA),
            ),
            snackbar = SnackbarColors(Color(0xFFF2F0E9), Color(0xFF1D241F), Color(0xFF1F6B3C), Color(0x80000000)),
            night = Night,
        )
    }
}

val LocalEbColors = staticCompositionLocalOf { EbColors.Light }

/** First run zone preview: dark counterparts of the light green ramp (ColorMath.ttLightRamp) and the light-mode ink on its first three zones. */
object FirstRunColors {
    val zoneRampDark: List<Color> = listOf(
        Color(0xFF294731), Color(0xFF306240), Color(0xFF378251), Color(0xFF3FA564), Color(0xFF8FD4A6),
    )
    val zoneInkLight: Color = Color(0xFF1F3B28)
}

/**
 * Home-screen widget colours that sit on a family tint rather than the app's card, so they have no EbColors twin. Each is a
 * light and a dark value, picked against the board.
 */
object WidgetInk {
    /** The reason line under a widget's title. */
    val whyLight = Color(0xFF3C4540)
    val whyDark = Color(0xFFD6D3CA)

    /** The empty part of the points bar, and a night with no record. */
    val trackLight = Color(0xB3FFFFFF)
    val trackDark = Color(0x52000000)

    /** The quiet "Log coffee" pill once last call has passed. */
    val quietLight = Color(0xB3FFFFFF)
    val quietDark = Color(0x14FFFFFF)

    /** The sleep-need hairline across the Tonight bars. */
    val needLight = Color(0x733D3A78)
    val needDark = Color(0x8CC4C2EE)
}
