package org.screenloop.player.data

import kotlinx.serialization.Serializable

/**
 * Colores ambientales de un fotograma del video.
 *
 * Los colores son ARGB opacos calculados a partir de los bordes izquierdo y
 * derecho del fotograma reducido.
 *
 * @param atMs instante del fotograma dentro del video.
 * @param leftColor color promedio del borde izquierdo.
 * @param rightColor color promedio del borde derecho.
 */
@Serializable
data class AmbientFrame(
    val atMs: Long,
    val leftColor: Int,
    val rightColor: Int,
)

/**
 * Serie temporal de colores ambientales de un video.
 *
 * @param videoId identificador del video al que pertenece.
 * @param durationMs duración del video en milisegundos.
 * @param frames colores muestreados una vez por segundo.
 */
@Serializable
data class AmbientTrack(
    val videoId: String,
    val durationMs: Long = 0L,
    val frames: List<AmbientFrame> = emptyList(),
) {
    /**
     * Devuelve los colores izquierdo y derecho interpolados para una posición
     * del video, o `null` si no hay fotogramas muestreados.
     *
     * @param positionMs posición actual de reproducción en milisegundos.
     */
    fun colorsAt(positionMs: Long): Pair<Int, Int>? {
        if (frames.isEmpty()) return null
        val pos = positionMs.coerceAtLeast(0L)
        val first = frames.first()
        if (pos <= first.atMs) return first.leftColor to first.rightColor

        var low = 0
        var high = frames.lastIndex
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (frames[mid].atMs <= pos) low = mid else high = mid - 1
        }
        val previous = frames[low]
        if (low == frames.lastIndex) return previous.leftColor to previous.rightColor

        val next = frames[low + 1]
        val span = (next.atMs - previous.atMs).coerceAtLeast(1L)
        val fraction = ((pos - previous.atMs).toFloat() / span).coerceIn(0f, 1f)
        return interpolateColor(previous.leftColor, next.leftColor, fraction) to
            interpolateColor(previous.rightColor, next.rightColor, fraction)
    }
}

/**
 * Interpola dos colores ARGB componente a componente.
 *
 * @param from color de origen.
 * @param to color de destino.
 * @param fraction avance entre 0 y 1.
 */
fun interpolateColor(from: Int, to: Int, fraction: Float): Int {
    val f = fraction.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + (b - a) * f).toInt().coerceIn(0, 255)
    }
    return (channel(24) shl 24) or
        (channel(16) shl 16) or
        (channel(8) shl 8) or
        channel(0)
}
