package org.screenloop.controller.ui

/**
 * Eventos del formulario de conexión de ScreenLoop Control.
 *
 * Toda entrada que llega de la UI de los dos diálogos (IP manual y PIN de
 * emparejamiento) entra por un único punto, `ControllerViewModel.onEvent`. El
 * `when` es exhaustivo: agregar un campo obliga a tocar el ViewModel en un solo
 * sitio y la pantalla no llama métodos sueltos del ViewModel.
 */
sealed interface ScreensFormEvent {

    /** Abre el diálogo de conexión por IP manual con el formulario limpio. */
    data object ManualAddressDialogOpened : ScreensFormEvent

    /** Cierra el diálogo de conexión por IP manual. */
    data object ManualAddressDialogClosed : ScreensFormEvent

    /**
     * Cambió el texto de la dirección.
     *
     * @param value nuevo valor del campo.
     */
    data class ManualAddressChanged(val value: String) : ScreensFormEvent

    /** Confirmó el diálogo de IP manual. */
    data object ManualAddressSubmitted : ScreensFormEvent

    /**
     * Pidió vincular con una TV detectada o escaneada.
     *
     * @param host dirección de la TV.
     * @param port puerto del servidor de la TV.
     * @param label nombre mostrado en el diálogo.
     */
    data class PairRequested(val host: String, val port: Int, val label: String) : ScreensFormEvent

    /**
     * Cambió el texto del PIN.
     *
     * @param value nuevo valor del campo, ya filtrado a dígitos.
     */
    data class PinChanged(val value: String) : ScreensFormEvent

    /** Envió el PIN de emparejamiento. */
    data object PinSubmitted : ScreensFormEvent

    /** Descartó el diálogo de emparejamiento. */
    data object PairingDismissed : ScreensFormEvent
}
