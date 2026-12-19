package org.screenloop.player.data

/** Ranura de imagen decorativa a cada lado del video ambiental. */
enum class SideImageSlot(val index: Int, val label: String) {
    LEFT(0, "Izquierda"),
    RIGHT(1, "Derecha"),
}

/**
 * Forma de encajar la imagen lateral en su espacio.
 *
 * @param storageKey clave persistida en `device_config.json`.
 * @param label texto mostrado en Ajustes.
 */
enum class SideImageFit(val storageKey: String, val label: String) {
    /** Muestra la imagen completa sin recortar. */
    FIT("fit", "Ajustar"),

    /** Llena el espacio recortando lo que sobra. */
    CROP("crop", "Recortar");

    companion object {
        /** Devuelve el modo guardado o [FIT] si la clave no es válida. */
        fun fromKey(key: String?): SideImageFit =
            entries.firstOrNull { it.storageKey == key } ?: FIT
    }
}
