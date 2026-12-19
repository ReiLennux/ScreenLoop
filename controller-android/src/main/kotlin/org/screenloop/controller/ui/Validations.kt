package org.screenloop.controller.ui

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.screenloop.controller.R
import org.screenloop.shared.ScreenLoopProtocol
import javax.inject.Inject

/**
 * Resultado uniforme de una regla de validación.
 *
 * @param successful `true` cuando el valor cumple la regla.
 * @param errorMessage mensaje listo para pintar, o `null` si la regla se cumplió.
 */
data class ValidationResult(
    val successful: Boolean,
    val errorMessage: String? = null,
)

/**
 * Reglas de validación de ScreenLoop Control reunidas en un único servicio.
 *
 * Cada regla tiene su propio método y devuelve un [ValidationResult] con el
 * mensaje tomado de recursos, de modo que la UI solo decide dónde pintarlo y
 * ninguna pantalla reimplementa la misma comprobación.
 *
 * @param context contexto usado para resolver los mensajes de error.
 */
class Validations @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * Valida la dirección de una TV: acepta IP, IP:puerto o URL con esquema,
     * igual que hace el escáner QR.
     *
     * @param raw texto escrito por la persona.
     */
    fun address(raw: String): ValidationResult =
        if (ScreenLoopProtocol.parseEndpoint(raw) != null) {
            ValidationResult(successful = true)
        } else {
            ValidationResult(
                successful = false,
                errorMessage = context.getString(R.string.validation_address_invalid),
            )
        }

    /**
     * Valida el PIN de emparejamiento: seis dígitos, tal como lo muestra la TV.
     *
     * @param raw texto escrito por la persona.
     */
    fun pairingPin(raw: String): ValidationResult =
        if (raw.length == PIN_LENGTH && raw.all { it.isDigit() }) {
            ValidationResult(successful = true)
        } else {
            ValidationResult(
                successful = false,
                errorMessage = context.getString(R.string.validation_pin_invalid),
            )
        }

    companion object {
        /** Longitud del PIN que muestra la Fire TV durante el emparejamiento. */
        const val PIN_LENGTH = 6
    }
}
