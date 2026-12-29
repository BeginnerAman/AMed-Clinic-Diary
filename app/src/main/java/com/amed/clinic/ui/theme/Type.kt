package com.amed.clinic.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Uses system sans-serif to keep APK lean (~5-15 MB) while guaranteeing
 * crisp Rupee glyph rendering and native tabular-nums (`tnum`) support on Android 8-16.
 * Swap to bundled Inter static TTFs in res/font/ only if custom typeface is requested later.
 */
val AMedFontFamily = FontFamily.SansSerif

object AMedTextStyles {
    val HeroKpi = TextStyle(
        fontFamily = AMedFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        color = AMedColors.TextPrimary,
        fontFeatureSettings = "tnum"
    )

    val ScreenTitle = TextStyle(
        fontFamily = AMedFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = AMedColors.TextPrimary
    )

    val SectionTitle = TextStyle(
        fontFamily = AMedFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = AMedColors.TextPrimary
    )

    val CardTitle = TextStyle(
        fontFamily = AMedFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = AMedColors.TextPrimary
    )

    val Body = TextStyle(
        fontFamily = AMedFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = AMedColors.TextPrimary
    )

    val Label = TextStyle(
        fontFamily = AMedFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = AMedColors.TextPrimary
    )

    val Caption = TextStyle(
        fontFamily = AMedFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = AMedColors.TextMuted
    )

    val NumericAmount = TextStyle(
        fontFamily = AMedFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = AMedColors.TextPrimary,
        fontFeatureSettings = "tnum"
    )
}

val AMedTypography = Typography(
    headlineSmall = AMedTextStyles.HeroKpi,
    titleLarge = AMedTextStyles.ScreenTitle,
    titleMedium = AMedTextStyles.SectionTitle,
    titleSmall = AMedTextStyles.CardTitle,
    bodyMedium = AMedTextStyles.Body,
    labelMedium = AMedTextStyles.Label,
    labelSmall = AMedTextStyles.Caption
)
