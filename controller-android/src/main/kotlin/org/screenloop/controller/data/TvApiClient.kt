package org.screenloop.controller.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.screenloop.shared.ApiErrorResponse
import org.screenloop.shared.DeviceInfoResponse
import org.screenloop.shared.PairRequest
import org.screenloop.shared.PairResponse
import org.screenloop.shared.PlayerStatusResponse
import org.screenloop.shared.PlaylistDocument
import org.screenloop.shared.PlaylistItem
import org.screenloop.shared.ScreenLoopJson
import org.screenloop.shared.ScreenLoopProtocol
import org.screenloop.shared.SideImagesResponse
import org.screenloop.shared.UpdatePlaylistRequest
import org.screenloop.shared.UploadStatusResponse
import org.screenloop.shared.VideoListResponse
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

class ApiException(
    val httpCode: Int,
    message: String,
    val errorCode: String? = null,
) : IOException(message)

/**
 * OkHttp client communicating with an Android TV ScreenLoopServer over LAN.
 */
class TvApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val binaryMediaType = "application/octet-stream".toMediaType()

    suspend fun getInfo(host: String, port: Int): DeviceInfoResponse = withContext(Dispatchers.IO) {
        val url = "${ScreenLoopProtocol.formatEndpointUrl(host, port)}/api/info"
        val request = Request.Builder().url(url).get().build()
        executeJson(request, DeviceInfoResponse.serializer())
    }

    suspend fun pair(host: String, port: Int, pin: String, myDeviceName: String): PairResponse =
        withContext(Dispatchers.IO) {
            val url = "${ScreenLoopProtocol.formatEndpointUrl(host, port)}/api/pair"
            val body = ScreenLoopJson.instance
                .encodeToString(PairRequest.serializer(), PairRequest(pin = pin, deviceName = myDeviceName))
                .toRequestBody(jsonMediaType)
            val request = Request.Builder().url(url).post(body).build()
            executeJson(request, PairResponse.serializer())
        }

    suspend fun getVideos(screen: SavedScreen): VideoListResponse = withContext(Dispatchers.IO) {
        val request = authorizedBuilder(screen, "/api/videos").get().build()
        executeJson(request, VideoListResponse.serializer())
    }

    suspend fun getUploadStatus(screen: SavedScreen, videoId: String): UploadStatusResponse =
        withContext(Dispatchers.IO) {
            val request = authorizedBuilder(screen, "/api/videos/$videoId/status").get().build()
            executeJson(request, UploadStatusResponse.serializer())
        }

    suspend fun deleteVideo(screen: SavedScreen, videoId: String) = withContext(Dispatchers.IO) {
        val request = authorizedBuilder(screen, "/api/videos/$videoId").delete().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw parseError(response.code, response.body?.string().orEmpty())
            }
        }
    }

    suspend fun getPlaylist(screen: SavedScreen): PlaylistDocument = withContext(Dispatchers.IO) {
        val request = authorizedBuilder(screen, "/api/playlist").get().build()
        executeJson(request, PlaylistDocument.serializer())
    }

    suspend fun updatePlaylist(screen: SavedScreen, items: List<PlaylistItem>): PlaylistDocument =
        withContext(Dispatchers.IO) {
            val body = ScreenLoopJson.instance
                .encodeToString(UpdatePlaylistRequest.serializer(), UpdatePlaylistRequest(items))
                .toRequestBody(jsonMediaType)
            val request = authorizedBuilder(screen, "/api/playlist").put(body).build()
            executeJson(request, PlaylistDocument.serializer())
        }

    suspend fun getSideImages(screen: SavedScreen): SideImagesResponse = withContext(Dispatchers.IO) {
        val request = authorizedBuilder(screen, "/api/side-images").get().build()
        executeJson(request, SideImagesResponse.serializer())
    }

    suspend fun uploadSideImage(
        screen: SavedScreen,
        slot: String,
        bytes: ByteArray,
    ): SideImagesResponse = withContext(Dispatchers.IO) {
        val body = bytes.toRequestBody(binaryMediaType)
        val request = authorizedBuilder(screen, "/api/side-images/$slot").put(body).build()
        executeJson(request, SideImagesResponse.serializer())
    }

    suspend fun deleteSideImage(screen: SavedScreen, slot: String): SideImagesResponse =
        withContext(Dispatchers.IO) {
            val request = authorizedBuilder(screen, "/api/side-images/$slot").delete().build()
            executeJson(request, SideImagesResponse.serializer())
        }

    suspend fun getPlayerStatus(screen: SavedScreen): PlayerStatusResponse = withContext(Dispatchers.IO) {
        val request = authorizedBuilder(screen, "/api/player/status").get().build()
        executeJson(request, PlayerStatusResponse.serializer())
    }

    suspend fun sendPlayerAction(screen: SavedScreen, action: String): PlayerStatusResponse =
        withContext(Dispatchers.IO) {
            val emptyBody = ByteArray(0).toRequestBody(null)
            val request = authorizedBuilder(screen, "/api/player/$action").post(emptyBody).build()
            executeJson(request, PlayerStatusResponse.serializer())
        }

    /**
     * Revoca en la TV el token de este teléfono. Si la TV no está accesible,
     * el controlador igualmente olvida la pantalla en local.
     */
    suspend fun unpair(screen: SavedScreen) = withContext(Dispatchers.IO) {
        val client = httpClient.newBuilder()
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
        val emptyBody = ByteArray(0).toRequestBody(null)
        val request = authorizedBuilder(screen, "/api/unpair").post(emptyBody).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw parseError(response.code, response.body?.string().orEmpty())
            }
        }
    }

    /**
     * Streams a video in resumable 4 MiB chunks. Queries `/api/videos/{id}/status` first
     * so interrupted uploads continue from the last persisted byte on the TV.
     */
    suspend fun uploadVideoChunked(
        screen: SavedScreen,
        videoId: String,
        fileName: String,
        title: String,
        totalSize: Long,
        sha256: String,
        openStreamAtOffset: (Long) -> InputStream,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): UploadStatusResponse = withContext(Dispatchers.IO) {
        val initialStatus = getUploadStatus(screen, videoId)
        if (initialStatus.completed) return@withContext initialStatus
        var offset = initialStatus.receivedBytes.coerceIn(0L, totalSize)

        onProgress(offset, totalSize)

        var lastResponse: UploadStatusResponse? = null
        while (offset < totalSize) {
            val chunkSize = minOf(ScreenLoopProtocol.CHUNK_SIZE_BYTES.toLong(), totalSize - offset)
            val isLastChunk = (offset + chunkSize) >= totalSize

            val body = object : RequestBody() {
                override fun contentType() = binaryMediaType
                override fun contentLength(): Long = chunkSize
                override fun writeTo(sink: BufferedSink) {
                    openStreamAtOffset(offset).use { stream ->
                        val buffer = ByteArray(64 * 1024)
                        var remaining = chunkSize
                        while (remaining > 0L) {
                            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                            val read = stream.read(buffer, 0, toRead)
                            if (read <= 0) break
                            sink.write(buffer, 0, read)
                            remaining -= read
                        }
                    }
                }
            }

            val reqBuilder = authorizedBuilder(screen, "/api/videos/$videoId")
                .put(body)
                .header(ScreenLoopProtocol.HEADER_UPLOAD_OFFSET, offset.toString())
                .header(ScreenLoopProtocol.HEADER_TOTAL_SIZE, totalSize.toString())
                .header(ScreenLoopProtocol.HEADER_FILE_NAME, ScreenLoopProtocol.encodeHeaderValue(fileName))
                .header(ScreenLoopProtocol.HEADER_VIDEO_TITLE, ScreenLoopProtocol.encodeHeaderValue(title))

            if (isLastChunk) {
                reqBuilder.header(ScreenLoopProtocol.HEADER_FILE_SHA256, sha256)
            }

            val status = executeJson(reqBuilder.build(), UploadStatusResponse.serializer())
            lastResponse = status
            val nextOffset = if (status.completed) totalSize else status.receivedBytes
            if (!status.completed && nextOffset <= offset) {
                throw IOException(
                    "El servidor no confirmó progreso en la subida (offset=$offset, recibido=${status.receivedBytes})",
                )
            }
            offset = nextOffset
            onProgress(offset, totalSize)
        }

        lastResponse ?: getUploadStatus(screen, videoId)
    }

    private fun authorizedBuilder(screen: SavedScreen, path: String): Request.Builder {
        val baseUrl = ScreenLoopProtocol.formatEndpointUrl(screen.host, screen.port)
        return Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", "Bearer ${screen.token}")
    }

    private fun <T> executeJson(request: Request, serializer: KSerializer<T>): T {
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw parseError(response.code, raw)
            }
            return ScreenLoopJson.instance.decodeFromString(serializer, raw)
        }
    }

    private fun parseError(code: Int, rawBody: String): ApiException {
        val parsed = runCatching {
            ScreenLoopJson.instance.decodeFromString(ApiErrorResponse.serializer(), rawBody)
        }.getOrNull()
        val message = parsed?.error ?: rawBody.ifBlank { "HTTP $code" }
        return ApiException(code, message, parsed?.code)
    }
}
