package io.github.srejitk.elio.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember

/** Always-dark palette for Wind-down and Meditation: EbColors.Dark with the night palette (tokens section 7) on top. */
internal fun nightEbColors(): EbColors {
    val d = EbColors.Dark
    val n = d.night
    return EbColors(
        isDark = true,
        base = n.bg, card = n.card, sunk = n.bgSettled, card2 = n.divider, ring = d.ring,
        text1 = n.text1, text2 = n.text2, text2Strong = n.text1, text3 = n.textMuted,
        disabled = n.track, stepOff = n.dotNext, outline = n.track, reserve = d.reserve,
        dividerSoft = n.divider, chipRing = d.chipRing, grid = d.grid, tick = d.tick, hatch = d.hatch,
        holdRing = d.holdRing, scrim = d.scrim, sheetScrim = d.sheetScrim,
        pill = n.ink, pillInk = n.pillInk, forecastLine = d.forecastLine,
        warmBanner = n.warnTint, warmBannerRing = d.warmBannerRing, okTint = d.okTint, okInk = d.okInk,
        onTargetTint = d.onTargetTint,
        walk = d.walk, run = d.run, tableTennis = d.tableTennis, meditation = d.meditation,
        strength = d.strength,
        sleep = ActivityColors(n.accent, n.tint, n.ink, pillInk = n.pillInk),
        badminton = d.badminton, caffeine = d.caffeine,
        sleepLight = n.barBase, sleepUnder = d.sleepUnder, sleepDeep = n.accent, sleepTintDeep = n.tint,
        sleepTrack = n.track, sleepShortValueInk = n.ink,
        track = n.track, caffeineLine = d.caffeineLine, caffeineMid = d.caffeineMid, caffeineGlyph = d.caffeineGlyph, coffeeCup = d.coffeeCup,
        dipFuture = d.dipFuture, dipBand = d.dipBand, offTargetDot = d.offTargetDot,
        zoneMid = d.zoneMid, pastVeil = d.pastVeil, divider = n.divider, dividerStrong = d.dividerStrong,
        outlineStrong = d.outlineStrong, windowPip = d.windowPip, forecastChipBorder = d.forecastChipBorder,
        scene = d.scene, stages = d.stages, reserveStrong = d.reserveStrong, everyday = d.everyday,
        focus = d.focus, snackbar = d.snackbar, night = n,
    )
}

@Composable
fun NightTheme(content: @Composable () -> Unit) {
    val colors = remember { nightEbColors() }
    CompositionLocalProvider(LocalEbColors provides colors, content = content)
}
