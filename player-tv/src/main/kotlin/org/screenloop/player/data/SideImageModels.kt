package org.screenloop.player.data

/** Ranura de imagen decorativa a cada lado del video ambiental. */
enum class SideImageSlot(val index: Int) {
    LEFT(0),
    RIGHT(1),
}

/**
 * Forma de encajar la imagen lateral en su espacio.
 *
 * @param storageKey clave persistida en `device_config.json`.
 */
enum class SideImageFit(val storageKey: String) {
    /** Muestra la imagen completa sin recortar. */
    FIT("fit"),

    /** Llena el espacio recortando lo que sobra. */
    CROP("crop");

    companion object {
        /** Devuelve el modo guardado o [FIT] si la clave no es válida. */
        fun fromKey(key: String?): SideImageFit =
            entries.firstOrNull { it.storageKey == key } ?: FIT
    }
}
