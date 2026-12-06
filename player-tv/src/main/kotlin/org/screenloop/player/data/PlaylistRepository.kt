package org.screenloop.player.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.screenloop.shared.PlaylistDocument
import org.screenloop.shared.PlaylistItem
import org.screenloop.shared.ScreenLoopJson
import java.io.File

/**
 * Persists playlist.json atomically on local storage so playback keeps working
 * completely offline across reboots or network drops.
 */
class PlaylistRepository(
    baseDir: File,
    private val logger: AppLogger,
) {
    private val lock = Any()
    private val playlistFile = File(baseDir, "playlist.json")

    private val _playlist = MutableStateFlow(PlaylistDocument())
    val playlist: StateFlow<PlaylistDocument> = _playlist.asStateFlow()

    init {
        baseDir.mkdirs()
        _playlist.value = loadFromDisk()
    }

    fun getCurrent(): PlaylistDocument = synchronized(lock) { _playlist.value }

    fun replaceItems(items: List<PlaylistItem>): PlaylistDocument {
        synchronized(lock) {
            val updated = PlaylistDocument(
                version = _playlist.value.version + 1L,
                items = items,
            )
            writeToDiskLocked(updated)
            _playlist.value = updated
            logger.info("Playlist", "Playlist updated to v${updated.version} (${updated.items.size} items)")
            return updated
        }
    }

    fun ensureVideoInPlaylist(videoId: String, fileName: String, title: String): PlaylistDocument {
        synchronized(lock) {
            val current = _playlist.value
            if (current.items.any { it.id == videoId }) {
                return current
            }
            val updated = PlaylistDocument(
                version = current.version + 1L,
                items = current.items + PlaylistItem(
                    id = videoId,
                    file = fileName,
                    title = title,
                    enabled = true,
                ),
            )
            writeToDiskLocked(updated)
            _playlist.value = updated
            logger.info("Playlist", "Added video $videoId ($title) to playlist")
            return updated
        }
    }

    fun removeVideo(videoId: String): PlaylistDocument {
        synchronized(lock) {
            val current = _playlist.value
            val filtered = current.items.filterNot { it.id == videoId }
            if (filtered.size == current.items.size) return current
            val updated = PlaylistDocument(
                version = current.version + 1L,
                items = filtered,
            )
            writeToDiskLocked(updated)
            _playlist.value = updated
            logger.info("Playlist", "Removed video $videoId from playlist")
            return updated
        }
    }

    private fun loadFromDisk(): PlaylistDocument {
        if (!playlistFile.exists()) return PlaylistDocument()
        return runCatching {
            ScreenLoopJson.instance.decodeFromString(
                PlaylistDocument.serializer(),
                playlistFile.readText(),
            )
        }.getOrElse { error ->
            logger.error("Playlist", "Failed to read playlist.json, resetting empty", error)
            PlaylistDocument()
        }
    }

    private fun writeToDiskLocked(doc: PlaylistDocument) {
        val tmp = File(playlistFile.parentFile, "${playlistFile.name}.tmp")
        tmp.writeText(ScreenLoopJson.instance.encodeToString(PlaylistDocument.serializer(), doc))
        if (!tmp.renameTo(playlistFile)) {
            tmp.copyTo(playlistFile, overwrite = true)
            tmp.delete()
        }
    }
}
