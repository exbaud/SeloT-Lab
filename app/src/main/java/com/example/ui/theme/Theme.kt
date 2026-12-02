package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LabExtendedColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val cyan: Color,
    val green: Color,
    val amber: Color,
    val red: Color,
    val gridMajor: Color,
    val gridMinor: Color,
    val textMuted: Color,
    val tracePalette: List<Color>
)

private val DarkExtendedColors = LabExtendedColors(
    isDark = true,
    bg = LabDarkBg,
    surface = LabDarkSurface,
    surfaceElevated = LabDarkSurfaceElevated,
    border = LabDarkBorder,
    cyan = ElectricCyan,
    green = MatrixGreen,
    amber = AlertAmber,
    red = CriticalRed,
    gridMajor = Color(0xFF1F324D),
    gridMinor = Color(0xFF101B2B),
    textMuted = LabDarkTextSecondary,
    tracePalette = TracePaletteDark
)

private val LightExtendedColors = LabExtendedColors(
    isDark = false,
    bg = LabLightBg,
    surface = LabLightSurface,
    surfaceElevated = LabLightSurfaceElevated,
    border = LabLightBorder,
    cyan = LabLightCyan,
    green = LabLightGreen,
    amber = LabLightAmber,
    red = LabLightRed,
    gridMajor = Color(0xFFCBD8E8),
    gridMinor = Color(0xFFE5EDF6),
    textMuted = LabLightTextSecondary,
    tracePalette = TracePaletteLight
)

val LocalLabColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkLabColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF031822),
    primaryContainer = Color(0xFF0A2B3D),
    onPrimaryContainer = ElectricCyan,
    secondary = MatrixGreen,
    onSecondary = Color(0xFF032112),
    secondaryContainer = Color(0xFF092D1D),
    onSecondaryContainer = MatrixGreen,
    tertiary = AlertAmber,
    onTertiary = Color(0xFF261800),
    tertiaryContainer = Color(0xFF332200),
    onTertiaryContainer = AlertAmber,
    error = CriticalRed,
    onError = Color.White,
    errorContainer = Color(0xFF3A0C16),
    onErrorContainer = Color(0xFFFFB3C0),
    background = LabDarkBg,
    onBackground = LabDarkTextPrimary,
    surface = LabDarkSurface,
    onSurface = LabDarkTextPrimary,
    surfaceVariant = LabDarkSurfaceElevated,
    onSurfaceVariant = LabDarkTextSecondary,
    outline = LabDarkBorder,
    outlineVariant = LabDarkBorder
)

private val LightLabColorScheme = lightColorScheme(
    primary = LabLightCyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3F1FA),
    onPrimaryContainer = Color(0xFF003544),
    secondary = LabLightGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2F5E1),
    onSecondaryContainer = Color(0xFF00381C),
    tertiary = LabLightAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE7C2),
    onTertiaryContainer = Color(0xFF3A2200),
    error = LabLightRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFD9DF),
    onErrorContainer = Color(0xFF470010),
    background = LabLightBg,
    onBackground = LabLightTextPrimary,
    surface = LabLightSurface,
    onSurface = LabLightTextPrimary,
    surfaceVariant = LabLightSurfaceElevated,
    onSurfaceVariant = LabLightTextSecondary,
    outline = LabLightBorder,
    outlineVariant = LabLightBorder
)

val LabShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun SEIoTLabTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkLabColorScheme else LightLabColorScheme
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalLabColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SEIoTLabTypography,
            shapes = LabShapes,
            content = content
        )
    }
}
