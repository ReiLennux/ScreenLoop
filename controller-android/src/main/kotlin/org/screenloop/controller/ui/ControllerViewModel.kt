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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.screenloop.controller.R
import org.screenloop.controller.data.DiscoveredTv
import org.screenloop.controller.data.NsdDiscoveryManager
import org.screenloop.controller.data.SavedScreen
import org.screenloop.controller.data.ScreenRepository
import org.screenloop.controller.data.TvApiClient
import org.screenloop.controller.upload.VideoUploadWorker
import org.screenloop.shared.DeviceInfoResponse
import org.screenloop.shared.PlayerStatusResponse
import org.screenloop.shared.PlaylistItem
import org.screenloop.shared.Response
import org.screenloop.shared.ScreenLoopProtocol
import org.screenloop.shared.SideImagesResponse
import java.io.IOException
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
    val status: Response<Unit> = Response.Idle,
    val sideImages: SideImagesResponse = SideImagesResponse(),
    val sideImageBusySlot: String? = null,
    val sideImageError: String? = null,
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
    private val validations: Validations,
) : ViewModel() {

    private val workManager = WorkManager.getInstance(context)

    val savedScreens: StateFlow<List<SavedScreen>> = screenRepository.screens
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val discoveredTvs: StateFlow<List<DiscoveredTv>> = nsdDiscoveryManager.discovered
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isScanning: StateFlow<Boolean> = nsdDiscoveryManager.isScanning
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _showManualAddressDialog = MutableStateFlow(false)
    val showManualAddressDialog: StateFlow<Boolean> = _showManualAddressDialog.asStateFlow()

    private val _manualAddress = MutableStateFlow("")
    val manualAddress: StateFlow<String> = _manualAddress.asStateFlow()

    private val _manualAddressError = MutableStateFlow<String?>(null)
    val manualAddressError: StateFlow<String?> = _manualAddressError.asStateFlow()

    private val _pairTarget = MutableStateFlow<PairTarget?>(null)
    val pairTarget: StateFlow<PairTarget?> = _pairTarget.asStateFlow()

    private val _pairingPin = MutableStateFlow("")
    val pairingPin: StateFlow<String> = _pairingPin.asStateFlow()

    private val _pairing = MutableStateFlow<Response<Unit>>(Response.Idle)
    val pairing: StateFlow<Response<Unit>> = _pairing.asStateFlow()

    private val _detailState = MutableStateFlow<ScreenDetailUiState?>(null)
    val detailState: StateFlow<ScreenDetailUiState?> = _detailState.asStateFlow()

    private val _uploadState = MutableStateFlow<UploadProgressUi?>(null)
    val uploadState: StateFlow<UploadProgressUi?> = _uploadState.asStateFlow()

    private var uploadObserverJob: Job? = null
    private var statusPollJob: Job? = null
    private var playerActionVersion: Long = 0L
    private val playerActionMutex = Mutex()
    private val latestUploadWorkIds = mutableMapOf<String, UUID>()
    private val uploadTitles = mutableMapOf<UUID, String>()
    private var lastHandledWorkId: UUID? = null
    private var lastHandledWorkState: WorkInfo.State? = null

    fun startDiscovery() = nsdDiscoveryManager.startDiscovery()

    fun stopDiscovery() = nsdDiscoveryManager.stopDiscovery()

    /**
     * La Activity avisa al volver a primer plano para reanudar descubrimiento,
     * refrescar la pantalla abierta y reanudar el sondeo de estado del player.
     */
    fun onHostStarted() {
        startDiscovery()
        val current = _detailState.value
        if (current != null) {
            startStatusPolling(current.screen.deviceId)
            refreshDetail(showLoading = false)
        }
    }

    /** Detiene el sondeo mientras la app queda en segundo plano. */
    fun onHostStopped() {
        stopDiscovery()
        stopStatusPolling()
    }

    /**
     * Única puerta de entrada de los formularios de conexión.
     *
     * @param event evento emitido por la UI.
     */
    fun onEvent(event: ScreensFormEvent) {
        when (event) {
            ScreensFormEvent.ManualAddressDialogOpened -> {
                _manualAddress.value = ""
                _manualAddressError.value = null
                _showManualAddressDialog.value = true
            }

            ScreensFormEvent.ManualAddressDialogClosed -> {
                _showManualAddressDialog.value = false
                _manualAddressError.value = null
            }

            is ScreensFormEvent.ManualAddressChanged -> {
                _manualAddress.value = event.value
                _manualAddressError.value = null
            }

            ScreensFormEvent.ManualAddressSubmitted -> submitManualAddress()

            is ScreensFormEvent.PairRequested ->
                openPairDialog(event.host, event.port, event.label)

            is ScreensFormEvent.PinChanged -> {
                _pairingPin.value = event.value
                    .filter { it.isDigit() }
                    .take(Validations.PIN_LENGTH)
                if (_pairing.value is Response.Error) _pairing.value = Response.Idle
            }

            ScreensFormEvent.PinSubmitted -> submitPairing()

            ScreensFormEvent.PairingDismissed -> dismissPairDialog()
        }
    }

    /**
     * Valida la dirección escrita y abre el diálogo de emparejamiento.
     * La dirección inválida deja el mensaje en [manualAddressError].
     */
    private fun submitManualAddress() {
        val result = validations.address(_manualAddress.value)
        if (!result.successful) {
            _manualAddressError.value = result.errorMessage
            return
        }
        val parsed = ScreenLoopProtocol.parseEndpoint(_manualAddress.value) ?: return
        _showManualAddressDialog.value = false
        _manualAddress.value = ""
        openPairDialog(parsed.host, parsed.port, "${parsed.host}:${parsed.port}")
    }

    /**
     * Abre el diálogo de emparejamiento para una dirección ya conocida, por
     * ejemplo la que devuelve el escáner QR.
     *
     * @param rawInput dirección escrita o escaneada.
     * @return `true` si la dirección era válida y se abrió el diálogo.
     */
    fun openPairFromAddressInput(rawInput: String): Boolean {
        if (!validations.address(rawInput).successful) return false
        val parsed = ScreenLoopProtocol.parseEndpoint(rawInput) ?: return false
        openPairDialog(parsed.host, parsed.port, "${parsed.host}:${parsed.port}")
        return true
    }

    private fun openPairDialog(host: String, port: Int, label: String) {
        _pairing.value = Response.Idle
        _pairingPin.value = ""
        _pairTarget.value = PairTarget(host = host, port = port, label = label)
    }

    private fun dismissPairDialog() {
        _pairTarget.value = null
        _pairing.value = Response.Idle
        _pairingPin.value = ""
    }

    /** Valida el PIN y lanza el emparejamiento contra la TV. */
    private fun submitPairing() {
        val target = _pairTarget.value ?: return
        val pinResult = validations.pairingPin(_pairingPin.value)
        if (!pinResult.successful) {
            _pairing.value = Response.Error(pinResult.errorMessage ?: "")
            return
        }
        _pairing.value = Response.Loading
        viewModelScope.launch {
            try {
                val myDevice = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                val res = apiClient.pair(
                    host = target.host,
                    port = target.port,
                    pin = _pairingPin.value.trim(),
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
                _pairingPin.value = ""
                _pairing.value = Response.Success(Unit)
                selectScreen(saved)
            } catch (e: Exception) {
                _pairing.value = Response.Error(
                    message = e.message ?: context.getString(R.string.error_pair_failed),
                    cause = e,
                )
            }
        }
    }

    fun selectScreen(screen: SavedScreen) {
        _detailState.value = ScreenDetailUiState(screen = screen, status = Response.Loading)
        observeUploadsForScreen(screen.deviceId)
        startStatusPolling(screen.deviceId)
        refreshDetail()
    }

    fun closeDetail() {
        uploadObserverJob?.cancel()
        stopStatusPolling()
        _detailState.value = null
        _uploadState.value = null
    }

    fun removeSavedScreen(deviceId: String) {
        val screen = screenRepository.getScreen(deviceId)
        screenRepository.removeScreen(deviceId)
        if (_detailState.value?.screen?.deviceId == deviceId) {
            closeDetail()
        }
        if (screen != null) {
            // La TV conserva el token hasta que se lo revocamos; si falla la red
            // igualmente queda olvidada en el teléfono.
            viewModelScope.launch {
                runCatching { apiClient.unpair(screen) }
            }
        }
    }

    fun refreshDetail(showLoading: Boolean = true) {
        val current = _detailState.value ?: return
        val actionVersionAtStart = playerActionVersion
        if (showLoading) {
            _detailState.value = current.copy(status = Response.Loading)
        }
        viewModelScope.launch {
            try {
                val info = apiClient.getInfo(current.screen.host, current.screen.port)
                val playlist = apiClient.getPlaylist(current.screen)
                val status = apiClient.getPlayerStatus(current.screen)
                val sideImages = runCatching { apiClient.getSideImages(current.screen) }.getOrNull()
                val latest = _detailState.value ?: return@launch
                if (latest.screen.deviceId != current.screen.deviceId) return@launch
                val updatedScreen = latest.screen.copy(
                    name = info.deviceName,
                    lastConnectedEpochMs = System.currentTimeMillis(),
                )
                screenRepository.upsertScreen(updatedScreen)
                _detailState.value = latest.copy(
                    screen = updatedScreen,
                    info = info,
                    playerStatus = if (playerActionVersion == actionVersionAtStart) {
                        status
                    } else {
                        latest.playerStatus
                    },
                    playlistItems = playlist.items,
                    status = Response.Success(Unit),
                    sideImages = sideImages ?: latest.sideImages,
                )
            } catch (e: Exception) {
                val latest = _detailState.value ?: return@launch
                if (latest.screen.deviceId != current.screen.deviceId) return@launch
                _detailState.value = latest.copy(
                    status = Response.Error(
                        message = e.message
                            ?: context.getString(R.string.error_no_connection, current.screen.name),
                        cause = e,
                    ),
                )
            }
        }
    }

    fun sendPlayerAction(action: String) {
        val current = _detailState.value ?: return
        val optimisticPlaying = when (action.lowercase()) {
            ScreenLoopProtocol.ACTION_PLAY -> true
            ScreenLoopProtocol.ACTION_PAUSE -> false
            else -> null
        }
        if (optimisticPlaying != null && current.playerStatus != null) {
            _detailState.value = current.copy(
                playerStatus = current.playerStatus.copy(isPlaying = optimisticPlaying),
            )
        }
        val actionVersion = ++playerActionVersion
        viewModelScope.launch {
            try {
                val status = playerActionMutex.withLock {
                    apiClient.sendPlayerAction(current.screen, action)
                }
                if (actionVersion != playerActionVersion) return@launch
                val latest = _detailState.value ?: return@launch
                if (latest.screen.deviceId != current.screen.deviceId) return@launch
                _detailState.value = latest.copy(
                    playerStatus = status,
                    status = Response.Idle,
                )
            } catch (e: Exception) {
                if (actionVersion != playerActionVersion) return@launch
                val latest = _detailState.value ?: return@launch
                if (latest.screen.deviceId != current.screen.deviceId) return@launch
                _detailState.value = latest.copy(
                    status = Response.Error(
                        e.message ?: context.getString(R.string.error_command_failed),
                        e,
                    ),
                )
                if (optimisticPlaying != null) {
                    val refreshed = runCatching {
                        apiClient.getPlayerStatus(current.screen)
                    }.getOrNull()
                    if (refreshed != null && actionVersion == playerActionVersion) {
                        val after = _detailState.value ?: return@launch
                        if (after.screen.deviceId == current.screen.deviceId) {
                            _detailState.value = after.copy(playerStatus = refreshed)
                        }
                    }
                }
            }
        }
    }

    private fun startStatusPolling(deviceId: String) {
        statusPollJob?.cancel()
        statusPollJob = viewModelScope.launch {
            while (true) {
                delay(STATUS_POLL_INTERVAL_MS)
                val current = _detailState.value ?: return@launch
                if (current.screen.deviceId != deviceId) return@launch
                val versionAtStart = playerActionVersion
                try {
                    val status = apiClient.getPlayerStatus(current.screen)
                    val latest = _detailState.value ?: return@launch
                    if (latest.screen.deviceId != deviceId) return@launch
                    if (playerActionVersion == versionAtStart) {
                        _detailState.value = latest.copy(playerStatus = status)
                    }
                } catch (_: Exception) {
                    // El sondeo es best-effort; las acciones muestran sus errores.
                }
            }
        }
    }

    private fun stopStatusPolling() {
        statusPollJob?.cancel()
        statusPollJob = null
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
                _detailState.value = _detailState.value?.copy(
                    status = Response.Error(
                        e.message ?: context.getString(R.string.error_delete_video_failed),
                        e,
                    ),
                )
            }
        }
    }

    fun uploadSideImage(uri: Uri, slot: String) {
        val current = _detailState.value ?: return
        if (current.sideImageBusySlot != null) return
        val screen = current.screen
        _detailState.value = current.copy(
            sideImageBusySlot = slot,
            sideImageError = null,
        )
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IOException(context.getString(R.string.error_side_image_open))
                }
                val updated = apiClient.uploadSideImage(screen, slot, bytes)
                val latest = _detailState.value ?: return@launch
                if (latest.screen.deviceId != screen.deviceId) return@launch
                _detailState.value = latest.copy(
                    sideImages = updated,
                    sideImageBusySlot = null,
                    sideImageError = null,
                )
            } catch (e: Exception) {
                val latest = _detailState.value ?: return@launch
                if (latest.screen.deviceId != screen.deviceId) return@launch
                _detailState.value = latest.copy(
                    sideImageBusySlot = null,
                    sideImageError = context.getString(
                        R.string.error_side_image_update,
                        e.message ?: context.getString(R.string.upload_error_network),
                    ),
                )
            }
        }
    }

    fun deleteSideImage(slot: String) {
        val current = _detailState.value ?: return
        if (current.sideImageBusySlot != null) return
        val screen = current.screen
        _detailState.value = current.copy(
            sideImageBusySlot = slot,
            sideImageError = null,
        )
        viewModelScope.launch {
            try {
                val updated = apiClient.deleteSideImage(screen, slot)
                val latest = _detailState.value ?: return@launch
                if (latest.screen.deviceId != screen.deviceId) return@launch
                _detailState.value = latest.copy(
                    sideImages = updated,
                    sideImageBusySlot = null,
                    sideImageError = null,
                )
            } catch (e: Exception) {
                val latest = _detailState.value ?: return@launch
                if (latest.screen.deviceId != screen.deviceId) return@launch
                _detailState.value = latest.copy(
                    sideImageBusySlot = null,
                    sideImageError = context.getString(
                        R.string.error_side_image_update,
                        e.message ?: context.getString(R.string.upload_error_network),
                    ),
                )
            }
        }
    }

    fun enqueueVideoUpload(uri: Uri, title: String) {
        val screen = _detailState.value?.screen ?: return
        val tag = uploadTag(screen.deviceId)
        val videoId = UUID.randomUUID().toString().replace("-", "").take(12)
        val cleanTitle = title.trim().ifBlank { context.getString(R.string.default_video_title) }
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
                    status = Response.Idle,
                )
            } catch (e: Exception) {
                _detailState.value = _detailState.value?.copy(
                    status = Response.Error(
                        e.message ?: context.getString(R.string.error_update_playlist_failed),
                        e,
                    ),
                )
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
                            ?: context.getString(R.string.default_video_title)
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
                                ?: context.getString(R.string.upload_title_error)
                            _uploadState.value = UploadProgressUi(
                                title = uploadTitles[work.id]
                                    ?: context.getString(R.string.upload_title_failed),
                                percent = 0,
                                isRunning = false,
                                error = context.getString(R.string.upload_error_failed, err),
                            )
                        }
                    }

                    WorkInfo.State.CANCELLED -> {
                        if (lastHandledWorkId != work.id || lastHandledWorkState != work.state) {
                            lastHandledWorkId = work.id
                            lastHandledWorkState = work.state
                            _uploadState.value = UploadProgressUi(
                                title = uploadTitles[work.id]
                                    ?: context.getString(R.string.upload_title_cancelled),
                                percent = 0,
                                isRunning = false,
                                error = context.getString(R.string.upload_error_cancelled),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun uploadTag(deviceId: String) = "upload_screen_$deviceId"

    private companion object {
        const val STATUS_POLL_INTERVAL_MS = 2_000L
    }
}
