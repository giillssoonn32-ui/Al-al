package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AccentColorOption

private val PulseDarkColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainerDark,
    onPrimaryContainer = CrimsonBright,
    secondary = SignalBlue,
    onSecondary = Color.White,
    secondaryContainer = SignalBlueContainerDark,
    onSecondaryContainer = Color(0xFFA8C8FF),
    tertiary = EmeraldReady,
    onTertiary = Color(0xFF052110),
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = Color(0xFF86EFAC),
    background = ObsidianBg,
    onBackground = DarkTextPrimary,
    surface = ObsidianSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2D3648),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3E0A0A)
)

private val PulseLightColorScheme = lightColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainerLight,
    onPrimaryContainer = CrimsonDark,
    secondary = SignalBlue,
    onSecondary = Color.White,
    secondaryContainer = SignalBlueContainerLight,
    onSecondaryContainer = SignalBlueDark,
    tertiary = Color(0xFF16A34A),
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainerLight,
    onTertiaryContainer = Color(0xFF0D5C2B),
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = Color(0xFFFAFBFD),
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD8DFEC),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = Color(0xFFDC2626),
    onError = Color.White
)

val PulseRecShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PulseRecTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentColor: AccentColorOption = AccentColorOption.CRIMSON,
    content: @Composable () -> Unit
) {
    val baseScheme = if (darkTheme) PulseDarkColorScheme else PulseLightColorScheme
    val colorScheme = when (accentColor) {
        AccentColorOption.CRIMSON -> baseScheme
        AccentColorOption.EMERALD -> if (darkTheme) {
            baseScheme.copy(
                primary = EmeraldReady,
                onPrimary = Color(0xFF04220F),
                primaryContainer = EmeraldContainerDark,
                onPrimaryContainer = Color(0xFF86EFAC)
            )
        } else {
            baseScheme.copy(
                primary = Color(0xFF16A34A),
                onPrimary = Color.White,
                primaryContainer = EmeraldContainerLight,
                onPrimaryContainer = Color(0xFF0D5C2B)
            )
        }
        AccentColorOption.AZURE -> if (darkTheme) {
            baseScheme.copy(
                primary = SignalBlue,
                onPrimary = Color.White,
                primaryContainer = SignalBlueContainerDark,
                onPrimaryContainer = Color(0xFFA8C8FF)
            )
        } else {
            baseScheme.copy(
                primary = SignalBlue,
                onPrimary = Color.White,
                primaryContainer = SignalBlueContainerLight,
                onPrimaryContainer = SignalBlueDark
            )
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PulseRecTypography,
        shapes = PulseRecShapes,
        content = content
    )
}
