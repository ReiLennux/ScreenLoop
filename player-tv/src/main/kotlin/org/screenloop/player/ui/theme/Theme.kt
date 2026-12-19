package org.screenloop.player.ui.theme

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PlayerDarkColorScheme = darkColorScheme(
    primary = TvPrimary,
    onPrimary = TvOnPrimary,
    primaryContainer = TvPrimaryContainer,
    onPrimaryContainer = TvOnPrimaryContainer,
    secondary = TvSecondary,
    onSecondary = TvOnSecondary,
    secondaryContainer = TvSecondaryContainer,
    onSecondaryContainer = TvOnSecondaryContainer,
    tertiary = TvTertiary,
    onTertiary = TvOnTertiary,
    tertiaryContainer = TvTertiaryContainer,
    onTertiaryContainer = TvOnTertiaryContainer,
    error = TvError,
    onError = TvOnError,
    errorContainer = TvErrorContainer,
    onErrorContainer = TvOnErrorContainer,
    background = TvBackground,
    onBackground = TvText,
    surface = TvSurface,
    onSurface = TvText,
    surfaceVariant = TvSurfaceHigh,
    onSurfaceVariant = TvTextSecondary,
    outline = TvOutline,
    outlineVariant = TvBorder,
    scrim = TvScrim,
    inverseSurface = TvInverseSurface,
    inverseOnSurface = TvInverseOnSurface,
    inversePrimary = TvInversePrimary,
    surfaceDim = TvBackground,
    surfaceBright = TvSurfaceHigh,
    surfaceContainerLowest = TvBackground,
    surfaceContainerLow = TvSurface,
    surfaceContainer = TvSurface,
    surfaceContainerHigh = TvSurfaceHigh,
    surfaceContainerHighest = TvSurfaceHigh,
)

/**
 * Tema oscuro de la TV con la paleta de ScreenLoop, tipografía DM Sans /
 * JetBrains Mono y componentes Material 3 Expressive.
 */
@Composable
fun PlayerTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = PlayerDarkColorScheme,
        typography = AppTypography,
        content = content,
    )
}
