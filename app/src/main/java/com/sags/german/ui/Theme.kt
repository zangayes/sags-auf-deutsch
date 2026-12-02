package com.sags.german.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Extra colours that Material's scheme has no slot for. */
@Immutable
data class Accents(
    val flame: Color,
    val good: Color,
    val almost: Color,
    val bad: Color,
    val ice: Color,
)

private val LightAccents = Accents(
    flame = Color(0xFFD2622A),
    good = Color(0xFF3E8A57),
    almost = Color(0xFFB07F00),
    bad = Color(0xFFB4483B),
    ice = Color(0xFF3F8FB5),
)

private val DarkAccents = Accents(
    flame = Color(0xFFEE8A4E),
    good = Color(0xFF74B98B),
    almost = Color(0xFFE0B23A),
    bad = Color(0xFFE07D6F),
    ice = Color(0xFF7DC0DE),
)

val LocalAccents = staticCompositionLocalOf { LightAccents }

private val Light = lightColorScheme(
    primary = Color(0xFFA87A00),
    onPrimary = Color(0xFFFFFDF8),
    secondary = Color(0xFFB4483B),
    onSecondary = Color.White,
    background = Color(0xFFF7F3EA),
    onBackground = Color(0xFF23201A),
    surface = Color(0xFFFFFDF8),
    onSurface = Color(0xFF23201A),
    surfaceVariant = Color(0xFFEFE8DA),
    onSurfaceVariant = Color(0xFF6B6457),
    outline = Color(0xFFD8CFBE),
    outlineVariant = Color(0xFFE6DFD0),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE0B23A),
    onPrimary = Color(0xFF1E1A12),
    secondary = Color(0xFFE07D6F),
    onSecondary = Color(0xFF1E1A12),
    background = Color(0xFF191713),
    onBackground = Color(0xFFECE5D6),
    surface = Color(0xFF211E19),
    onSurface = Color(0xFFECE5D6),
    surfaceVariant = Color(0xFF2B2721),
    onSurfaceVariant = Color(0xFFA39A89),
    outline = Color(0xFF3E382F),
    outlineVariant = Color(0xFF302B25),
)

val Serif = FontFamily.Serif

private val Type = Typography(
    // serif for content (sentences, numbers, headings) – sans for UI chrome
    displayLarge = TextStyle(fontFamily = Serif, fontSize = 64.sp, fontWeight = FontWeight.Normal, lineHeight = 68.sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontSize = 30.sp, fontWeight = FontWeight.Normal, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontSize = 25.sp, fontWeight = FontWeight.Normal, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontSize = 21.sp, fontWeight = FontWeight.Normal, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontSize = 19.sp, fontWeight = FontWeight.Normal, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.4.sp),
)

@Composable
fun SagsTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAccents provides if (dark) DarkAccents else LightAccents) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = Type,
            content = content,
        )
    }
}
