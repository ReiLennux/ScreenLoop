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
)
