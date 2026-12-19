package org.screenloop.player.ui.theme

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable

/**
 * Tema del reproductor de TV basado en Material 3 Expressive.
 *
 * Entrega el motion scheme expressivo y las formas por defecto de
 * material3 1.5.0 a toda la UI del reproductor y su overlay de ajustes.
 *
 * @param content Pantalla que se pinta con el tema aplicado.
 */
@Composable
fun PlayerTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = PlayerDarkColorScheme,
        content = content,
    )
}
