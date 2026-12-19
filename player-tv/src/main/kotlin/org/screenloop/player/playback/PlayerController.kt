package org.screenloop.player.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.screenloop.player.data.AppLogger
import org.screenloop.player.data.MediaStorageManager
import org.screenloop.player.data.PlaylistRepository
import org.screenloop.shared.PlayerStatusResponse
import org.screenloop.shared.PlaylistDocument
import org.screenloop.shared.PlaylistItem
import org.screenloop.shared.ScreenLoopProtocol

/**
 * Owns the Media3 ExoPlayer instance, keeps playlists looping 24/7, skips broken
 * media items on error, and runs a watchdog to recover from playback stalls.
 */
class PlayerController(
    private val appContext: Context,
    private val playlistRepository: PlaylistRepository,
    private val storageManager: MediaStorageManager,
    private val logger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var player: ExoPlayer? = null
    private var watchdogJob: Job? = null
    private var playlistObserverJob: Job? = null
    private var statusTickerJob: Job? = null

    private var inForeground: Boolean = false
    private var userPaused: Boolean = false
    private var activeItems: List<PlaylistItem> = emptyList()
    private var failedItemIds = mutableSetOf<String>()
    private var lastError: String? = null
    private var stallTicks = 0
    private var lastObservedPositionMs = -1L
    private var lastObservedIndex = -1

    private val _status = MutableStateFlow(PlayerStatusResponse(isPlaying = false))
    val status: StateFlow<PlayerStatusResponse> = _status.asStateFlow()

    private val _videoSize = MutableStateFlow<VideoSize?>(null)
    val videoSize: StateFlow<VideoSize?> = _videoSize.asStateFlow()

    fun start(): ExoPlayer {
        val existing = player
        if (existing != null) return existing

        val exo = ExoPlayer.Builder(appContext).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            playWhenReady = inForeground && !userPaused
            addListener(playerListener)
        }
        player = exo

        playlistObserverJob = scope.launch {
            playlistRepository.playlist.collect { doc ->
                failedItemIds.clear()
                applyPlaylist(doc)
            }
        }

        watchdogJob = scope.launch {
            while (isActive) {
                delay(10_000L)
                runWatchdogCheck()
                publishStatus()
            }
        }

        statusTickerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                if (inForeground) publishStatus()
            }
        }

        logger.info("Player", "ExoPlayer initialized")
        return exo
    }

    fun getPlayer(): ExoPlayer = start()

    fun onForegroundChanged(foreground: Boolean) {
        inForeground = foreground
        val exo = player ?: return
        if (!foreground) {
            stallTicks = 0
            exo.playWhenReady = false
            exo.pause()
            logger.info("Player", "Playback paused (UI backgrounded)")
        } else if (!userPaused && activeItems.isNotEmpty()) {
            exo.playWhenReady = true
            if (exo.playbackState == Player.STATE_IDLE || exo.playbackState == Player.STATE_ENDED) {
                exo.prepare()
            }
            exo.play()
            logger.info("Player", "Playback resumed (UI foreground)")
        }
        publishStatus()
    }

    suspend fun handleAction(action: String): PlayerStatusResponse = withContext(Dispatchers.Main.immediate) {
        val exo = player
        if (exo == null) {
            when (action.lowercase()) {
                ScreenLoopProtocol.ACTION_PLAY, ScreenLoopProtocol.ACTION_RELOAD -> userPaused = false
                ScreenLoopProtocol.ACTION_PAUSE -> userPaused = true
            }
            logger.info("Player", "Remote command '$action' deferred (player UI closed)")
            return@withContext currentStatus()
        }

        when (action.lowercase()) {
            ScreenLoopProtocol.ACTION_PLAY -> {
                userPaused = false
                if (inForeground) {
                    exo.playWhenReady = true
                    if (exo.playbackState == Player.STATE_IDLE && activeItems.isNotEmpty()) {
                        exo.prepare()
                    }
                    exo.play()
                }
                logger.info("Player", "Remote command: play")
            }

            ScreenLoopProtocol.ACTION_PAUSE -> {
                userPaused = true
                exo.playWhenReady = false
                exo.pause()
                logger.info("Player", "Remote command: pause")
            }

            ScreenLoopProtocol.ACTION_NEXT -> {
                if (exo.mediaItemCount > 0) {
                    exo.seekToNextMediaItem()
                    if (inForeground && !userPaused) exo.play()
                }
                logger.info("Player", "Remote command: next")
            }

            ScreenLoopProtocol.ACTION_RELOAD -> {
                failedItemIds.clear()
                lastError = null
                userPaused = false
                applyPlaylist(playlistRepository.getCurrent())
                logger.info("Player", "Remote command: reload")
            }
        }
        publishStatus()
    }

    fun currentStatus(): PlayerStatusResponse = _status.value

    fun release() {
        inForeground = false
        stallTicks = 0
        watchdogJob?.cancel()
        watchdogJob = null
        playlistObserverJob?.cancel()
        playlistObserverJob = null
        statusTickerJob?.cancel()
        statusTickerJob = null
        player?.removeListener(playerListener)
        player?.release()
        player = null
        activeItems = emptyList()
        _videoSize.value = null
        publishStatus()
        logger.info("Player", "ExoPlayer released")
    }

    private fun applyPlaylist(doc: PlaylistDocument) {
        val exo = player ?: return
        val playable = doc.items.filter { item ->
            item.enabled &&
                item.id !in failedItemIds &&
                storageManager.resolveVideoFile(item.file).let { it.exists() && it.length() > 0L }
        }

        activeItems = playable
        if (playable.isEmpty()) {
            exo.stop()
            exo.clearMediaItems()
            publishStatus()
            return
        }

        val mediaItems = playable.map { item ->
            val file = storageManager.resolveVideoFile(item.file)
            MediaItem.Builder()
                .setMediaId(item.id)
                .setUri(Uri.fromFile(file))
                .build()
        }

        val shouldPlay = inForeground && !userPaused
        exo.setMediaItems(mediaItems, /* resetPosition = */ true)
        exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.playWhenReady = shouldPlay
        exo.prepare()
        if (shouldPlay) {
            exo.play()
        }
        stallTicks = 0
        publishStatus()
    }

    private fun runWatchdogCheck() {
        val exo = player ?: return
        if (!inForeground || userPaused || activeItems.isEmpty()) {
            stallTicks = 0
            return
        }

        val state = exo.playbackState
        if (state == Player.STATE_IDLE || state == Player.STATE_ENDED) {
            logger.warn("Watchdog", "Unexpected state $state with ${activeItems.size} items; reloading")
            applyPlaylist(playlistRepository.getCurrent())
            return
        }

        val pos = exo.currentPosition
        val idx = exo.currentMediaItemIndex
        val duration = exo.duration
        // Detect if playback froze at the exact same position for >= 30s (3 ticks * 10s)
        if (pos == lastObservedPositionMs && idx == lastObservedIndex && duration > 0L) {
            stallTicks++
            if (stallTicks >= 3) {
                logger.warn("Watchdog", "Playback stalled at ${pos}ms (index=$idx); recovering")
                stallTicks = 0
                if (exo.mediaItemCount > 1) {
                    exo.seekToNextMediaItem()
                    exo.prepare()
                    exo.play()
                } else {
                    applyPlaylist(playlistRepository.getCurrent())
                }
            }
        } else {
            stallTicks = 0
        }
        lastObservedPositionMs = pos
        lastObservedIndex = idx
    }

    private fun publishStatus(): PlayerStatusResponse {
        val exo = player
        val idx = exo?.currentMediaItemIndex ?: -1
        val currentItem = if (idx in activeItems.indices) activeItems[idx] else null
        // ExoPlayer actualiza playbackInfo de forma asíncrona, pero playWhenReady
        // y userPaused cambian al instante. Basar aquí el estado evita que la
        // respuesta de pause/play devuelva el valor anterior y desincronice el botón.
        val isPlaying = exo != null &&
            inForeground &&
            !userPaused &&
            exo.playWhenReady &&
            exo.playbackState != Player.STATE_IDLE &&
            exo.playbackState != Player.STATE_ENDED
        val next = PlayerStatusResponse(
            isPlaying = isPlaying,
            currentItemId = currentItem?.id,
            currentTitle = currentItem?.title,
            positionMs = exo?.currentPosition?.coerceAtLeast(0L) ?: 0L,
            durationMs = exo?.duration?.takeIf { it > 0L } ?: 0L,
            lastError = lastError,
        )
        _status.value = next
        return next
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            publishStatus()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            stallTicks = 0
            publishStatus()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            publishStatus()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _videoSize.value = videoSize
            logger.info(
                "Player",
                "Video size changed: ${videoSize.width}x${videoSize.height} " +
                    "(ratio=${videoSize.width * videoSize.pixelWidthHeightRatio}/${videoSize.height})",
            )
        }

        override fun onPlayerError(error: PlaybackException) {
            val exo = player ?: return
            val failedIdx = exo.currentMediaItemIndex
            val failedItem = activeItems.getOrNull(failedIdx)
            val msg = "Playback error (${error.errorCodeName}) on '${failedItem?.title ?: "unknown"}': ${error.message}"
            lastError = msg
            logger.error("Player", msg, error)

            if (failedItem != null) {
                failedItemIds.add(failedItem.id)
            }
            // Never stay on a black screen: reload remaining valid items
            applyPlaylist(playlistRepository.getCurrent())
        }
    }
}
