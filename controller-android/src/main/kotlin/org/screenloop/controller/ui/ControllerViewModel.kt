package org.screenloop.controller.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.screenloop.controller.data.DiscoveredTv
import org.screenloop.controller.data.NsdDiscoveryManager
import org.screenloop.controller.data.SavedScreen
import org.screenloop.controller.data.ScreenRepository
import org.screenloop.controller.data.TvApiClient
import org.screenloop.controller.upload.VideoUploadWorker
import org.screenloop.shared.DeviceInfoResponse
import org.screenloop.shared.PlayerStatusResponse
import org.screenloop.shared.PlaylistItem
import org.screenloop.shared.ScreenLoopProtocol
import java.util.UUID
import javax.inject.Inject

data class PairTarget(
    val host: String,
    val port: Int,
    val label: String,
)

data class UploadProgressUi(
    val title: String,
    val percent: Int,
    val isRunning: Boolean,
    val error: String? = null,
)

data class ScreenDetailUiState(
    val screen: SavedScreen,
    val info: DeviceInfoResponse? = null,
    val playerStatus: PlayerStatusResponse? = null,
    val playlistItems: List<PlaylistItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

/**
 * Estado y acciones de la pantalla de control.
 *
 * Hilt inyecta los repositorios y el cliente de la API desde `di/AppModule`, así
 * que el ViewModel ya no depende de la clase Application.
 */
@HiltViewModel
class ControllerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val screenRepository: ScreenRepository,
    private val nsdDiscoveryManager: NsdDiscoveryManager,
    private val apiClient: TvApiClient,
) : ViewModel() {

    private val workManager = WorkManager.getInstance(context)

    val savedScreens: StateFlow<List<SavedScreen>> = screenRepository.screens
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val discoveredTvs: StateFlow<List<DiscoveredTv>> = nsdDiscoveryManager.discovered
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isScanning: StateFlow<Boolean> = nsdDiscoveryManager.isScanning
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _pairTarget = MutableStateFlow<PairTarget?>(null)
    val pairTarget: StateFlow<PairTarget?> = _pairTarget.asStateFlow()

    private val _pairingError = MutableStateFlow<String?>(null)
    val pairingError: StateFlow<String?> = _pairingError.asStateFlow()

    private val _isPairing = MutableStateFlow(false)
    val isPairing: StateFlow<Boolean> = _isPairing.asStateFlow()

    private val _detailState = MutableStateFlow<ScreenDetailUiState?>(null)
    val detailState: StateFlow<ScreenDetailUiState?> = _detailState.asStateFlow()

    private val _uploadState = MutableStateFlow<UploadProgressUi?>(null)
    val uploadState: StateFlow<UploadProgressUi?> = _uploadState.asStateFlow()

    private var uploadObserverJob: Job? = null
    private val latestUploadWorkIds = mutableMapOf<String, UUID>()
    private val uploadTitles = mutableMapOf<UUID, String>()
    private var lastHandledWorkId: UUID? = null
    private var lastHandledWorkState: WorkInfo.State? = null

    fun startDiscovery() = nsdDiscoveryManager.startDiscovery()

    fun stopDiscovery() = nsdDiscoveryManager.stopDiscovery()

    fun openPairDialog(host: String, port: Int, label: String) {
        _pairingError.value = null
        _pairTarget.value = PairTarget(host = host, port = port, label = label)
    }

    fun openPairFromAddressInput(rawInput: String): Boolean {
        val parsed = ScreenLoopProtocol.parseEndpoint(rawInput) ?: return false
        openPairDialog(parsed.host, parsed.port, "${parsed.host}:${parsed.port}")
        return true
    }

    fun dismissPairDialog() {
        _pairTarget.value = null
        _pairingError.value = null
    }

    fun submitPairing(pin: String) {
        val target = _pairTarget.value ?: return
        viewModelScope.launch {
            _isPairing.value = true
            _pairingError.value = null
            try {
                val myDevice = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                val res = apiClient.pair(
                    host = target.host,
                    port = target.port,
                    pin = pin.trim(),
                    myDeviceName = myDevice,
                )
                val saved = SavedScreen(
                    deviceId = res.deviceId,
                    name = res.deviceName,
                    host = target.host,
                    port = target.port,
                    token = res.token,
                )
                screenRepository.upsertScreen(saved)
                _pairTarget.value = null
                selectScreen(saved)
            } catch (e: Exception) {
                _pairingError.value = e.message ?: "No se pudo vincular con la TV"
            } finally {
                _isPairing.value = false
            }
        }
    }

    fun selectScreen(screen: SavedScreen) {
        _detailState.value = ScreenDetailUiState(screen = screen, isLoading = true)
        observeUploadsForScreen(screen.deviceId)
        refreshDetail()
    }

    fun closeDetail() {
        uploadObserverJob?.cancel()
        _detailState.value = null
        _uploadState.value = null
    }

    fun removeSavedScreen(deviceId: String) {
        screenRepository.removeScreen(deviceId)
        if (_detailState.value?.screen?.deviceId == deviceId) {
            closeDetail()
        }
    }

    fun refreshDetail() {
        val current = _detailState.value ?: return
        viewModelScope.launch {
            _detailState.value = current.copy(isLoading = true, error = null)
            try {
                val info = apiClient.getInfo(current.screen.host, current.screen.port)
                val playlist = apiClient.getPlaylist(current.screen)
                val status = apiClient.getPlayerStatus(current.screen)
                val updatedScreen = current.screen.copy(
                    name = info.deviceName,
                    lastConnectedEpochMs = System.currentTimeMillis(),
                )
                screenRepository.upsertScreen(updatedScreen)
                _detailState.value = ScreenDetailUiState(
                    screen = updatedScreen,
                    info = info,
                    playerStatus = status,
                    playlistItems = playlist.items,
                    isLoading = false,
                )
            } catch (e: Exception) {
                _detailState.value = current.copy(
                    isLoading = false,
                    error = e.message ?: "Sin conexión con ${current.screen.name}",
                )
            }
        }
    }

    fun sendPlayerAction(action: String) {
        val current = _detailState.value ?: return
        viewModelScope.launch {
            try {
                val status = apiClient.sendPlayerAction(current.screen, action)
                _detailState.value = _detailState.value?.copy(playerStatus = status, error = null)
            } catch (e: Exception) {
                _detailState.value = _detailState.value?.copy(error = e.message)
            }
        }
    }

    fun togglePlaylistItem(itemId: String) {
        val current = _detailState.value ?: return
        val nextItems = current.playlistItems.map {
            if (it.id == itemId) it.copy(enabled = !it.enabled) else it
        }
        pushPlaylistUpdate(nextItems)
    }

    fun movePlaylistItem(index: Int, delta: Int) {
        val current = _detailState.value ?: return
        val targetIdx = index + delta
        if (index !in current.playlistItems.indices || targetIdx !in current.playlistItems.indices) return
        val mutable = current.playlistItems.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(targetIdx, moved)
        pushPlaylistUpdate(mutable)
    }

    fun deleteVideo(videoId: String) {
        val current = _detailState.value ?: return
        viewModelScope.launch {
            try {
                apiClient.deleteVideo(current.screen, videoId)
                refreshDetail()
            } catch (e: Exception) {
                _detailState.value = _detailState.value?.copy(error = e.message)
            }
        }
    }

    fun enqueueVideoUpload(uri: Uri, title: String) {
        val screen = _detailState.value?.screen ?: return
        val tag = uploadTag(screen.deviceId)
        val videoId = UUID.randomUUID().toString().replace("-", "").take(12)
        val cleanTitle = title.trim().ifBlank { "Video" }
        val request = OneTimeWorkRequestBuilder<VideoUploadWorker>()
            .setInputData(
                VideoUploadWorker.buildInputData(
                    screenId = screen.deviceId,
                    videoUri = uri,
                    title = title,
                    videoId = videoId,
                ),
            )
            .addTag(tag)
            .build()

        latestUploadWorkIds[screen.deviceId] = request.id
        uploadTitles[request.id] = cleanTitle
        lastHandledWorkId = null
        lastHandledWorkState = null
        _uploadState.value = UploadProgressUi(
            title = cleanTitle,
            percent = 0,
            isRunning = true,
        )

        // Each upload is its own work item; a previous finished upload must never
        // block or replace the next one.
        workManager.enqueue(request)
    }

    private fun pushPlaylistUpdate(items: List<PlaylistItem>) {
        val current = _detailState.value ?: return
        _detailState.value = current.copy(playlistItems = items)
        viewModelScope.launch {
            try {
                val updated = apiClient.updatePlaylist(current.screen, items)
                _detailState.value = _detailState.value?.copy(
                    playlistItems = updated.items,
                    error = null,
                )
            } catch (e: Exception) {
                _detailState.value = _detailState.value?.copy(error = e.message)
            }
        }
    }

    private fun observeUploadsForScreen(deviceId: String) {
        uploadObserverJob?.cancel()
        uploadObserverJob = viewModelScope.launch {
            workManager.getWorkInfosByTagFlow(uploadTag(deviceId)).collect { infos ->
                if (infos.isEmpty()) return@collect
                val trackedId = latestUploadWorkIds[deviceId]
                val latest = if (trackedId != null) {
                    // Ignore emissions from older work until the new request is persisted.
                    infos.firstOrNull { it.id == trackedId } ?: return@collect
                } else {
                    infos.firstOrNull {
                        it.state == WorkInfo.State.RUNNING ||
                            it.state == WorkInfo.State.ENQUEUED ||
                            it.state == WorkInfo.State.BLOCKED
                    } ?: infos.lastOrNull() ?: return@collect
                }

                val work = latest
                when (work.state) {
                    WorkInfo.State.RUNNING,
                    WorkInfo.State.ENQUEUED,
                    WorkInfo.State.BLOCKED -> {
                        val pct = work.progress.getInt(VideoUploadWorker.KEY_PROGRESS, 0)
                        val title = work.progress.getString(VideoUploadWorker.KEY_VIDEO_TITLE)
                            ?: uploadTitles[work.id]
                            ?: "Video"
                        _uploadState.value = UploadProgressUi(
                            title = title,
                            percent = pct,
                            isRunning = true,
                        )
                    }

                    WorkInfo.State.SUCCEEDED -> {
                        _uploadState.value = null
                        if (lastHandledWorkId != work.id || lastHandledWorkState != work.state) {
                            lastHandledWorkId = work.id
                            lastHandledWorkState = work.state
                            refreshDetail()
                        }
                    }

                    WorkInfo.State.FAILED -> {
                        if (lastHandledWorkId != work.id || lastHandledWorkState != work.state) {
                            lastHandledWorkId = work.id
                            lastHandledWorkState = work.state
                            val err = work.outputData.getString(VideoUploadWorker.KEY_ERROR)
                                ?: "Error al subir"
                            _uploadState.value = UploadProgressUi(
                                title = uploadTitles[work.id] ?: "Subida fallida",
                                percent = 0,
                                isRunning = false,
                                error = "No se pudo subir el video: $err",
                            )
                        }
                    }

                    WorkInfo.State.CANCELLED -> {
                        if (lastHandledWorkId != work.id || lastHandledWorkState != work.state) {
                            lastHandledWorkId = work.id
                            lastHandledWorkState = work.state
                            _uploadState.value = UploadProgressUi(
                                title = uploadTitles[work.id] ?: "Subida cancelada",
                                percent = 0,
                                isRunning = false,
                                error = "La subida fue cancelada",
                            )
                        }
                    }
                }
            }
        }
    }

    private fun uploadTag(deviceId: String) = "upload_screen_$deviceId"
}
