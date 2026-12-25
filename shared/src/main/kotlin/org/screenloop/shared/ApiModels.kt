package org.screenloop.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object ScreenLoopJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
}

@Serializable
data class DeviceInfoResponse(
    val deviceId: String,
    val deviceName: String,
    val appVersion: String,
    val freeSpaceBytes: Long,
    val totalSpaceBytes: Long,
    val isPlaying: Boolean,
    val currentVideoTitle: String? = null,
    val playlistCount: Int,
    val uptimeSeconds: Long,
)

@Serializable
data class PairRequest(
    val pin: String,
    val deviceName: String,
)

@Serializable
data class PairResponse(
    val token: String,
    val deviceId: String,
    val deviceName: String,
)

@Serializable
data class VideoItem(
    val id: String,
    val fileName: String,
    val title: String,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val sha256: String,
    val addedAtEpochMs: Long,
)

@Serializable
data class VideoListResponse(
    val videos: List<VideoItem>,
)

@Serializable
data class UploadStatusResponse(
    val videoId: String,
    val receivedBytes: Long,
    val totalBytes: Long,
    val completed: Boolean,
    val sha256Verified: Boolean = false,
    val video: VideoItem? = null,
)

@Serializable
data class PlaylistItem(
    val id: String,
    val file: String,
    val title: String,
    val enabled: Boolean = true,
)

@Serializable
data class PlaylistDocument(
    val version: Long = 1L,
    val items: List<PlaylistItem> = emptyList(),
)

@Serializable
data class UpdatePlaylistRequest(
    val items: List<PlaylistItem>,
)

@Serializable
data class PlayerStatusResponse(
    val isPlaying: Boolean,
    val currentItemId: String? = null,
    val currentTitle: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastError: String? = null,
)

@Serializable
data class SideImageState(
    val configured: Boolean = false,
    val sizeBytes: Long = 0L,
)

@Serializable
data class SideImagesResponse(
    val left: SideImageState = SideImageState(),
    val right: SideImageState = SideImageState(),
)

@Serializable
data class ApiErrorResponse(
    val error: String,
    val code: String = "BAD_REQUEST",
)
