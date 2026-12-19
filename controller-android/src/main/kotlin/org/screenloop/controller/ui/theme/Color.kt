package org.screenloop.controller.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Paleta oscura de ScreenLoop Control.
 *
 * Parte del esquema oscuro por defecto de Material 3 y cambia los roles de marca:
 * cian para las acciones principales y violeta como acento secundario.
 * La app siempre se usa en oscuro, por eso no hay variante clara.
 */
val ScreenLoopDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7DD3FC),
    onPrimary = Color(0xFF003447),
    primaryContainer = Color(0xFF004C69),
    onPrimaryContainer = Color(0xFFC4E7FF),
    secondary = Color(0xFFB7C8D9),
    onSecondary = Color(0xFF1F3140),
    secondaryContainer = Color(0xFF364858),
    onSecondaryContainer = Color(0xFFD3E7FB),
    tertiary = Color(0xFFD7BBFF),
    onTertiary = Color(0xFF372A54),
    tertiaryContainer = Color(0xFF4F4171),
    onTertiaryContainer = Color(0xFFEADCFF),
)
