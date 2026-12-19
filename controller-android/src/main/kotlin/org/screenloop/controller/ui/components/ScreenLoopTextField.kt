package org.screenloop.controller.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import org.screenloop.controller.R
import org.screenloop.controller.ui.theme.ScreenLoopTheme

/**
 * Campo de texto con etiqueta y manejo de error integrado.
 *
 * El mensaje se pinta debajo del campo en el color de error del tema y el borde
 * cambia a ese mismo color, así cada pantalla solo pasa el mensaje y no repite
 * la maquetación del estado de error.
 *
 * @param value texto actual del campo.
 * @param onValueChange notifica cada cambio de texto.
 * @param label etiqueta flotante del campo.
 * @param modifier modifier aplicado al campo; por defecto ocupa todo el ancho.
 * @param errorMessage mensaje de error o `null` si no hay error.
 * @param singleLine `true` para campos de una sola línea.
 * @param keyboardType tipo de teclado que debe abrir el sistema.
 * @param textStyle estilo del texto introducido; por defecto el del tema.
 */
@Composable
fun ScreenLoopTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val error = errorMessage
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = singleLine,
        isError = error != null,
        textStyle = textStyle,
        supportingText = if (error == null) {
            null
        } else {
            {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    )
}

/** Revisa el estado normal y el estado de error del campo. */
@Preview(showBackground = true)
@Composable
private fun ScreenLoopTextFieldPreview() {
    ScreenLoopTheme {
        Column {
            ScreenLoopTextField(
                value = "192.168.1.50:8765",
                onValueChange = {},
                label = stringResource(R.string.field_ip_or_url),
            )
            ScreenLoopTextField(
                value = "abc",
                onValueChange = {},
                label = stringResource(R.string.field_ip_or_url),
                errorMessage = stringResource(R.string.validation_address_invalid),
            )
        }
    }
}
