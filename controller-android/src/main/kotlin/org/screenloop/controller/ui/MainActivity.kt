package org.screenloop.controller.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import org.screenloop.controller.ui.theme.ScreenLoopTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: ControllerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        setContent {
            ScreenLoopTheme {
                val savedScreens by viewModel.savedScreens.collectAsState()
                val discoveredTvs by viewModel.discoveredTvs.collectAsState()
                val isScanning by viewModel.isScanning.collectAsState()
                val pairTarget by viewModel.pairTarget.collectAsState()
                val pairing by viewModel.pairing.collectAsState()
                val pairingPin by viewModel.pairingPin.collectAsState()
                val showManualAddressDialog by viewModel.showManualAddressDialog.collectAsState()
                val manualAddress by viewModel.manualAddress.collectAsState()
                val manualAddressError by viewModel.manualAddressError.collectAsState()
                val detailState by viewModel.detailState.collectAsState()
                val uploadState by viewModel.uploadState.collectAsState()

                var pendingUploadUri by remember { mutableStateOf<Uri?>(null) }
                var pendingSideImageSlot by remember { mutableStateOf<String?>(null) }
                var showQrScanner by rememberSaveable { mutableStateOf(false) }
                var showAbout by rememberSaveable { mutableStateOf(false) }

                val videoPickerLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        // Keep read access across WorkManager retries and process restarts.
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        pendingUploadUri = uri
                    }
                }

                val sideImagePickerLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    val slot = pendingSideImageSlot
                    pendingSideImageSlot = null
                    if (uri != null && slot != null) {
                        viewModel.uploadSideImage(uri, slot)
                    }
                }

                val activeDetail = detailState
                if (showQrScanner) {
                    QrScannerScreen(
                        onBack = { showQrScanner = false },
                        onManualEntry = {
                            showQrScanner = false
                            viewModel.onEvent(ScreensFormEvent.ManualAddressDialogOpened)
                        },
                        onScanResult = { raw ->
                            showQrScanner = false
                            viewModel.openPairFromAddressInput(raw)
                        },
                    )
                } else if (showAbout) {
                    AboutScreen(onBack = { showAbout = false })
                } else if (activeDetail != null) {
                    BackHandler { viewModel.closeDetail() }
                    ScreenDetailScreen(
                        state = activeDetail,
                        uploadState = uploadState,
                        onBack = { viewModel.closeDetail() },
                        onRefresh = { viewModel.refreshDetail() },
                        onPickVideo = { videoPickerLauncher.launch(arrayOf("video/*")) },
                        onPlayerAction = { viewModel.sendPlayerAction(it) },
                        onToggleItem = { viewModel.togglePlaylistItem(it) },
                        onMoveItem = { idx, delta -> viewModel.movePlaylistItem(idx, delta) },
                        onDeleteVideo = { viewModel.deleteVideo(it) },
                        onPickSideImage = { slot ->
                            pendingSideImageSlot = slot
                            sideImagePickerLauncher.launch(arrayOf("image/*"))
                        },
                        onDeleteSideImage = { viewModel.deleteSideImage(it) },
                    )
                } else {
                    ScreensScreen(
                        savedScreens = savedScreens,
                        discoveredTvs = discoveredTvs,
                        isScanning = isScanning,
                        pairTarget = pairTarget,
                        pairing = pairing,
                        pairingPin = pairingPin,
                        onEvent = { viewModel.onEvent(it) },
                        onRefreshDiscovery = { viewModel.startDiscovery() },
                        onScanQrClick = { showQrScanner = true },
                        onSelectScreen = { viewModel.selectScreen(it) },
                        onDeleteScreen = { viewModel.removeSavedScreen(it) },
                        onAboutClick = { showAbout = true },
                    )
                }

                if (showManualAddressDialog) {
                    ManualIpDialog(
                        value = manualAddress,
                        errorMessage = manualAddressError,
                        onValueChange = { viewModel.onEvent(ScreensFormEvent.ManualAddressChanged(it)) },
                        onConfirm = { viewModel.onEvent(ScreensFormEvent.ManualAddressSubmitted) },
                        onDismiss = { viewModel.onEvent(ScreensFormEvent.ManualAddressDialogClosed) },
                    )
                }

                pendingUploadUri?.let { uri ->
                    VideoTitlePromptDialog(
                        uri = uri,
                        onDismiss = { pendingUploadUri = null },
                        onConfirm = { chosenUri, title ->
                            viewModel.enqueueVideoUpload(chosenUri, title)
                            pendingUploadUri = null
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onHostStarted()
    }

    override fun onStop() {
        viewModel.onHostStopped()
        super.onStop()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }
    }
}
