package com.routinemed.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ── Lumina Clarity colour schemes ─────────────────────────────────────────
// DESIGN.md: "DON'T use pure black (#000000) for text — use on_surface (#1b1b1b) on
// surface (#f9f9f9). Pure black causes halation for elderly users."
private val OnSurfaceLight = Color(0xFF1B1B1B)

private val LightColorScheme = lightColorScheme(
    primary              = LuminaNavy,
    onPrimary            = Color.White,
    primaryContainer     = LuminaNavyLight,
    onPrimaryContainer   = LuminaNavy,
    secondary            = LuminaYellow,
    onSecondary          = LuminaNavy,
    secondaryContainer   = LuminaYellowLight,
    onSecondaryContainer = LuminaNavy,
    error                = StatusMissed,
    onError              = Color.White,
    background           = BackgroundGrey,
    onBackground         = OnSurfaceLight,
    surface              = SurfaceWhite,
    onSurface            = OnSurfaceLight,   // near-black, not pure black
    onSurfaceVariant     = TextSecondary,
    outline              = DividerColor
)

private val DarkColorScheme = darkColorScheme(
    primary          = LuminaNavy,
    onPrimary        = TextOnNavy,
    primaryContainer = LuminaNavyMedium,
    onPrimaryContainer = TextOnNavy,
    secondary        = LuminaYellow,
    onSecondary      = LuminaNavy,
    secondaryContainer = LuminaNavyMedium,
    onSecondaryContainer = LuminaYellow,
    error            = Color(0xFFFF6B6B),
    onError          = Color(0xFF690005),
    background       = BackgroundDark,
    onBackground     = TextOnNavy,
    surface          = CardDark,
    onSurface        = TextOnNavy,
    onSurfaceVariant = Color(0xFFB0BEC5),
    outline          = LuminaNavyMedium
)

// Provides text scale factor to the entire composition tree
val LocalTextScale = staticCompositionLocalOf { 1.0f }

@Composable
fun RoutineMedTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    textScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalTextScale provides textScale) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = buildTypography(textScale),
            content     = content
        )
    }
}
