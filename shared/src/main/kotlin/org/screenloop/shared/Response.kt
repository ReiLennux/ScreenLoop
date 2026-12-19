package org.screenloop.shared

/**
 * Estado de una operación asíncrona.
 *
 * Contrato único para toda llamada remota: la UI hace un `when` exhaustivo
 * sobre el resultado en lugar de repartir banderas booleanas y `null` por el
 * estado de la llamada.
 *
 * @param T tipo de dato que devuelve la operación cuando termina bien.
 */
sealed class Response<out T> {

    /** La operación todavía no ha arrancado. */
    data object Idle : Response<Nothing>()

    /** La operación está en curso. */
    data object Loading : Response<Nothing>()

    /**
     * La operación terminó bien.
     *
     * @param data resultado de la operación.
     */
    data class Success<T>(val data: T) : Response<T>()

    /**
     * La operación falló.
     *
     * @param message texto listo para mostrar en la UI.
     * @param cause excepción original, si la hubo.
     */
    data class Error(val message: String, val cause: Throwable? = null) : Response<Nothing>()
}
