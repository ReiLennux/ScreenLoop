package org.screenloop.player.server

import android.content.Context
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import org.screenloop.player.BuildConfig
import org.screenloop.player.R
import org.screenloop.player.data.AmbientColorExtractor
import org.screenloop.player.data.AppLogger
import org.screenloop.player.data.ChunkWriteResult
import org.screenloop.player.data.DeviceConfigStore
import org.screenloop.player.data.MediaStorageManager
import org.screenloop.player.data.PairAttemptResult
import org.screenloop.player.data.PlaylistRepository
import org.screenloop.player.playback.PlayerController
import org.screenloop.shared.ApiErrorResponse
import org.screenloop.shared.DeviceInfoResponse
import org.screenloop.shared.PairRequest
import org.screenloop.shared.PairResponse
import org.screenloop.shared.ScreenLoopJson
import org.screenloop.shared.ScreenLoopProtocol
import org.screenloop.shared.UpdatePlaylistRequest
import org.screenloop.shared.VideoListResponse

/**
 * Embedded Ktor CIO HTTP server exposing the local-network REST API for pairing,
 * resumable chunked video uploads, playlist updates, and remote playback controls.
 */
class ScreenLoopServer(
    private val context: Context,
    private val port: Int = ScreenLoopProtocol.DEFAULT_PORT,
    private val configStore: DeviceConfigStore,
    private val storageManager: MediaStorageManager,
    private val playlistRepository: PlaylistRepository,
    private val playerController: PlayerController,
    private val ambientColorExtractor: AmbientColorExtractor,
    private val logger: AppLogger,
) {
    private var server: EmbeddedServer<*, *>? = null
    private val startedAtMs = System.currentTimeMillis()

    fun start() {
        if (server != null) return
        server = embeddedServer(CIO, host = "0.0.0.0", port = port) {
            install(ContentNegotiation) {
                json(ScreenLoopJson.instance)
            }
            install(StatusPages) {
                exception<Throwable> { call, cause ->
                    logger.error("HTTP", "Unhandled server error", cause)
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        ApiErrorResponse(
                            error = cause.message
                                ?: context.getString(R.string.server_internal_error),
                            code = "INTERNAL_ERROR",
                        ),
                    )
                }
            }

            routing {
                get("/api/info") {
                    val status = playerController.currentStatus()
                    val playlist = playlistRepository.getCurrent()
                    call.respond(
                        DeviceInfoResponse(
                            deviceId = configStore.deviceId,
                            deviceName = configStore.deviceName.value,
                            appVersion = BuildConfig.VERSION_NAME,
                            freeSpaceBytes = storageManager.getFreeSpaceBytes(),
                            totalSpaceBytes = storageManager.getTotalSpaceBytes(),
                            isPlaying = status.isPlaying,
                            currentVideoTitle = status.currentTitle,
                            playlistCount = playlist.items.size,
                            uptimeSeconds = (System.currentTimeMillis() - startedAtMs) / 1000L,
                        ),
                    )
                }

                post("/api/pair") {
                    val req = call.receive<PairRequest>()
                    when (val result = configStore.attemptPair(req.pin, req.deviceName)) {
                        is PairAttemptResult.Success -> {
                            logger.info("Auth", "Paired controller '${result.client.deviceName}'")
                            call.respond(
                                PairResponse(
                                    token = result.client.token,
                                    deviceId = configStore.deviceId,
                                    deviceName = configStore.deviceName.value,
                                ),
                            )
                        }

                        is PairAttemptResult.InvalidPin -> {
                            logger.warn("Auth", "Invalid PIN attempt from '${req.deviceName}'")
                            call.respond(
                                HttpStatusCode.Unauthorized,
                                ApiErrorResponse(
                                    error = context.getString(
                                        R.string.server_pin_incorrect,
                                        result.remainingAttempts,
                                    ),
                                    code = "INVALID_PIN",
                                ),
                            )
                        }

                        is PairAttemptResult.LockedOut -> {
                            logger.warn("Auth", "Pairing locked out for ${result.retryAfterSeconds}s")
                            call.respond(
                                HttpStatusCode.TooManyRequests,
                                ApiErrorResponse(
                                    error = context.getString(
                                        R.string.server_pin_locked,
                                        result.retryAfterSeconds,
                                    ),
                                    code = "PIN_LOCKED",
                                ),
                            )
                        }
                    }
                }

                get("/api/videos") {
                    if (!call.requireAuthorized()) return@get
                    call.respond(VideoListResponse(videos = storageManager.listVideos()))
                }

                get("/api/videos/{id}/status") {
                    if (!call.requireAuthorized()) return@get
                    val id = call.parameters["id"].orEmpty()
                    call.respond(storageManager.getUploadStatus(id))
                }

                put("/api/videos/{id}") {
                    if (!call.requireAuthorized()) return@put
                    val id = call.parameters["id"].orEmpty()
                    val offset = call.request.header(ScreenLoopProtocol.HEADER_UPLOAD_OFFSET)?.toLongOrNull() ?: 0L
                    val totalSize = call.request.header(ScreenLoopProtocol.HEADER_TOTAL_SIZE)?.toLongOrNull()
                        ?: call.request.header(HttpHeaders.ContentLength)?.toLongOrNull()
                        ?: 0L
                    val fileName = call.request.header(ScreenLoopProtocol.HEADER_FILE_NAME)
                        ?.let { ScreenLoopProtocol.decodeHeaderValue(it) }
                        ?: "$id.mp4"
                    val title = call.request.header(ScreenLoopProtocol.HEADER_VIDEO_TITLE)
                        ?.let { ScreenLoopProtocol.decodeHeaderValue(it) }
                        ?: fileName
                    val expectedSha256 = call.request.header(ScreenLoopProtocol.HEADER_FILE_SHA256)

                    if (offset == 0L) {
                        logger.info(
                            "Upload",
                            "Iniciando subida id=$id archivo='$fileName' título='$title' total=$totalSize bytes",
                        )
                    }

                    try {
                        when (
                            val result = storageManager.writeChunk(
                                videoId = id,
                                offset = offset,
                                totalSize = totalSize,
                                originalFileName = fileName,
                                title = title,
                                expectedSha256 = expectedSha256,
                                channel = call.receiveChannel(),
                            )
                        ) {
                            is ChunkWriteResult.InProgress -> {
                                call.respond(HttpStatusCode.Accepted, result.status)
                            }

                            is ChunkWriteResult.Completed -> {
                                val video = result.status.video
                                if (video != null) {
                                    playlistRepository.ensureVideoInPlaylist(
                                        videoId = video.id,
                                        fileName = video.fileName,
                                        title = video.title,
                                    )
                                    ambientColorExtractor.schedule(
                                        videoId = video.id,
                                        file = storageManager.resolveVideoFile(video.fileName),
                                    )
                                }
                                logger.info("Upload", "Upload completed for $id ('$title')")
                                call.respond(HttpStatusCode.OK, result.status)
                            }

                            is ChunkWriteResult.Rejected -> {
                                logger.warn(
                                    "Upload",
                                    "Upload rejected for $id ('$title') at offset=$offset total=$totalSize: " +
                                        "HTTP ${result.httpStatus} ${result.code}: ${result.message}",
                                )
                                call.respond(
                                    HttpStatusCode.fromValue(result.httpStatus),
                                    ApiErrorResponse(error = result.message, code = result.code),
                                )
                            }
                        }
                    } catch (e: Exception) {
                        logger.error(
                            "Upload",
                            "Upload failed for $id ('$title') at offset=$offset total=$totalSize",
                            e,
                        )
                        call.respond(
                            HttpStatusCode.InternalServerError,
                            ApiErrorResponse(
                                error = e.message
                                    ?: context.getString(R.string.server_upload_error),
                                code = "UPLOAD_ERROR",
                            ),
                        )
                    }
                }

                delete("/api/videos/{id}") {
                    if (!call.requireAuthorized()) return@delete
                    val id = call.parameters["id"].orEmpty()
                    playlistRepository.removeVideo(id)
                    val deleted = storageManager.deleteVideo(id)
                    ambientColorExtractor.remove(id)
                    if (deleted) {
                        call.respond(HttpStatusCode.OK, mapOf("deleted" to id))
                    } else {
                        call.respond(
                            HttpStatusCode.NotFound,
                            ApiErrorResponse(
                                error = context.getString(R.string.server_video_not_found),
                                code = "NOT_FOUND",
                            ),
                        )
                    }
                }

                get("/api/playlist") {
                    if (!call.requireAuthorized()) return@get
                    call.respond(playlistRepository.getCurrent())
                }

                put("/api/playlist") {
                    if (!call.requireAuthorized()) return@put
                    val req = call.receive<UpdatePlaylistRequest>()
                    val missing = req.items.firstOrNull { !storageManager.resolveVideoFile(it.file).exists() }
                    if (missing != null) {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ApiErrorResponse(
                                error = context.getString(
                                    R.string.server_missing_file,
                                    missing.file,
                                ),
                                code = "MISSING_FILE",
                            ),
                        )
                        return@put
                    }
                    val updated = playlistRepository.replaceItems(req.items)
                    call.respond(updated)
                }

                get("/api/player/status") {
                    if (!call.requireAuthorized()) return@get
                    call.respond(playerController.currentStatus())
                }

                post("/api/unpair") {
                    val token = call.request.header(HttpHeaders.Authorization)
                        ?.removePrefix("Bearer ")
                        ?.trim()
                    if (!call.requireAuthorized()) return@post
                    val revoked = configStore.revokeClientByToken(token)
                    logger.info("Auth", "Controller unpair request (revoked=$revoked)")
                    call.respond(HttpStatusCode.OK, mapOf("revoked" to revoked))
                }

                post("/api/player/{action}") {
                    if (!call.requireAuthorized()) return@post
                    val action = call.parameters["action"].orEmpty()
                    if (action !in setOf(
                            ScreenLoopProtocol.ACTION_PLAY,
                            ScreenLoopProtocol.ACTION_PAUSE,
                            ScreenLoopProtocol.ACTION_NEXT,
                            ScreenLoopProtocol.ACTION_RELOAD,
                        )
                    ) {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ApiErrorResponse(
                                error = context.getString(R.string.server_invalid_action, action),
                                code = "INVALID_ACTION",
                            ),
                        )
                        return@post
                    }
                    val status = playerController.handleAction(action)
                    call.respond(status)
                }
            }
        }.start(wait = false)

        logger.info("HTTP", "Server started on port $port")
    }

    fun stop() {
        server?.stop(gracePeriodMillis = 500L, timeoutMillis = 2000L)
        server = null
        logger.info("HTTP", "Server stopped")
    }

    private suspend fun ApplicationCall.requireAuthorized(): Boolean {
        val auth = request.header(HttpHeaders.Authorization)
        val token = auth?.removePrefix("Bearer ")?.trim()
        if (!configStore.isValidToken(token)) {
            respond(
                HttpStatusCode.Unauthorized,
                ApiErrorResponse(
                    error = context.getString(R.string.server_unauthorized),
                    code = "UNAUTHORIZED",
                ),
            )
            return false
        }
        return true
    }
}
