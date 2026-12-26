package io.github.srejitk.elio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

object ElioTheme {
    val colors: EbColors
        @Composable get() = LocalEbColors.current
}

@Composable
fun ElioTheme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) EbColors.Dark else EbColors.Light
    val scheme = if (dark) {
        darkColorScheme(
            background = c.base, surface = c.card, onSurface = c.text1, onSurfaceVariant = c.text2,
            outlineVariant = c.ring, outline = c.reserve, primary = c.pill, onPrimary = c.pillInk,
            onBackground = c.text1,
        )
    } else {
        lightColorScheme(
            background = c.base, surface = c.card, onSurface = c.text1, onSurfaceVariant = c.text2,
            outlineVariant = c.ring, outline = c.reserve, primary = c.pill, onPrimary = c.pillInk,
            onBackground = c.text1,
        )
    }
    val typography = Typography(
        displayLarge = EbType.numeralHero, headlineMedium = EbType.title, titleMedium = EbType.rowTitle,
        bodyMedium = EbType.body, bodyLarge = EbType.body, labelLarge = EbType.caption,
        bodySmall = EbType.caption, labelSmall = EbType.label, labelMedium = EbType.label,
    )
    CompositionLocalProvider(LocalEbColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
