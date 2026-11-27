package com.gentlefit.jigsaw.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Sage = Color(0xFF4F6F52)
val SageDark = Color(0xFF2F4532)
val Cream = Color(0xFFF6F1E7)
val Terracotta = Color(0xFFB4593A)
val Ink = Color(0xFF1E211D)

private val Light = lightColorScheme(
    primary = Sage,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E5D2),
    onPrimaryContainer = SageDark,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF7D9CC),
    onSecondaryContainer = Color(0xFF4A1E0E),
    background = Cream,
    onBackground = Ink,
    surface = Color(0xFFFFFCF6),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE6E1D6),
    onSurfaceVariant = Color(0xFF3F443D),
    outline = Color(0xFF6E736B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9CCA6),
    onPrimary = Color(0xFF15301A),
    primaryContainer = Color(0xFF34503A),
    onPrimaryContainer = Color(0xFFD5E5D2),
    secondary = Color(0xFFF0B49B),
    onSecondary = Color(0xFF4A1E0E),
    background = Color(0xFF141613),
    onBackground = Color(0xFFE8E6DF),
    surface = Color(0xFF1C1F1B),
    onSurface = Color(0xFFE8E6DF),
    surfaceVariant = Color(0xFF2C302A),
    onSurfaceVariant = Color(0xFFCFD3CA),
    outline = Color(0xFF9AA095),
)

/** Slightly larger than Material defaults; everything is in sp so system font scaling applies. */
private val Readable = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
)

@Composable
fun GentleFitTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Readable, content = content)
}
