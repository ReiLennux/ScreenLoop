package org.screenloop.player.data

/**
 * Modo de encaje del video en la pantalla de la TV.
 *
 * @param storageKey clave persistida en `device_config.json`.
 */
enum class VideoDisplayMode(val storageKey: String) {
    /** Ajusta el video completo sin recortar y deja franjas negras. */
    ADJUST("adjust"),

    /** Llena la pantalla recortando lo que sobra. */
    FILL("fill"),

    /** Rota el video 90 grados para videos grabados en vertical. */
    ROTATE("rotate"),

    /** Ajusta el video y pinta un fondo con sus colores ambientales. */
    AMBIENT("ambient");

    companion object {
        /** Devuelve el modo guardado o [ADJUST] si la clave no es válida. */
        fun fromKey(key: String?): VideoDisplayMode =
            entries.firstOrNull { it.storageKey == key } ?: ADJUST
    }
}
