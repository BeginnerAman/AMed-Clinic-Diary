package com.amed.clinic.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AMedLightColorScheme = lightColorScheme(
    primary = AMedColors.PrimaryTeal,
    onPrimary = Color.White,
    primaryContainer = AMedColors.PrimaryTealSoft,
    onPrimaryContainer = AMedColors.PrimaryTealDark,
    secondary = AMedColors.PrimaryTealDark,
    onSecondary = Color.White,
    background = AMedColors.Background,
    onBackground = AMedColors.TextPrimary,
    surface = AMedColors.SurfaceCard,
    onSurface = AMedColors.TextPrimary,
    surfaceVariant = AMedColors.Background,
    onSurfaceVariant = AMedColors.TextMuted,
    outline = AMedColors.Border,
    outlineVariant = AMedColors.DividerStrong,
    error = AMedColors.AlertRed,
    onError = Color.White,
    errorContainer = AMedColors.AlertRedSoft,
    onErrorContainer = AMedColors.AlertRed
)

/**
 * Light-only flat medical theme. Forced dark mode is intentionally disabled
 * so clinic daylight readability stays consistent across OEM devices.
 */
@Composable
fun AMedTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AMedLightColorScheme,
        typography = AMedTypography,
        shapes = AMedShapes,
        content = content
    )
}
