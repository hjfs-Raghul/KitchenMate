package com.provincy.grocery.core.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.provincy.grocery.data.repository.ThemeMode

/** Semantic colours for stock/expiry states, tuned per theme so they stay calm and readable. */
data class StatusColors(
    val high: Color, val medium: Color, val low: Color, val out: Color,
    val expired: Color, val soon: Color, val old: Color
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(Color(0xFF4F7A52), Color(0xFF9A7B2F), Color(0xFFB5694A), Color(0xFFA3402F), Color(0xFFA3402F), Color(0xFFB5694A), Color(0xFF7A6F5A))
}

private val LightScheme = lightColorScheme(
    primary = Color(0xFF4A7350), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE8D6), onPrimaryContainer = Color(0xFF1E3322),
    secondary = Color(0xFF6B7A60), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6EBDF), onSecondaryContainer = Color(0xFF232C1E),
    tertiary = Color(0xFF8A6B3F), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF1E4CC), onTertiaryContainer = Color(0xFF3B2A0E),
    background = Color(0xFFFBF9F4), onBackground = Color(0xFF26302A),
    surface = Color(0xFFFBF9F4), onSurface = Color(0xFF26302A),
    surfaceVariant = Color(0xFFEFEDE4), onSurfaceVariant = Color(0xFF5A6258),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF6F4EC),
    surfaceContainer = Color(0xFFF1EFE6), surfaceContainerHigh = Color(0xFFECE9DF), surfaceContainerHighest = Color(0xFFE6E3D8),
    outline = Color(0xFF8B9287), outlineVariant = Color(0xFFD5D3C7),
    error = Color(0xFFA3402F), onError = Color(0xFFFFFFFF), errorContainer = Color(0xFFF6DCD5), onErrorContainer = Color(0xFF45170E)
)

/** Dark is designed on its own: deep charcoal with a green undertone, warm off-white text, muted sage accents. */
private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9DB89A), onPrimary = Color(0xFF14231A),
    primaryContainer = Color(0xFF2F4533), onPrimaryContainer = Color(0xFFD3E4CF),
    secondary = Color(0xFFB4BFA6), onSecondary = Color(0xFF202A1B),
    secondaryContainer = Color(0xFF353F2E), onSecondaryContainer = Color(0xFFDDE6D1),
    tertiary = Color(0xFFD1B684), onTertiary = Color(0xFF392B0F),
    tertiaryContainer = Color(0xFF4F3F1E), onTertiaryContainer = Color(0xFFF1E1BE),
    background = Color(0xFF171C18), onBackground = Color(0xFFECE6D6),
    surface = Color(0xFF171C18), onSurface = Color(0xFFECE6D6),
    surfaceVariant = Color(0xFF29322C), onSurfaceVariant = Color(0xFFBFC6B9),
    surfaceContainerLowest = Color(0xFF121613), surfaceContainerLow = Color(0xFF1C221E),
    surfaceContainer = Color(0xFF212823), surfaceContainerHigh = Color(0xFF2A322C), surfaceContainerHighest = Color(0xFF343D36),
    outline = Color(0xFF8A9486), outlineVariant = Color(0xFF3C463F),
    error = Color(0xFFE59A84), onError = Color(0xFF3E1308), errorContainer = Color(0xFF5B2616), onErrorContainer = Color(0xFFFFDACE)
)

/** Harvest (default): warm ivory, sage primary, muted terracotta secondary, soft earthy surfaces. */
private val HarvestScheme = lightColorScheme(
    primary = Color(0xFF5F7A56), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE7D0), onPrimaryContainer = Color(0xFF223019),
    secondary = Color(0xFFA9573A), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3DCCD), onSecondaryContainer = Color(0xFF45200F),
    tertiary = Color(0xFF8C7340), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF0E3C2), onTertiaryContainer = Color(0xFF3A2D0B),
    background = Color(0xFFFAF5E9), onBackground = Color(0xFF38312A),
    surface = Color(0xFFFAF5E9), onSurface = Color(0xFF38312A),
    surfaceVariant = Color(0xFFEFE7D3), onSurfaceVariant = Color(0xFF665D4D),
    surfaceContainerLowest = Color(0xFFFFFCF4), surfaceContainerLow = Color(0xFFF6EFDF),
    surfaceContainer = Color(0xFFF1E9D6), surfaceContainerHigh = Color(0xFFEBE2CC), surfaceContainerHighest = Color(0xFFE4DAC1),
    outline = Color(0xFF8F8570), outlineVariant = Color(0xFFD9CFB8),
    error = Color(0xFF9E3A2A), onError = Color(0xFFFFFFFF), errorContainer = Color(0xFFF5D8CE), onErrorContainer = Color(0xFF3F150B)
)

private fun statusFor(mode: ThemeMode) = when (mode) {
    ThemeMode.DARK -> StatusColors(Color(0xFF9DB89A), Color(0xFFD1B684), Color(0xFFE0A07C), Color(0xFFE59A84), Color(0xFFE59A84), Color(0xFFE0A07C), Color(0xFFB9AE92))
    ThemeMode.LIGHT -> StatusColors(Color(0xFF4A7350), Color(0xFF8A6B3F), Color(0xFFB0602F), Color(0xFFA3402F), Color(0xFFA3402F), Color(0xFFB0602F), Color(0xFF7A6F5A))
    ThemeMode.HARVEST -> StatusColors(Color(0xFF5F7A56), Color(0xFF8C7340), Color(0xFFA9573A), Color(0xFF9E3A2A), Color(0xFF9E3A2A), Color(0xFFA9573A), Color(0xFF7A6B50))
}

fun colorSchemeFor(mode: ThemeMode): ColorScheme = when (mode) {
    ThemeMode.LIGHT -> LightScheme
    ThemeMode.DARK -> DarkScheme
    ThemeMode.HARVEST -> HarvestScheme
}

private val Heading = FontFamily.Serif
private val KmTypography = Typography(
    headlineLarge = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 25.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

// Restrained corner radii: functional, not bubbly.
private val KmShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
)

@Composable
fun KitchenMateTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalStatusColors provides statusFor(mode)) {
        MaterialTheme(colorScheme = colorSchemeFor(mode), typography = KmTypography, shapes = KmShapes, content = content)
    }
}

/** Whether system bar icons should be dark (true for the two light-background themes). */
fun ThemeMode.isLightBackground(): Boolean = this != ThemeMode.DARK
