package org.screenloop.player.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Paleta oscura del reproductor de TV.
 *
 * Pensada para una pantalla a 10 pies: primarios claros y alto contraste sobre
 * fondo casi negro. La TV siempre se usa en modo oscuro, así que no hay
 * variante clara.
 */
val PlayerDarkColorScheme = darkColorScheme(
    primary = Color(0xFF80CFFF),
    onPrimary = Color(0xFF00344C),
    primaryContainer = Color(0xFF004B73),
    onPrimaryContainer = Color(0xFFCCE9FF),
    secondary = Color(0xFFB4C7DD),
    onSecondary = Color(0xFF203141),
    secondaryContainer = Color(0xFF3B4859),
    onSecondaryContainer = Color(0xFFD7E3F7),
    tertiary = Color(0xFFC8B6FF),
    onTertiary = Color(0xFF372A54),
    tertiaryContainer = Color(0xFF4E4171),
    onTertiaryContainer = Color(0xFFE9DDFF),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF0F172A),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF334155),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE2E8F0),
    inverseOnSurface = Color(0xFF1E293B),
    inversePrimary = Color(0xFF00658B),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF334155),
    surfaceDim = Color(0xFF0B1120),
    surfaceContainerLowest = Color(0xFF070C17),
    surfaceContainerLow = Color(0xFF0F172A),
    surfaceContainer = Color(0xFF141F33),
    surfaceContainerHigh = Color(0xFF1E293B),
    surfaceContainerHighest = Color(0xFF2A374B),
)
