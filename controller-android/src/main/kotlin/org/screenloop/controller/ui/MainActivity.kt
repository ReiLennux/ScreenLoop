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
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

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

                val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
                    val raw = result.contents ?: return@rememberLauncherForActivityResult
                    viewModel.openPairFromAddressInput(raw)
                }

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
                if (activeDetail != null) {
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
                        onScanQrClick = {
                            val opts = ScanOptions().apply {
                                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                setPrompt("Escanea el código QR de la Fire TV")
                                setBeepEnabled(false)
                                setOrientationLocked(true)
                            }
                            qrLauncher.launch(opts)
                        },
                        onManualAddressSubmit = { viewModel.openPairFromAddressInput(it) },
                        onOpenPair = { host, port, label -> viewModel.openPairDialog(host, port, label) },
                        onDismissPair = { viewModel.dismissPairDialog() },
                        onSubmitPin = { viewModel.submitPairing(it) },
                        onSelectScreen = { viewModel.selectScreen(it) },
                        onDeleteScreen = { viewModel.removeSavedScreen(it) },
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
