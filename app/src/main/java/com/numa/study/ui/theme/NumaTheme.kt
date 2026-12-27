package com.numa.study.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NumaRed = Color(0xFFD9252A)
val NumaRedDeep = Color(0xFFB81720)
val NumaRedSoft = Color(0xFFFFE8E6)
val NumaInk = Color(0xFF201D1B)
val NumaMuted = Color(0xFF77716D)
val NumaPaper = Color(0xFFF7F5F2)
val NumaSurface = Color(0xFFFFFDFC)
val NumaLine = Color(0xFFEAE5E1)
val NumaSage = Color(0xFFE5EEE7)
val NumaSageText = Color(0xFF315A42)

private val NumaColors = lightColorScheme(
    primary = NumaRed,
    onPrimary = Color.White,
    primaryContainer = NumaRedSoft,
    onPrimaryContainer = NumaRedDeep,
    secondary = Color(0xFF6A625E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEE8E4),
    onSecondaryContainer = NumaInk,
    background = NumaPaper,
    onBackground = NumaInk,
    surface = NumaSurface,
    onSurface = NumaInk,
    surfaceVariant = Color(0xFFF0EDE9),
    onSurfaceVariant = NumaMuted,
    outline = Color(0xFFC9C3BE),
    outlineVariant = NumaLine,
)

private val NumaTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 36.sp,
        lineHeight = 44.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-1).sp,
    ),
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
    ),
)

private val NumaShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun NumaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NumaColors,
        typography = NumaTypography,
        shapes = NumaShapes,
        content = content,
    )
}

