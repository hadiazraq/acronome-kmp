package io.github.hadiazraq.acronome

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Visual language (from Theme.swift on the Mac and iPhone): one teal accent, quiet solid cards on a soft
 * grey page with a hairline edge instead of shadows, large bold titles, and a few small capsule shapes.
 */
private val Teal = Color(0xFF0F766E)

private val LightScheme = lightColorScheme(
    primary = Teal, onPrimary = Color.White,
    primaryContainer = Color(0xFFD3EBE8), onPrimaryContainer = Color(0xFF00201D),
    secondary = Color(0xFF52605E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E7E8), onSecondaryContainer = Color(0xFF191C1D),
    background = Color(0xFFF1F3F4), onBackground = Color(0xFF191C1D),
    surface = Color(0xFFF1F3F4), onSurface = Color(0xFF191C1D),
    surfaceVariant = Color(0xFFE3E7E8), onSurfaceVariant = Color(0xFF626B6D),
    outline = Color(0xFF8A9395), outlineVariant = Color(0xFFD9DEDF),
    surfaceContainerLowest = Color.White,            // cards
    surfaceContainerLow = Color(0xFFF7F8F9), surfaceContainer = Color(0xFFEEF0F1),
    surfaceContainerHigh = Color(0xFFE6E9EA), surfaceContainerHighest = Color(0xFFE0E4E5),
    error = Color(0xFFC2362F),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF40C3B8), onPrimary = Color(0xFF00201C),
    primaryContainer = Color(0xFF0F4F49), onPrimaryContainer = Color(0xFFA7F3EA),
    secondary = Color(0xFFB4C4C1), onSecondary = Color(0xFF1C3532),
    secondaryContainer = Color(0xFF2A3335), onSecondaryContainer = Color(0xFFDDE4E5),
    background = Color(0xFF0D1112), onBackground = Color(0xFFE2E7E8),
    surface = Color(0xFF0D1112), onSurface = Color(0xFFE2E7E8),
    surfaceVariant = Color(0xFF2A3335), onSurfaceVariant = Color(0xFFA3ADAF),
    outline = Color(0xFF788385), outlineVariant = Color(0xFF30393B),
    surfaceContainerLowest = Color(0xFF181D1F),      // cards
    surfaceContainerLow = Color(0xFF141819), surfaceContainer = Color(0xFF1A2022),
    surfaceContainerHigh = Color(0xFF232A2C), surfaceContainerHighest = Color(0xFF2B3335),
    error = Color(0xFFFF8A80),
)

/** Content cards sit on the page background in the card colour. */
val ColorScheme.card: Color get() = surfaceContainerLowest
val ColorScheme.hairline: Color get() = onSurface.copy(alpha = 0.08f)
val ColorScheme.accentTint: Color get() = primary.copy(alpha = 0.12f)
val ColorScheme.warning: Color get() = Color(0xFFD9822B)

private val base = Typography()
private val AcronomeTypography = Typography(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-1).sp),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.5).sp),
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.4).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = base.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp, letterSpacing = 0.sp),
    bodyMedium = base.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.sp),
    bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.sp),
    labelMedium = base.labelMedium.copy(fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.sp),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.2.sp),
)

@Composable
fun AcronomeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkScheme else LightScheme,
        typography = AcronomeTypography,
        content = content,
    )
}
