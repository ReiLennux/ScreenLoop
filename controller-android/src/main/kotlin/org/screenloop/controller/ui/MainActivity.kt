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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private val viewModel: ControllerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val savedScreens by viewModel.savedScreens.collectAsState()
                val discoveredTvs by viewModel.discoveredTvs.collectAsState()
                val isScanning by viewModel.isScanning.collectAsState()
                val pairTarget by viewModel.pairTarget.collectAsState()
                val pairingError by viewModel.pairingError.collectAsState()
                val isPairing by viewModel.isPairing.collectAsState()
                val detailState by viewModel.detailState.collectAsState()
                val uploadState by viewModel.uploadState.collectAsState()

                var pendingUploadUri by remember { mutableStateOf<Uri?>(null) }
                var showQrScanner by rememberSaveable { mutableStateOf(false) }
                var showManualEntry by remember { mutableStateOf(false) }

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

                val activeDetail = detailState
                if (showQrScanner) {
                    QrScannerScreen(
                        onBack = { showQrScanner = false },
                        onManualEntry = {
                            showQrScanner = false
                            showManualEntry = true
                        },
                        onScanResult = { raw ->
                            showQrScanner = false
                            viewModel.openPairFromAddressInput(raw)
                        },
                    )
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
                    )
                } else {
                    ScreensScreen(
                        savedScreens = savedScreens,
                        discoveredTvs = discoveredTvs,
                        isScanning = isScanning,
                        pairTarget = pairTarget,
                        pairingError = pairingError,
                        isPairing = isPairing,
                        onRefreshDiscovery = { viewModel.startDiscovery() },
                        onScanQrClick = { showQrScanner = true },
                        onManualAddressSubmit = { viewModel.openPairFromAddressInput(it) },
                        onOpenPair = { host, port, label -> viewModel.openPairDialog(host, port, label) },
                        onDismissPair = { viewModel.dismissPairDialog() },
                        onSubmitPin = { viewModel.submitPairing(it) },
                        onSelectScreen = { viewModel.selectScreen(it) },
                        onDeleteScreen = { viewModel.removeSavedScreen(it) },
                    )
                }

                if (showManualEntry) {
                    ManualIpDialog(
                        onDismiss = { showManualEntry = false },
                        onConfirm = { input ->
                            val accepted = viewModel.openPairFromAddressInput(input)
                            if (accepted) {
                                showManualEntry = false
                            }
                            accepted
                        },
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
        viewModel.startDiscovery()
    }

    override fun onStop() {
        viewModel.stopDiscovery()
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
