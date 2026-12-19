package org.screenloop.player.data

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Extrae los colores de los bordes de un video recién subido y los guarda en
 * `ambient.json` sin bloquear la respuesta HTTP de la subida.
 *
 * Se muestrea un fotograma por segundo sobre una miniatura reducida para no
 * cargar la CPU ni la memoria de la Fire TV.
 *
 * @param repository almacén de colores ambientales.
 * @param logger registrador de la aplicación.
 * @param scope alcance donde corre la extracción.
 * @param sampler extractor inyectable para pruebas.
 */
class AmbientColorExtractor(
    private val repository: AmbientColorRepository,
    private val logger: AppLogger,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val sampler: (String, File) -> AmbientTrack? = ::sampleVideoFile,
) {
    private val jobs = ConcurrentHashMap<String, Job>()

    /**
     * Lanza la extracción de colores para un video.
     *
     * @param videoId identificador del video.
     * @param file archivo de video ya validado.
     */
    fun schedule(videoId: String, file: File) {
        jobs.remove(videoId)?.cancel()
        val job = scope.launch {
            val track = runCatching { sampler(videoId, file) }
                .onFailure {
                    logger.error("Ambient", "No se pudieron extraer colores de $videoId", it)
                }
                .getOrNull()
            if (track != null && track.frames.isNotEmpty()) {
                repository.upsertTrack(track)
                logger.info("Ambient", "Colores extraídos para $videoId (${track.frames.size} fotogramas)")
            }
            jobs.remove(videoId)
        }
        jobs[videoId] = job
    }

    /**
     * Cancela una extracción pendiente y borra los colores del video.
     *
     * @param videoId identificador del video eliminado.
     */
    fun remove(videoId: String) {
        jobs.remove(videoId)?.cancel()
        repository.removeTrack(videoId)
    }

    companion object {
        const val SAMPLE_INTERVAL_MS = 1000L
        private const val SAMPLE_WIDTH = 32
        private const val SAMPLE_HEIGHT = 18

        /**
         * Recorre el video a un fotograma por segundo y calcula los colores de
         * sus bordes.
         *
         * @param videoId identificador asignado al video.
         * @param file archivo MP4 local.
         */
        internal fun sampleVideoFile(videoId: String, file: File): AmbientTrack? {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.absolutePath)
                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.takeIf { it > 0L }
                    ?: return null
                val frames = ArrayList<AmbientFrame>()
                var atMs = 0L
                while (atMs < durationMs) {
                    val bitmap = extractScaledFrame(retriever, atMs * 1000L)
                    if (bitmap != null) {
                        val pixels = IntArray(bitmap.width * bitmap.height)
                        bitmap.getPixels(
                            pixels,
                            0,
                            bitmap.width,
                            0,
                            0,
                            bitmap.width,
                            bitmap.height,
                        )
                        averageEdgeColors(pixels, bitmap.width, bitmap.height)?.let { (left, right) ->
                            frames += AmbientFrame(atMs = atMs, leftColor = left, rightColor = right)
                        }
                        bitmap.recycle()
                    }
                    atMs += SAMPLE_INTERVAL_MS
                }
                AmbientTrack(videoId = videoId, durationMs = durationMs, frames = frames)
            } catch (e: Exception) {
                logger.warn("Ambient", "Extracción fallida para $videoId: ${e.message}")
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

        private fun extractScaledFrame(retriever: MediaMetadataRetriever, timeUs: Long): Bitmap? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    SAMPLE_WIDTH,
                    SAMPLE_HEIGHT,
                )
            } else {
                val full = retriever.getFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                ) ?: return null
                val scaled = Bitmap.createScaledBitmap(full, SAMPLE_WIDTH, SAMPLE_HEIGHT, false)
                if (scaled !== full) full.recycle()
                scaled
            }
        }
    }
}

/**
 * Calcula el color promedio de las columnas de los bordes izquierdo y derecho
 * de una imagen en formato ARGB.
 *
 * @param pixels píxeles en formato ARGB empaquetado.
 * @param width ancho de la imagen.
 * @param height alto de la imagen.
 */
fun averageEdgeColors(pixels: IntArray, width: Int, height: Int): Pair<Int, Int>? {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return null
    val edge = (width / 8).coerceAtLeast(1).coerceAtMost(width / 2)

    var leftR = 0L
    var leftG = 0L
    var leftB = 0L
    var leftCount = 0
    var rightR = 0L
    var rightG = 0L
    var rightB = 0L
    var rightCount = 0

    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until edge) {
            val pixel = pixels[row + x]
            leftR += (pixel shr 16) and 0xFF
            leftG += (pixel shr 8) and 0xFF
            leftB += pixel and 0xFF
            leftCount++
        }
        for (x in (width - edge) until width) {
            val pixel = pixels[row + x]
            rightR += (pixel shr 16) and 0xFF
            rightG += (pixel shr 8) and 0xFF
            rightB += pixel and 0xFF
            rightCount++
        }
    }
    if (leftCount == 0 || rightCount == 0) return null

    fun argb(r: Long, g: Long, b: Long, count: Int): Int =
        (0xFF shl 24) or
            (((r / count).toInt().coerceIn(0, 255)) shl 16) or
            (((g / count).toInt().coerceIn(0, 255)) shl 8) or
            ((b / count).toInt().coerceIn(0, 255))

    return argb(leftR, leftG, leftB, leftCount) to argb(rightR, rightG, rightB, rightCount)
}
