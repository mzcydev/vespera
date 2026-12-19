package com.vespera.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val VesperaColors = darkColorScheme(
    primary = Color(0xFFD3B6FF),
    onPrimary = Color(0xFF2A1847),
    primaryContainer = Color(0xFF4A3274),
    onPrimaryContainer = Color(0xFFF0E4FF),
    secondary = Color(0xFFB9A7E8),
    onSecondary = Color(0xFF221833),
    secondaryContainer = Color(0xFF2E2440),
    onSecondaryContainer = Color(0xFFE9DFFF),
    tertiary = Color(0xFF8FE3C0),
    onTertiary = Color(0xFF0E2B20),
    background = Color(0xFF0F0D14),
    onBackground = Color(0xFFECE4F4),
    surface = Color(0xFF191521),
    onSurface = Color(0xFFECE4F4),
    surfaceVariant = Color(0xFF262036),
    onSurfaceVariant = Color(0xFFC9BDD9),
    surfaceContainerLowest = Color(0xFF0B0910),
    surfaceContainerLow = Color(0xFF14111B),
    surfaceContainer = Color(0xFF191622),
    surfaceContainerHigh = Color(0xFF221E2D),
    surfaceContainerHighest = Color(0xFF2B2638),
    outline = Color(0xFF4A4160),
    outlineVariant = Color(0xFF332C44),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val VesperaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val VesperaType = Typography(
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

@Composable
fun VesperaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VesperaColors,
        shapes = VesperaShapes,
        typography = VesperaType,
        content = content,
    )
}
