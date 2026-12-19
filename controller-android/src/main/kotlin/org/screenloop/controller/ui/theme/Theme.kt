package org.screenloop.controller.ui.theme

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable

/**
 * Tema de ScreenLoop Control basado en Material 3 Expressive.
 *
 * [MaterialExpressiveTheme] aplica el motion scheme expressivo y las formas
 * redondeadas por defecto de material3 1.5.0 a todos los componentes; aquí solo
 * se aporta la paleta de color de la app.
 *
 * @param content Pantalla que se pinta con el tema aplicado.
 */
@Composable
fun ScreenLoopTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = ScreenLoopDarkColorScheme,
        content = content,
    )
}
