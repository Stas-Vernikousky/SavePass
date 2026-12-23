package com.example.savepass.ui.theme

import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// Brand palette from the design concept: emerald accent on neutral surfaces,
// near-white canvas in light mode, dark blue-graphite canvas in dark mode.
// ---------------------------------------------------------------------------

// Accent
val EmeraldPrimary = Color(0xFF00A87E) // light theme accent
val EmeraldBright = Color(0xFF00C48C) // dark theme accent
val EmeraldContainerLight = Color(0xFFD2F3E9)
val EmeraldContainerDark = Color(0xFF0E4A3B)

// Light surfaces & text
val CanvasLight = Color(0xFFF6F8FA)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEFF2F4)
val OutlineLight = Color(0xFFDFE5E9)
val InkLight = Color(0xFF161B22)
val InkMutedLight = Color(0xFF6E7780)

// Dark surfaces & text
val CanvasDark = Color(0xFF101418)
val SurfaceDark = Color(0xFF1A2027)
val SurfaceVariantDark = Color(0xFF232B33)
val OutlineDark = Color(0xFF303943)
val InkDark = Color(0xFFE8ECEF)
val InkMutedDark = Color(0xFF93A0AB)

// Password strength semantics (bar colors)
val StrengthWeak = Color(0xFFE5484D)
val StrengthFair = Color(0xFFE6A700)
val StrengthGood = Color(0xFF9BB30B)
val StrengthStrong = EmeraldPrimary

/** Deterministic avatar colors for record tiles. */
val AvatarPalette = listOf(
    Color(0xFF00A87E),
    Color(0xFF2D5D7C),
    Color(0xFF7C3866),
    Color(0xFF8A5A0B),
    Color(0xFF5B4B8A),
    Color(0xFF9A3B3B),
    Color(0xFF2F6D5F),
    Color(0xFF386641),
)
