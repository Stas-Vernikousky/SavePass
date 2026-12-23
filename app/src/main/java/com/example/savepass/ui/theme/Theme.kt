package com.example.savepass.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.example.savepass.data.settings.ThemeMode

// Fixed brand schemes from the design concept. Dynamic (wallpaper-based)
// color is intentionally DISABLED so the emerald accent and the light/dark
// canvases always match the mockups on every device.
private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF00392A),
    background = CanvasLight,
    onBackground = InkLight,
    surface = SurfaceLight,
    onSurface = InkLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkMutedLight,
    outline = OutlineLight,
    outlineVariant = androidx.compose.ui.graphics.Color(0xFFE8ECEF),
)

private val DarkColors = darkColorScheme(
    primary = EmeraldBright,
    onPrimary = androidx.compose.ui.graphics.Color(0xFF003827),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFB8F1DE),
    background = CanvasDark,
    onBackground = InkDark,
    surface = SurfaceDark,
    onSurface = InkDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkMutedDark,
    outline = OutlineDark,
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF2A323B),
)

/** Material 3 theme with the concept's fixed light/dark palettes. */
@Composable
fun SavePassTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content,
    )
}
