package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.domain.model.ThemeMode

@Immutable
data class BhashaExtendedColors(
    val cardBorder: Color,
    val outputCardBackground: Color,
    val offlineAccent: Color,
    val offlineContainer: Color,
    val warningAccent: Color,
    val warningContainer: Color
)

private val DarkExtendedColors = BhashaExtendedColors(
    cardBorder = SlateBorder,
    outputCardBackground = SlateOutputCard,
    offlineAccent = SoftEmerald,
    offlineContainer = SoftEmeraldContainer,
    warningAccent = AmberWarning,
    warningContainer = AmberWarningContainer
)

private val LightExtendedColors = BhashaExtendedColors(
    cardBorder = LightBorder,
    outputCardBackground = LightOutputTint,
    offlineAccent = DeepEmerald,
    offlineContainer = DeepEmeraldContainer,
    warningAccent = DeepAmber,
    warningContainer = DeepAmberContainer
)

val LocalBhashaColors = staticCompositionLocalOf { DarkExtendedColors }

private val BhashaDarkColorScheme = darkColorScheme(
    primary = CalmElectricBlue,
    onPrimary = ObsidianBackground,
    primaryContainer = CalmElectricBlueContainer,
    onPrimaryContainer = CrispOffWhite,
    secondary = SoftEmerald,
    onSecondary = ObsidianBackground,
    secondaryContainer = SoftEmeraldContainer,
    onSecondaryContainer = SoftEmerald,
    tertiary = AmberWarning,
    onTertiary = ObsidianBackground,
    tertiaryContainer = AmberWarningContainer,
    onTertiaryContainer = AmberWarning,
    background = ObsidianBackground,
    onBackground = CrispOffWhite,
    surface = ElevatedSlate,
    onSurface = CrispOffWhite,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ElevatedSlate,
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerHighest = SlateOutputCard,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = SoftCoralError,
    onError = ObsidianBackground,
    errorContainer = SoftCoralErrorContainer,
    onErrorContainer = SoftCoralError
)

private val BhashaLightColorScheme = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = PureWhite,
    primaryContainer = RoyalBlueContainer,
    onPrimaryContainer = DeepCharcoal,
    secondary = DeepEmerald,
    onSecondary = PureWhite,
    secondaryContainer = DeepEmeraldContainer,
    onSecondaryContainer = DeepEmerald,
    tertiary = DeepAmber,
    onTertiary = PureWhite,
    tertiaryContainer = DeepAmberContainer,
    onTertiaryContainer = DeepAmber,
    background = CleanSnow,
    onBackground = DeepCharcoal,
    surface = PureWhite,
    onSurface = DeepCharcoal,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = CoolSlate,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = PureWhite,
    surfaceContainer = PureWhite,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightOutputTint,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = CrispRed,
    onError = PureWhite,
    errorContainer = CrispRedContainer,
    onErrorContainer = CrispRed
)

@Composable
fun BhashaTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) BhashaDarkColorScheme else BhashaLightColorScheme
    val extendedColors = if (useDarkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalBhashaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BhashaTypography,
            shapes = BhashaShapes,
            content = content
        )
    }
}

object BhashaThemeTokens {
    val colors: BhashaExtendedColors
        @Composable
        get() = LocalBhashaColors.current
}
