package org.screenloop.player.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.screenloop.shared.ScreenLoopJson
import java.io.File

@Serializable
private data class AmbientDocument(
    val tracks: Map<String, AmbientTrack> = emptyMap(),
)

/**
 * Guarda y lee `ambient.json` con los colores ambientales por video.
 *
 * La escritura es atómica para que el reproductor nunca lea un archivo a medio
 * escribir mientras se extraen colores de una subida nueva.
 *
 * @param baseDir carpeta local de la TV donde vive `ambient.json`.
 * @param logger registrador de la aplicación.
 */
class AmbientColorRepository(
    baseDir: File,
    private val logger: AppLogger,
) {
    private val lock = Any()
    private val file = File(baseDir, "ambient.json")

    private val _tracks = MutableStateFlow<Map<String, AmbientTrack>>(emptyMap())
    val tracks: StateFlow<Map<String, AmbientTrack>> = _tracks.asStateFlow()

    init {
        baseDir.mkdirs()
        _tracks.value = load()
    }

    fun getTrack(videoId: String): AmbientTrack? = _tracks.value[videoId]

    fun upsertTrack(track: AmbientTrack) {
        synchronized(lock) {
            val updated = _tracks.value + (track.videoId to track)
            writeLocked(updated)
            _tracks.value = updated
        }
    }

    fun removeTrack(videoId: String) {
        synchronized(lock) {
            if (videoId !in _tracks.value) return
            val updated = _tracks.value - videoId
            writeLocked(updated)
            _tracks.value = updated
        }
    }

    private fun load(): Map<String, AmbientTrack> {
        if (!file.exists()) return emptyMap()
        return runCatching {
            ScreenLoopJson.instance
                .decodeFromString(AmbientDocument.serializer(), file.readText())
                .tracks
        }.getOrElse {
            logger.error("Ambient", "No se pudo leer ambient.json", it)
            emptyMap()
        }
    }

    private fun writeLocked(tracks: Map<String, AmbientTrack>) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(
            ScreenLoopJson.instance.encodeToString(
                AmbientDocument.serializer(),
                AmbientDocument(tracks),
            ),
        )
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
