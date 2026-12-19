package org.screenloop.player.ui

import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.screenloop.player.R
import org.screenloop.player.data.AmbientColorRepository
import org.screenloop.player.data.AppLogger
import org.screenloop.player.data.DeviceConfigStore
import org.screenloop.player.data.MediaStorageManager
import org.screenloop.player.data.PairedClient
import org.screenloop.player.data.PlaylistRepository
import org.screenloop.player.data.SideImageFit
import org.screenloop.player.data.SideImageSlot
import org.screenloop.player.data.VideoDisplayMode
import org.screenloop.player.playback.PlayerController
import org.screenloop.player.service.SignageService
import org.screenloop.player.ui.components.TvPinDisplay
import org.screenloop.player.ui.theme.PlayerTheme
import org.screenloop.player.ui.theme.monoTitleMedium
import org.screenloop.shared.ScreenLoopProtocol

/**
 * Fullscreen Fire TV kiosk player activity.
 * Keeps the screen awake 24/7, hides system bars, and opens SettingsOverlay
 * when Menu / OK / Enter is pressed on the remote.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playerController: PlayerController

    @Inject
    lateinit var configStore: DeviceConfigStore

    @Inject
    lateinit var playlistRepository: PlaylistRepository

    @Inject
    lateinit var storageManager: MediaStorageManager

    @Inject
    lateinit var logger: AppLogger

    @Inject
    lateinit var ambientColorRepository: AmbientColorRepository

    private var showSettings by mutableStateOf(false)
    private var playerView: PlayerView? = null

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        SignageService.start(this)
        val player = playerController.start()
        configStore.getOrRefreshActivePin()

        setContent {
            PlayerTheme {
                val deviceName by configStore.deviceName.collectAsState()
                val pinState by configStore.pinState.collectAsState()
                val pairingMode by configStore.pairingMode.collectAsState()
                var pinSecondsLeft by remember(pinState.expiresAtEpochMs) { mutableStateOf(0L) }
                LaunchedEffect(pinState.expiresAtEpochMs) {
                    while (true) {
                        pinSecondsLeft = ((pinState.expiresAtEpochMs - System.currentTimeMillis()) / 1000L)
                            .coerceAtLeast(0L)
                        delay(1000L)
                    }
                }
                val clients by configStore.pairedClients.collectAsState()
                val playlist by playlistRepository.playlist.collectAsState()
                val playerStatus by playerController.status.collectAsState()
                val videoSize by playerController.videoSize.collectAsState()
                val logs by logger.recentLogs.collectAsState()
                val displayMode by configStore.displayMode.collectAsState()
                val ambientTracks by ambientColorRepository.tracks.collectAsState()
                val sideImages by configStore.sideImages.collectAsState()
                val sideImageScale by configStore.sideImageScale.collectAsState()
                val sideImageFit by configStore.sideImageFit.collectAsState()
                val ipAddress = remember(showSettings, playlist.version) {
                    QrCodeGenerator.getLocalIpv4Address()
                }
                val hasActiveVideos = playlist.items.any { it.enabled }

                val coroutineScope = rememberCoroutineScope()
                val sideImageImportError = stringResource(R.string.error_side_image_import)
                var pendingSideSlot by remember { mutableStateOf<SideImageSlot?>(null) }
                val sideImageLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    val slot = pendingSideSlot
                    pendingSideSlot = null
                    if (uri != null && slot != null) {
                        coroutineScope.launch(Dispatchers.IO) {
                            runCatching {
                                contentResolver.openInputStream(uri)?.use { input ->
                                    configStore.saveSideImage(slot, input)
                                }
                            }.onFailure {
                                logger.error("Settings", sideImageImportError, it)
                            }
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!showSettings) {
                                Modifier.clickable {
                                    configStore.getOrRefreshActivePin()
                                    showSettings = true
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    val currentTrack = playerStatus.currentItemId?.let { ambientTracks[it] }
                    val frameColors = remember(currentTrack, playerStatus.positionMs) {
                        currentTrack?.colorsAt(playerStatus.positionMs)
                    }
                    val playerBackground = MaterialTheme.colorScheme.background
                    val playerBackgroundArgb = playerBackground.toArgb()
                    val transparentArgb = playerBackground.copy(alpha = 0f).toArgb()
                    val ambientLeft by animateColorAsState(
                        targetValue = frameColors?.first?.let { Color(it) } ?: playerBackground,
                        animationSpec = tween(900),
                        label = "ambientLeft",
                    )
                    val ambientRight by animateColorAsState(
                        targetValue = frameColors?.second?.let { Color(it) } ?: playerBackground,
                        animationSpec = tween(900),
                        label = "ambientRight",
                    )
                    val screenWidth = maxWidth
                    val screenHeight = maxHeight
                    val containerAspect = if (screenHeight > 0.dp) screenWidth / screenHeight else 16f / 9f
                    val videoAspect = videoSize
                        ?.takeIf { it.width > 0 && it.height > 0 }
                        ?.let { it.width * it.pixelWidthHeightRatio / it.height }
                    val videoFillsScreen = videoAspect != null && videoAspect >= containerAspect - 0.02f
                    val showAmbient = displayMode == VideoDisplayMode.AMBIENT &&
                        frameColors != null &&
                        !videoFillsScreen
                    val leftSidePath = sideImages[SideImageSlot.LEFT]
                    val rightSidePath = sideImages[SideImageSlot.RIGHT]
                    val leftSideBitmap by produceState<ImageBitmap?>(null, leftSidePath) {
                        value = leftSidePath?.let { path ->
                            withContext(Dispatchers.IO) { decodeSideImage(path) }
                        }
                    }
                    val rightSideBitmap by produceState<ImageBitmap?>(null, rightSidePath) {
                        value = rightSidePath?.let { path ->
                            withContext(Dispatchers.IO) { decodeSideImage(path) }
                        }
                    }
                    val backgroundBrush = if (showAmbient) {
                        Brush.horizontalGradient(
                            listOf(ambientLeft, lerp(ambientLeft, ambientRight, 0.5f), ambientRight),
                        )
                    } else {
                        Brush.horizontalGradient(listOf(playerBackground, playerBackground))
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(backgroundBrush),
                    ) {
                        if (displayMode == VideoDisplayMode.AMBIENT) {
                            val imageScale = if (sideImageFit == SideImageFit.CROP) {
                                ContentScale.Crop
                            } else {
                                ContentScale.Fit
                            }
                            leftSideBitmap?.let { bitmap ->
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = stringResource(R.string.cd_side_image_left),
                                    contentScale = imageScale,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 12.dp)
                                        .width(screenWidth * 0.22f * sideImageScale)
                                        .height(screenHeight * 0.7f * sideImageScale),
                                )
                            }
                            rightSideBitmap?.let { bitmap ->
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = stringResource(R.string.cd_side_image_right),
                                    contentScale = imageScale,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 12.dp)
                                        .width(screenWidth * 0.22f * sideImageScale)
                                        .height(screenHeight * 0.7f * sideImageScale),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AndroidView(
                                modifier = if (displayMode == VideoDisplayMode.ROTATE) {
                                    Modifier
                                        .requiredWidth(screenHeight)
                                        .requiredHeight(screenWidth)
                                        .graphicsLayer { rotationZ = 90f }
                                } else {
                                    Modifier.fillMaxSize()
                                },
                                factory = { ctx ->
                                    // Defined in res/layout/player_view.xml with surface_type=texture_view
                                    // so the aspect-ratio transform stays in sync when switching between
                                    // portrait and landscape videos on TV.
                                    val view = LayoutInflater.from(ctx)
                                        .inflate(R.layout.player_view, null) as PlayerView
                                    view.apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        keepScreenOn = true
                                        this.player = player
                                        playerView = this
                                    }
                                },
                                update = { view ->
                                    playerView = view
                                    if (view.player !== player) {
                                        view.player = player
                                    }
                                    val targetResize = if (displayMode == VideoDisplayMode.FILL) {
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    } else {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    if (view.resizeMode != targetResize) {
                                        view.resizeMode = targetResize
                                        view.requestLayout()
                                        view.invalidate()
                                    }
                                    view.setShutterBackgroundColor(
                                        if (displayMode == VideoDisplayMode.AMBIENT) {
                                            transparentArgb
                                        } else {
                                            playerBackgroundArgb
                                        },
                                    )
                                },
                            )
                        }

                        if (!hasActiveVideos && !showSettings) {
                            StandbyPairingScreen(
                                deviceName = deviceName,
                                ipAddress = ipAddress,
                                pin = pinState.pin,
                                pinSecondsLeft = pinSecondsLeft,
                                pairingMode = pairingMode,
                                pairedClients = clients,
                            )
                        }

                        if (showSettings) {
                            SettingsOverlay(
                                deviceName = deviceName,
                                ipAddress = ipAddress,
                                pinState = pinState,
                                pairedClients = clients,
                                playerStatus = playerStatus,
                                freeSpaceBytes = storageManager.getFreeSpaceBytes(),
                                totalSpaceBytes = storageManager.getTotalSpaceBytes(),
                                playlistCount = playlist.items.size,
                                logs = logs,
                                pairingMode = pairingMode,
                                displayMode = displayMode,
                                sideImages = sideImages,
                                sideImageScale = sideImageScale,
                                sideImageFit = sideImageFit,
                                onSelectDisplayMode = { configStore.setDisplayMode(it) },
                                onPickSideImage = { slot ->
                                    pendingSideSlot = slot
                                    sideImageLauncher.launch(arrayOf("image/*"))
                                },
                                onClearSideImage = { configStore.clearSideImage(it) },
                                onChangeSideImageScale = { configStore.setSideImageScale(it) },
                                onSelectSideImageFit = { configStore.setSideImageFit(it) },
                                onTogglePairingMode = { configStore.setPairingMode(it) },
                                onSaveDeviceName = { configStore.setDeviceName(it) },
                                onRegeneratePin = { configStore.regeneratePin() },
                                onRevokeClient = { configStore.revokeClient(it) },
                                onClearLogs = { logger.clear() },
                                onClose = { showSettings = false },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val player = playerController.start()
        playerView?.let { view ->
            if (view.player !== player) {
                view.player = player
            }
        }
        playerController.onForegroundChanged(true)
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        playerController.onForegroundChanged(true)
    }

    override fun onPause() {
        playerController.onForegroundChanged(false)
        super.onPause()
    }

    override fun onStop() {
        playerController.onForegroundChanged(false)
        super.onStop()
    }

    override fun onDestroy() {
        playerView?.player = null
        playerView = null
        playerController.release()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (!showSettings && (
                keyCode == KeyEvent.KEYCODE_MENU ||
                    keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == KeyEvent.KEYCODE_ENTER
                )
        ) {
            configStore.getOrRefreshActivePin()
            showSettings = true
            return true
        }
        if (showSettings && keyCode == KeyEvent.KEYCODE_BACK) {
            showSettings = false
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

private fun decodeSideImage(path: String): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
    while (maxDim / sample > 1024) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(path, options)?.asImageBitmap()
}

@Composable
private fun StandbyPairingScreen(
    deviceName: String,
    ipAddress: String?,
    pin: String,
    pinSecondsLeft: Long,
    pairingMode: Boolean,
    pairedClients: List<PairedClient>,
) {
    val endpointUrl = ipAddress?.let {
        ScreenLoopProtocol.formatEndpointUrl(it, ScreenLoopProtocol.DEFAULT_PORT)
    } ?: stringResource(R.string.standby_endpoint_fallback)

    val qrBitmap = remember(ipAddress) {
        ipAddress?.let {
            QrCodeGenerator.generateBitmap(
                ScreenLoopProtocol.formatEndpointUrl(it, ScreenLoopProtocol.DEFAULT_PORT),
            )?.asImageBitmap()
        }
    }
    val colors = MaterialTheme.colorScheme
    val cardShape = MaterialTheme.shapes.large
    val linkedClientNames = pairedClients
        .map { it.deviceName.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(colors.surfaceContainer, colors.background),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val safePadding = (minOf(maxWidth.value, maxHeight.value) * 0.05f).dp
        val availableHeight = (maxHeight - safePadding * 2f).coerceAtLeast(120.dp)
        val wideLayout = maxWidth >= 600.dp
        val cardModifier = Modifier
            .padding(safePadding)
            .heightIn(max = availableHeight)
            .widthIn(max = 1040.dp)
            .fillMaxWidth()

        if (!pairingMode && linkedClientNames.isNotEmpty()) {
            Surface(
                modifier = cardModifier,
                color = colors.surfaceContainerHigh,
                shape = cardShape,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StandbyBadge()
                    Text(
                        text = deviceName,
                        color = colors.onSurface,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        color = colors.primaryContainer,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.standby_linked_to,
                                    linkedClientNames.joinToString(", "),
                                ),
                                color = colors.onPrimaryContainer,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.standby_no_videos),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.standby_linked_manage_hint),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return@BoxWithConstraints
        }

        if (!pairingMode) {
            Surface(
                modifier = cardModifier,
                color = colors.surfaceContainerHigh,
                shape = cardShape,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StandbyBadge()
                    Text(
                        text = deviceName,
                        color = colors.onSurface,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.standby_no_videos),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.standby_enable_pairing_hint),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return@BoxWithConstraints
        }

        Surface(
            modifier = cardModifier,
            color = colors.surfaceContainerHigh,
            shape = cardShape,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            if (wideLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StandbyQrCode(
                        qrBitmap = qrBitmap,
                        modifier = Modifier.weight(0.32f),
                    )
                    StandbyPairingDetails(
                        deviceName = deviceName,
                        endpointUrl = endpointUrl,
                        pin = pin,
                        pinSecondsLeft = pinSecondsLeft,
                        modifier = Modifier.weight(0.68f),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    StandbyQrCode(
                        qrBitmap = qrBitmap,
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .fillMaxWidth(),
                    )
                    StandbyPairingDetails(
                        deviceName = deviceName,
                        endpointUrl = endpointUrl,
                        pin = pin,
                        pinSecondsLeft = pinSecondsLeft,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun StandbyPairingDetails(
    deviceName: String,
    endpointUrl: String,
    pin: String,
    pinSecondsLeft: Long,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StandbyBadge()
            Text(
                text = deviceName,
                color = colors.onSurface,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = stringResource(R.string.standby_no_videos_with_link),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = endpointUrl,
            color = colors.primary,
            style = MaterialTheme.typography.monoTitleMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        TvPinDisplay(
            pin = pin,
            prefix = stringResource(R.string.standby_pin_label),
        )
        Text(
            text = stringResource(
                R.string.standby_pin_expires,
                pinSecondsLeft / 60,
                pinSecondsLeft % 60,
            ),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            text = stringResource(R.string.standby_open_settings_hint),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun StandbyBadge() {
    Box(
        modifier = Modifier
            .size(56.dp)
            .background(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Tv,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(30.dp),
        )
    }
}

@Composable
private fun StandbyQrCode(
    qrBitmap: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val qrModifier = modifier.aspectRatio(1f)
    if (qrBitmap != null) {
        Surface(
            modifier = qrModifier,
            color = MaterialTheme.colorScheme.inverseSurface,
            shape = MaterialTheme.shapes.large,
        ) {
            Image(
                bitmap = qrBitmap,
                contentDescription = stringResource(R.string.cd_qr),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
            )
        }
    } else {
        Surface(
            modifier = qrModifier,
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.settings_no_wifi),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Preview(name = "Espera QR 960x540", widthDp = 960, heightDp = 540, showBackground = true)
@Preview(name = "Espera QR 870x390", widthDp = 870, heightDp = 390, showBackground = true)
@Preview(name = "Espera QR 640x360", widthDp = 640, heightDp = 360, showBackground = true)
@Preview(name = "Espera QR 360x640", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun StandbyPairingScreenPreview() {
    PlayerTheme {
        StandbyPairingScreen(
            deviceName = "ScreenLoop TV",
            ipAddress = "192.168.1.50",
            pin = "123456",
            pinSecondsLeft = 125L,
            pairingMode = true,
            pairedClients = emptyList(),
        )
    }
}

@Preview(name = "Espera vinculada 960x540", widthDp = 960, heightDp = 540, showBackground = true)
@Preview(name = "Espera vinculada 870x390", widthDp = 870, heightDp = 390, showBackground = true)
@Preview(name = "Espera vinculada 640x360", widthDp = 640, heightDp = 360, showBackground = true)
@Preview(name = "Espera vinculada 360x640", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun StandbyLinkedScreenPreview() {
    PlayerTheme {
        StandbyPairingScreen(
            deviceName = "ScreenLoop TV",
            ipAddress = "192.168.1.50",
            pin = "123456",
            pinSecondsLeft = 125L,
            pairingMode = false,
            pairedClients = listOf(
                PairedClient(
                    id = "a1b2c3d4",
                    deviceName = "Pixel de Ana",
                    token = "preview-token",
                    pairedAtEpochMs = 0L,
                ),
            ),
        )
    }
}
