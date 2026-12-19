package org.screenloop.player.data

import android.media.MediaMetadataRetriever
import android.os.StatFs
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.screenloop.shared.ScreenLoopJson
import org.screenloop.shared.UploadStatusResponse
import org.screenloop.shared.VideoItem
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

@Serializable
private data class VideoCatalog(
    val videos: List<VideoItem> = emptyList(),
)

sealed interface ChunkWriteResult {
    data class InProgress(val status: UploadStatusResponse) : ChunkWriteResult
    data class Completed(val status: UploadStatusResponse) : ChunkWriteResult
    data class Rejected(val httpStatus: Int, val code: String, val message: String) : ChunkWriteResult
}

/**
 * Handles local video storage, StatFs disk space checks, resumable `.part` chunk writes,
 * SHA-256 verification, and MediaMetadataRetriever validation before exposing videos to ExoPlayer.
 */
class MediaStorageManager(
    baseDir: File,
    private val logger: AppLogger,
    private val validator: (File) -> Long? = ::defaultValidateVideo,
    private val freeSpaceProvider: (File) -> Long = ::defaultFreeSpaceBytes,
    private val totalSpaceProvider: (File) -> Long = ::defaultTotalSpaceBytes,
) {
    private val lock = Any()
    private val uploadLocks = ConcurrentHashMap<String, Mutex>()
    val videosDir = File(baseDir, "videos")
    private val uploadsDir = File(baseDir, "uploads")
    private val catalogFile = File(baseDir, "videos_catalog.json")

    private var catalog: VideoCatalog

    init {
        baseDir.mkdirs()
        videosDir.mkdirs()
        uploadsDir.mkdirs()
        catalog = loadCatalog()
    }

    fun getFreeSpaceBytes(): Long = freeSpaceProvider(videosDir)

    fun getTotalSpaceBytes(): Long = totalSpaceProvider(videosDir)

    fun listVideos(): List<VideoItem> = synchronized(lock) {
        catalog.videos.filter { File(videosDir, it.fileName).exists() }
    }

    fun resolveVideoFile(fileName: String): File {
        val safeName = File(fileName).name
        return File(videosDir, safeName)
    }

    fun getUploadStatus(videoId: String): UploadStatusResponse {
        val safeId = sanitizeId(videoId)
        val existing = synchronized(lock) { catalog.videos.find { it.id == safeId } }
        if (existing != null) {
            return UploadStatusResponse(
                videoId = safeId,
                receivedBytes = existing.sizeBytes,
                totalBytes = existing.sizeBytes,
                completed = true,
                sha256Verified = true,
                video = existing,
            )
        }
        val partFile = File(uploadsDir, "$safeId.part")
        val received = if (partFile.exists()) partFile.length() else 0L
        return UploadStatusResponse(
            videoId = safeId,
            receivedBytes = received,
            totalBytes = 0L,
            completed = false,
            sha256Verified = false,
        )
    }

    suspend fun writeChunk(
        videoId: String,
        offset: Long,
        totalSize: Long,
        originalFileName: String,
        title: String,
        expectedSha256: String?,
        channel: ByteReadChannel,
    ): ChunkWriteResult {
        val safeId = sanitizeId(videoId)
        if (safeId.isEmpty()) {
            return ChunkWriteResult.Rejected(400, "INVALID_ID", "Invalid video ID")
        }
        if (totalSize <= 0L || offset < 0L || offset > totalSize) {
            return ChunkWriteResult.Rejected(400, "INVALID_RANGE", "Invalid offset ($offset) or totalSize ($totalSize)")
        }

        val uploadLock = uploadLocks.computeIfAbsent(safeId) { Mutex() }
        return uploadLock.withLock {
            // Las escrituras, el checksum y la validación con MediaMetadataRetriever
            // son bloqueantes: sacarlas del dispatcher de Ktor evita que la TV deje
            // de atender /api/player y /api/info mientras se sube un video.
            withContext(Dispatchers.IO) {
                writeChunkLocked(safeId, offset, totalSize, originalFileName, title, expectedSha256, channel)
            }
        }
    }

    private suspend fun writeChunkLocked(
        safeId: String,
        offset: Long,
        totalSize: Long,
        originalFileName: String,
        title: String,
        expectedSha256: String?,
        channel: ByteReadChannel,
    ): ChunkWriteResult {
        val partFile = File(uploadsDir, "$safeId.part")
        val currentLength = if (partFile.exists()) partFile.length() else 0L
        if (offset > currentLength) {
            return ChunkWriteResult.Rejected(
                409,
                "OFFSET_AHEAD",
                "Expected offset <= $currentLength, got $offset",
            )
        }

        val remainingNeeded = (totalSize - offset).coerceAtLeast(0L)
        val freeBytes = getFreeSpaceBytes()
        // Reserve 64 MiB safety margin for logs, playlist, and OS stability
        val reserveBytes = 64L * 1024L * 1024L
        if (remainingNeeded + reserveBytes > freeBytes) {
            return ChunkWriteResult.Rejected(
                507,
                "INSUFFICIENT_STORAGE",
                "Not enough space on TV: need ${remainingNeeded / (1024 * 1024)} MB, free ${freeBytes / (1024 * 1024)} MB",
            )
        }

        try {
            RandomAccessFile(partFile, "rw").use { raf ->
                // If the client retries from an earlier offset, drop any stale tail
                // so the final file length always matches the bytes actually received.
                if (offset < currentLength) {
                    raf.setLength(offset)
                }
                raf.seek(offset)
                val buffer = ByteArray(64 * 1024)
                while (!channel.isClosedForRead) {
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read < 0) break
                    if (read == 0) continue
                    raf.write(buffer, 0, read)
                }
            }
        } catch (e: Exception) {
            logger.error("Storage", "Chunk write failed for $safeId at offset $offset", e)
            return ChunkWriteResult.Rejected(500, "WRITE_ERROR", "Failed writing chunk: ${e.message}")
        }

        val newLength = partFile.length()
        if (newLength < totalSize) {
            return ChunkWriteResult.InProgress(
                UploadStatusResponse(
                    videoId = safeId,
                    receivedBytes = newLength,
                    totalBytes = totalSize,
                    completed = false,
                ),
            )
        }

        if (newLength > totalSize) {
            partFile.delete()
            return ChunkWriteResult.Rejected(
                400,
                "SIZE_MISMATCH",
                "Uploaded bytes ($newLength) exceeded declared total ($totalSize)",
            )
        }

        // Verify SHA-256 checksum
        val actualSha256 = computeSha256(partFile)
        if (!expectedSha256.isNullOrBlank() && !actualSha256.equals(expectedSha256.trim(), ignoreCase = true)) {
            partFile.delete()
            logger.warn("Storage", "SHA-256 mismatch for $safeId: expected=$expectedSha256 actual=$actualSha256")
            return ChunkWriteResult.Rejected(
                422,
                "CHECKSUM_MISMATCH",
                "SHA-256 mismatch after upload",
            )
        }

        // Validate playability before committing
        val durationMs = validator(partFile)
        if (durationMs == null) {
            partFile.delete()
            logger.warn("Storage", "Rejected unplayable video $safeId ($originalFileName)")
            return ChunkWriteResult.Rejected(
                422,
                "INVALID_MEDIA",
                "File is not a valid playable video on this TV",
            )
        }

        val extension = originalFileName
            .substringAfterLast('.', "mp4")
            .lowercase()
            .filter { it.isLetterOrDigit() }
            .ifEmpty { "mp4" }
        val finalFileName = "$safeId.$extension"
        val finalFile = File(videosDir, finalFileName)
        if (finalFile.exists()) {
            finalFile.delete()
        }
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }

        val fallbackTitle = originalFileName
            .substringBeforeLast('.')
            .ifEmpty { safeId }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val cleanTitle = title.trim()
            .ifEmpty { fallbackTitle }
            .takeCodePoints(100)

        val item = VideoItem(
            id = safeId,
            fileName = finalFileName,
            title = cleanTitle,
            sizeBytes = finalFile.length(),
            durationMs = durationMs,
            sha256 = actualSha256,
            addedAtEpochMs = System.currentTimeMillis(),
        )

        synchronized(lock) {
            catalog = VideoCatalog(
                videos = catalog.videos.filterNot { it.id == safeId } + item,
            )
            saveCatalogLocked()
        }
        logger.info("Storage", "Committed video $finalFileName (${item.sizeBytes} bytes, ${durationMs}ms)")

        return ChunkWriteResult.Completed(
            UploadStatusResponse(
                videoId = safeId,
                receivedBytes = item.sizeBytes,
                totalBytes = item.sizeBytes,
                completed = true,
                sha256Verified = true,
                video = item,
            ),
        )
    }

    fun deleteVideo(videoId: String): Boolean {
        val safeId = sanitizeId(videoId)
        val removed = synchronized(lock) {
            val target = catalog.videos.find { it.id == safeId } ?: return@synchronized null
            catalog = VideoCatalog(videos = catalog.videos.filterNot { it.id == safeId })
            saveCatalogLocked()
            target
        }
        File(uploadsDir, "$safeId.part").delete()
        if (removed != null) {
            File(videosDir, removed.fileName).delete()
            logger.info("Storage", "Deleted video ${removed.fileName}")
            return true
        }
        return false
    }

    private fun sanitizeId(raw: String): String =
        raw.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(64)

    /** Truncates by Unicode code points so emoji/surrogate pairs are not split. */
    private fun String.takeCodePoints(limit: Int): String {
        if (limit <= 0) return ""
        val builder = StringBuilder()
        var count = 0
        var index = 0
        while (index < length && count < limit) {
            val char = this[index]
            builder.append(char)
            index++
            if (Character.isHighSurrogate(char) && index < length && Character.isLowSurrogate(this[index])) {
                builder.append(this[index])
                index++
            }
            count++
        }
        return builder.toString()
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun loadCatalog(): VideoCatalog {
        if (!catalogFile.exists()) return VideoCatalog()
        return runCatching {
            ScreenLoopJson.instance.decodeFromString(VideoCatalog.serializer(), catalogFile.readText())
        }.getOrElse {
            logger.error("Storage", "Failed to read videos_catalog.json", it)
            VideoCatalog()
        }
    }

    private fun saveCatalogLocked() {
        val tmp = File(catalogFile.parentFile, "${catalogFile.name}.tmp")
        tmp.writeText(ScreenLoopJson.instance.encodeToString(VideoCatalog.serializer(), catalog))
        if (!tmp.renameTo(catalogFile)) {
            tmp.copyTo(catalogFile, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        fun defaultFreeSpaceBytes(dir: File): Long = runCatching {
            StatFs(dir.absolutePath).availableBytes
        }.getOrDefault(0L)

        fun defaultTotalSpaceBytes(dir: File): Long = runCatching {
            StatFs(dir.absolutePath).totalBytes
        }.getOrDefault(0L)

        fun defaultValidateVideo(file: File): Long? {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.absolutePath)
                val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                if (hasVideo != "yes" && hasVideo != "true") {
                    null
                } else {
                    val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    durationStr?.toLongOrNull()?.takeIf { it > 0L } ?: 1L
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
}
