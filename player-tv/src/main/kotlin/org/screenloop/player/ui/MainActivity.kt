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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import org.screenloop.player.data.PlaylistRepository
import org.screenloop.player.data.SideImageFit
import org.screenloop.player.data.SideImageSlot
import org.screenloop.player.data.VideoDisplayMode
import org.screenloop.player.playback.PlayerController
import org.screenloop.player.service.SignageService
import org.screenloop.player.ui.theme.PlayerTheme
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
                        .clickable {
                            if (!showSettings) {
                                configStore.getOrRefreshActivePin()
                                showSettings = true
                            }
                        },
                ) {
                    val currentTrack = playerStatus.currentItemId?.let { ambientTracks[it] }
                    val frameColors = remember(currentTrack, playerStatus.positionMs) {
                        currentTrack?.colorsAt(playerStatus.positionMs)
                    }
                    val ambientLeft by animateColorAsState(
                        targetValue = frameColors?.first?.let { Color(it) } ?: Color.Black,
                        animationSpec = tween(900),
                        label = "ambientLeft",
                    )
                    val ambientRight by animateColorAsState(
                        targetValue = frameColors?.second?.let { Color(it) } ?: Color.Black,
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
                        Brush.horizontalGradient(listOf(Color.Black, Color.Black))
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
                                            android.graphics.Color.TRANSPARENT
                                        } else {
                                            android.graphics.Color.BLACK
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
) {
    val endpointUrl = ipAddress?.let {
        ScreenLoopProtocol.formatEndpointUrl(it, ScreenLoopProtocol.DEFAULT_PORT)
    } ?: stringResource(R.string.standby_endpoint_fallback)

    val qrBitmap = remember(ipAddress) {
        ipAddress?.let {
            QrCodeGenerator.generateBitmap(
                ScreenLoopProtocol.formatEndpointUrl(it, ScreenLoopProtocol.DEFAULT_PORT),
            )
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1120)),
        contentAlignment = Alignment.Center,
    ) {
        // Scale with the panel so HD (1366x768), Full HD and 4K all keep a
        // scannable QR/PIN and an overscan-safe margin.
        val base = minOf(maxWidth.value, maxHeight.value)
        val scale = (base / 768f).coerceIn(0.8f, 1.35f)
        val safePadding = (base * 0.05f).coerceIn(24f, 64f).dp
        val qrSize = (base * 0.26f).coerceIn(140f, 260f).dp

        if (!pairingMode) {
            Surface(
                modifier = Modifier.padding(safePadding),
                color = Color(0xFF1E293B),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding((safePadding * 1.2f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy((12 * scale).dp),
                ) {
                    Text(
                        text = deviceName,
                        color = Color.White,
                        fontSize = (30 * scale).sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.standby_no_videos),
                        color = Color(0xFFCBD5E1),
                        fontSize = (18 * scale).sp,
                    )
                    Text(
                        text = stringResource(R.string.standby_enable_pairing_hint),
                        color = Color(0xFF94A3B8),
                        fontSize = (15 * scale).sp,
                    )
                }
            }
            return@BoxWithConstraints
        }

        Surface(
            modifier = Modifier.padding(safePadding),
            color = Color(0xFF1E293B),
            shape = RoundedCornerShape(20.dp),
        ) {
            Row(
                modifier = Modifier.padding((safePadding * 0.9f)),
                horizontalArrangement = Arrangement.spacedBy((32 * scale).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_qr),
                        modifier = Modifier
                            .size(qrSize)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .padding((8 * scale).dp),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy((10 * scale).dp)) {
                    Text(
                        text = deviceName,
                        color = Color.White,
                        fontSize = (30 * scale).sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.standby_no_videos_with_link),
                        color = Color(0xFFCBD5E1),
                        fontSize = (16 * scale).sp,
                    )
                    Spacer(modifier = Modifier.height((4 * scale).dp))
                    Text(
                        text = endpointUrl,
                        color = Color(0xFF38BDF8),
                        fontSize = (20 * scale).sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(
                            R.string.standby_pin,
                            pin.chunked(3).joinToString(" "),
                        ),
                        color = Color(0xFFFACC15),
                        fontSize = (36 * scale).sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = stringResource(
                            R.string.standby_pin_expires,
                            pinSecondsLeft / 60,
                            pinSecondsLeft % 60,
                        ),
                        color = Color(0xFF94A3B8),
                        fontSize = (14 * scale).sp,
                    )
                    Text(
                        text = stringResource(R.string.standby_open_settings_hint),
                        color = Color(0xFF94A3B8),
                        fontSize = (13 * scale).sp,
                    )
                }
            }
        }
    }
}
