package com.routinemed.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ── Lumina Clarity design system ──────────────────────────────────────────
// Primary "Ink"       – deep navy
val LuminaNavy             = Color(0xFF001E40)
val LuminaNavyMedium       = Color(0xFF002D5E)
val LuminaNavyGradientEnd  = Color(0xFF003366)   // spec: gradient end on hero / header bands
val LuminaNavyLight        = Color(0xFFE8F0F9)

// ── Gradient brush — used on all navy header bands and hero cards ──────────
// DESIGN.md: "use a subtle linear gradient from primary (#001e40) to
// primary_container (#003366)" for main CTAs and Hero cards.
val NavyHeaderGradient = Brush.verticalGradient(
    colors = listOf(LuminaNavy, LuminaNavyGradientEnd)
)

// Secondary "Highlight" – golden yellow (CTA, active states, accents)
val LuminaYellow      = Color(0xFFFCD400)
val LuminaYellowLight = Color(0xFFFFFBE6)

// Surfaces
val SurfaceWhite      = Color(0xFFFFFFFF)
val BackgroundGrey    = Color(0xFFF9F9F9)   // off-white – avoids halation
val DividerColor      = Color(0xFFE8EDF2)

// Dark-mode surfaces (navy replaces white)
val BackgroundDark    = Color(0xFF00152E)
val CardDark          = Color(0xFF002D5E)

// Text
val TextPrimary       = LuminaNavy
val TextSecondary     = Color(0xFF4A5568)
val TextOnNavy        = Color(0xFFF9F9F9)
val TextOnYellow      = LuminaNavy

// Status
val StatusTaken       = Color(0xFF059669)
val StatusMissed      = Color(0xFFDC2626)
val StatusSnoozed     = LuminaYellow
val StatusPending     = Color(0xFF9CA3AF)

// Routine left-border accent colours
val BreakfastAccent   = Color(0xFFF59E0B)
val LunchAccent       = Color(0xFF10B981)
val DinnerAccent      = Color(0xFF3B82F6)
val BedtimeAccent     = Color(0xFF8B5CF6)
val CustomAccent      = Color(0xFFEC4899)

// Routine chip fills
val BreakfastColor    = Color(0xFFFEF3C7)
val LunchColor        = Color(0xFFD1FAE5)
val DinnerColor       = Color(0xFFDBEAFE)
val BedtimeColor      = Color(0xFFEDE9FE)
val CustomColor       = Color(0xFFFFE4E6)
