package org.vyavahaar.app.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Warm editorial senior-friendly typography scale:
// - Serif display/headline styles for editorial warmth and cultural familiarity
// - Clean sans-serif body/label styles with generous line-heights for English & Devanagari matras
// - Zero letter-spacing to keep Devanagari conjuncts (संयुक्त अक्षर) crisp and connected
fun createSeniorTypography(fontScaleMultiplier: Float = 1.0f): Typography {
    val m = fontScaleMultiplier.coerceIn(1.0f, 1.5f)
    return Typography(
        headlineLarge = TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = (28 * m).sp,
            lineHeight = (36 * m).sp,
            letterSpacing = 0.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = (22 * m).sp,
            lineHeight = (30 * m).sp,
            letterSpacing = 0.sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
            fontSize = (20 * m).sp,
            lineHeight = (28 * m).sp,
            letterSpacing = 0.sp
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.SemiBold,
            fontSize = (17 * m).sp,
            lineHeight = (25 * m).sp,
            letterSpacing = 0.sp
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Medium,
            fontSize = (15 * m).sp,
            lineHeight = (22 * m).sp,
            letterSpacing = 0.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Normal,
            fontSize = (17 * m).sp,
            lineHeight = (25 * m).sp,
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Normal,
            fontSize = (15 * m).sp,
            lineHeight = (22 * m).sp,
            letterSpacing = 0.sp
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Normal,
            fontSize = (14 * m).sp,
            lineHeight = (20 * m).sp,
            letterSpacing = 0.sp
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15 * m).sp,
            lineHeight = (21 * m).sp,
            letterSpacing = 0.sp
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Medium,
            fontSize = (13 * m).sp,
            lineHeight = (18 * m).sp,
            letterSpacing = 0.sp
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Medium,
            fontSize = (12 * m).sp,
            lineHeight = (16 * m).sp,
            letterSpacing = 0.sp
        )
    )
}
