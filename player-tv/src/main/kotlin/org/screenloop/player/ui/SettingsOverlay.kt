package org.screenloop.player.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.screenloop.player.R
import org.screenloop.player.data.PairedClient
import org.screenloop.player.data.PinState
import org.screenloop.player.data.SideImageFit
import org.screenloop.player.data.SideImageSlot
import org.screenloop.player.data.VideoDisplayMode
import org.screenloop.player.ui.theme.monoHeadlineMedium
import org.screenloop.player.ui.theme.monoLabelSmall
import org.screenloop.player.ui.theme.monoTitleMedium
import org.screenloop.player.ui.theme.scaled
import org.screenloop.shared.PlayerStatusResponse
import org.screenloop.shared.ScreenLoopProtocol

private val LocalTvUiScale = staticCompositionLocalOf { 1f }

/**
 * D-pad navigable Settings & Diagnostics overlay for Fire TV remote control.
 * Uses Material 3 Expressive colors/shapes/components and adapts to HD, Full HD
 * and 4K panels with safe overscan padding and independent scrollable panels.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsOverlay(
    deviceName: String,
    ipAddress: String?,
    pinState: PinState,
    pairedClients: List<PairedClient>,
    playerStatus: PlayerStatusResponse,
    freeSpaceBytes: Long,
    totalSpaceBytes: Long,
    playlistCount: Int,
    logs: List<String>,
    pairingMode: Boolean,
    displayMode: VideoDisplayMode,
    sideImages: Map<SideImageSlot, String>,
    sideImageScale: Float,
    sideImageFit: SideImageFit,
    onSelectDisplayMode: (VideoDisplayMode) -> Unit,
    onPickSideImage: (SideImageSlot) -> Unit,
    onClearSideImage: (SideImageSlot) -> Unit,
    onChangeSideImageScale: (Float) -> Unit,
    onSelectSideImageFit: (SideImageFit) -> Unit,
    onTogglePairingMode: (Boolean) -> Unit,
    onSaveDeviceName: (String) -> Unit,
    onRegeneratePin: () -> Unit,
    onRevokeClient: (String) -> Unit,
    onClearLogs: () -> Unit,
    onClose: () -> Unit,
) {
    var editedName by remember(deviceName) { mutableStateOf(deviceName) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var compactShowConnection by remember { mutableStateOf(true) }
    var pinSecondsLeft by remember(pinState.expiresAtEpochMs) { mutableStateOf(0L) }
    val closeFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { closeFocusRequester.requestFocus() }
    }

    LaunchedEffect(pinState.expiresAtEpochMs) {
        while (true) {
            pinSecondsLeft = ((pinState.expiresAtEpochMs - System.currentTimeMillis()) / 1000L)
                .coerceAtLeast(0L)
            delay(1000L)
        }
    }

    val endpointUrl = ipAddress?.let {
        ScreenLoopProtocol.formatEndpointUrl(it, ScreenLoopProtocol.DEFAULT_PORT)
    } ?: stringResource(R.string.settings_no_network, ScreenLoopProtocol.DEFAULT_PORT)

    val qrImage = remember(ipAddress, pairingMode) {
        if (pairingMode) {
            ipAddress?.let {
                QrCodeGenerator.generateBitmap(
                    ScreenLoopProtocol.formatEndpointUrl(it, ScreenLoopProtocol.DEFAULT_PORT),
                )?.asImageBitmap()
            }
        } else {
            null
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f)),
    ) {
        val width = maxWidth.value
        val height = maxHeight.value
        val scale = minOf(width / 1280f, height / 720f).coerceIn(0.6f, 1.35f)
        val safePadding = (minOf(width, height) * 0.035f).coerceIn(12f, 40f).dp
        val compact = maxWidth < 1050.dp || maxHeight < 560.dp
        val qrSize = (minOf(width * 0.13f, height * 0.28f)).coerceIn(84f, 210f).dp

        CompositionLocalProvider(LocalTvUiScale provides scale) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(safePadding),
            ) {
                val statusText = stringResource(
                    if (playerStatus.isPlaying) R.string.status_playing
                    else R.string.status_standby,
                )
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeaderInfo(
                            modifier = Modifier.fillMaxWidth(),
                            statusText = statusText,
                            playlistCount = playlistCount,
                            freeSpaceBytes = freeSpaceBytes,
                            totalSpaceBytes = totalSpaceBytes,
                            scale = scale,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TvActionButton(
                                label = if (showDiagnostics) {
                                    stringResource(R.string.settings_show_devices)
                                } else {
                                    stringResource(R.string.settings_show_diagnostics, logs.size)
                                },
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    showDiagnostics = !showDiagnostics
                                    if (showDiagnostics) compactShowConnection = false
                                },
                            )
                            TvActionButton(
                                label = stringResource(R.string.action_close_back),
                                isPrimary = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(closeFocusRequester),
                                onClick = onClose,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeaderInfo(
                            modifier = Modifier.weight(1f),
                            statusText = statusText,
                            playlistCount = playlistCount,
                            freeSpaceBytes = freeSpaceBytes,
                            totalSpaceBytes = totalSpaceBytes,
                            scale = scale,
                        )
                        TvActionButton(
                            label = if (showDiagnostics) {
                                stringResource(R.string.settings_show_devices)
                            } else {
                                stringResource(R.string.settings_show_diagnostics, logs.size)
                            },
                            onClick = { showDiagnostics = !showDiagnostics },
                        )
                        TvActionButton(
                            label = stringResource(R.string.action_close_back),
                            isPrimary = true,
                            modifier = Modifier.focusRequester(closeFocusRequester),
                            onClick = onClose,
                        )
                    }
                }

                Spacer(modifier = Modifier.height((12 * scale).dp))

                val panelsModifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                if (compact) {
                    val connectionLabel = stringResource(R.string.settings_tab_connection)
                    val displayLabel = stringResource(R.string.settings_tab_display)
                    Column(
                        modifier = panelsModifier,
                        verticalArrangement = Arrangement.spacedBy((8 * scale).dp),
                    ) {
                        ButtonGroup(
                            modifier = Modifier.fillMaxWidth(),
                            overflowIndicator = { menuState ->
                                ButtonGroupDefaults.OverflowIndicator(menuState)
                            },
                        ) {
                            toggleableItem(
                                checked = compactShowConnection,
                                label = connectionLabel,
                                onCheckedChange = { compactShowConnection = true },
                                weight = 1f,
                            )
                            toggleableItem(
                                checked = !compactShowConnection,
                                label = displayLabel,
                                onCheckedChange = { compactShowConnection = false },
                                weight = 1f,
                            )
                        }
                        if (compactShowConnection) {
                            ConnectionPanel(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                deviceName = deviceName,
                                editedName = editedName,
                                onEditedNameChange = { editedName = it },
                                endpointUrl = endpointUrl,
                                qrImage = qrImage,
                                qrSize = qrSize,
                                pinState = pinState,
                                pinSecondsLeft = pinSecondsLeft,
                                pairingMode = pairingMode,
                                displayMode = displayMode,
                                scale = scale,
                                onSelectDisplayMode = onSelectDisplayMode,
                                onTogglePairingMode = onTogglePairingMode,
                                onRegeneratePin = onRegeneratePin,
                                onSaveDeviceName = { onSaveDeviceName(editedName.trim()) },
                            )
                        } else {
                            RightPanel(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                showDiagnostics = showDiagnostics,
                                displayMode = displayMode,
                                sideImages = sideImages,
                                sideImageScale = sideImageScale,
                                sideImageFit = sideImageFit,
                                pairedClients = pairedClients,
                                logs = logs,
                                lastError = playerStatus.lastError,
                                scale = scale,
                                onPickSideImage = onPickSideImage,
                                onClearSideImage = onClearSideImage,
                                onChangeSideImageScale = onChangeSideImageScale,
                                onSelectSideImageFit = onSelectSideImageFit,
                                onRevokeClient = onRevokeClient,
                                onClearLogs = onClearLogs,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = panelsModifier,
                        horizontalArrangement = Arrangement.spacedBy((16 * scale).dp),
                    ) {
                        ConnectionPanel(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            deviceName = deviceName,
                            editedName = editedName,
                            onEditedNameChange = { editedName = it },
                            endpointUrl = endpointUrl,
                            qrImage = qrImage,
                            qrSize = qrSize,
                            pinState = pinState,
                            pinSecondsLeft = pinSecondsLeft,
                            pairingMode = pairingMode,
                            displayMode = displayMode,
                            scale = scale,
                            onSelectDisplayMode = onSelectDisplayMode,
                            onTogglePairingMode = onTogglePairingMode,
                            onRegeneratePin = onRegeneratePin,
                            onSaveDeviceName = { onSaveDeviceName(editedName.trim()) },
                        )
                        RightPanel(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            showDiagnostics = showDiagnostics,
                            displayMode = displayMode,
                            sideImages = sideImages,
                            sideImageScale = sideImageScale,
                            sideImageFit = sideImageFit,
                            pairedClients = pairedClients,
                            logs = logs,
                            lastError = playerStatus.lastError,
                            scale = scale,
                            onPickSideImage = onPickSideImage,
                            onClearSideImage = onClearSideImage,
                            onChangeSideImageScale = onChangeSideImageScale,
                            onSelectSideImageFit = onSelectSideImageFit,
                            onRevokeClient = onRevokeClient,
                            onClearLogs = onClearLogs,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderInfo(
    modifier: Modifier,
    statusText: String,
    playlistCount: Int,
    freeSpaceBytes: Long,
    totalSpaceBytes: Long,
    scale: Float,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall.scaled(scale),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(
                R.string.settings_status,
                statusText,
                playlistCount,
                formatBytes(freeSpaceBytes),
                formatBytes(totalSpaceBytes),
            ),
            style = MaterialTheme.typography.bodySmall.scaled(scale),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectionPanel(
    modifier: Modifier,
    deviceName: String,
    editedName: String,
    onEditedNameChange: (String) -> Unit,
    endpointUrl: String,
    qrImage: ImageBitmap?,
    qrSize: androidx.compose.ui.unit.Dp,
    pinState: PinState,
    pinSecondsLeft: Long,
    pairingMode: Boolean,
    displayMode: VideoDisplayMode,
    scale: Float,
    onSelectDisplayMode: (VideoDisplayMode) -> Unit,
    onTogglePairingMode: (Boolean) -> Unit,
    onRegeneratePin: () -> Unit,
    onSaveDeviceName: () -> Unit,
) {
    val nameFieldRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val trimmedName = editedName.trim()
    val nameChanged = trimmedName.isNotEmpty() && trimmedName != deviceName
    Surface(
        modifier = modifier,
        color = colors.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLargeIncreased,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding((18 * scale).dp),
            verticalArrangement = Arrangement.spacedBy((12 * scale).dp),
        ) {
            if (pairingMode) {
                Surface(
                    color = colors.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding((14 * scale).dp),
                        verticalArrangement = Arrangement.spacedBy((12 * scale).dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy((14 * scale).dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (qrImage != null) {
                                Image(
                                    bitmap = qrImage,
                                    contentDescription = stringResource(R.string.cd_qr_connection),
                                    modifier = Modifier
                                        .size(qrSize)
                                        .background(
                                            colors.inverseSurface,
                                            MaterialTheme.shapes.large,
                                        )
                                        .padding((6 * scale).dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(qrSize)
                                        .background(
                                            colors.surfaceVariant,
                                            MaterialTheme.shapes.large,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_no_wifi),
                                        color = colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall.scaled(scale),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy((4 * scale).dp),
                            ) {
                                FieldLabel(stringResource(R.string.settings_local_address))
                                Text(
                                    text = endpointUrl,
                                    color = colors.primary,
                                    style = MaterialTheme.typography.monoTitleMedium.scaled(scale),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height((2 * scale).dp))
                                FieldLabel(stringResource(R.string.settings_pairing_pin))
                                Surface(
                                    color = colors.primaryContainer,
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    Text(
                                        text = pinState.pin.chunked(3).joinToString(" "),
                                        color = colors.onPrimaryContainer,
                                        style = MaterialTheme.typography.monoHeadlineMedium.scaled(scale),
                                        modifier = Modifier.padding(
                                            horizontal = (14 * scale).dp,
                                            vertical = (4 * scale).dp,
                                        ),
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.settings_pin_expires,
                                        pinSecondsLeft / 60,
                                        pinSecondsLeft % 60,
                                    ),
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall.scaled(scale),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.settings_attempts_left,
                                        pinState.remainingAttempts,
                                    ),
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall.scaled(scale),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TvActionButton(
                                label = stringResource(R.string.action_generate_pin),
                                modifier = Modifier.weight(1f),
                                onClick = onRegeneratePin,
                            )
                            TvActionButton(
                                label = stringResource(R.string.action_hide_qr_pin),
                                modifier = Modifier.weight(1f),
                                onClick = { onTogglePairingMode(false) },
                            )
                        }
                    }
                }
            } else {
                Surface(
                    color = colors.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding((16 * scale).dp),
                        verticalArrangement = Arrangement.spacedBy((8 * scale).dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((10 * scale).dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = colors.primaryContainer,
                                shape = MaterialTheme.shapes.large,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = null,
                                    tint = colors.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding((8 * scale).dp)
                                        .size((18 * scale).dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.settings_pairing_disabled),
                                color = colors.onSurface,
                                style = MaterialTheme.typography.titleMedium.scaled(scale),
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_pairing_disabled_hint),
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall.scaled(scale),
                        )
                        TvActionButton(
                            label = stringResource(R.string.action_enable_pairing),
                            icon = Icons.Default.Link,
                            isPrimary = true,
                            onClick = { onTogglePairingMode(true) },
                        )
                    }
                }
            }

            Surface(
                color = colors.surfaceContainerHigh,
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding((16 * scale).dp),
                    verticalArrangement = Arrangement.spacedBy((12 * scale).dp),
                ) {
                    FieldLabel(stringResource(R.string.settings_video_mode))
                    TvOptionButtonGroup(
                        options = VideoDisplayMode.entries,
                        selected = displayMode,
                        label = { videoDisplayModeLabel(it) },
                        onSelect = onSelectDisplayMode,
                    )
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy((10 * scale).dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = colors.primaryContainer,
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier
                                    .padding((8 * scale).dp)
                                    .size((18 * scale).dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_screen_name),
                                color = colors.onSurface,
                                style = MaterialTheme.typography.titleMedium.scaled(scale),
                            )
                            Text(
                                text = stringResource(R.string.settings_screen_name_hint),
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall.scaled(scale),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = editedName,
                            onValueChange = onEditedNameChange,
                            singleLine = true,
                            label = { Text(stringResource(R.string.settings_screen_name)) },
                            leadingIcon = {
                                Icon(Icons.Default.Tv, contentDescription = null)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewRequester(nameFieldRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        scope.launch {
                                            runCatching { nameFieldRequester.bringIntoView() }
                                        }
                                    }
                                },
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.surfaceContainerLowest,
                                unfocusedContainerColor = colors.surfaceContainerLowest,
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outlineVariant,
                            ),
                            textStyle = MaterialTheme.typography.bodyLarge
                                .scaled(scale)
                                .copy(color = colors.onSurface),
                        )
                        TvActionButton(
                            label = stringResource(R.string.action_save),
                            icon = Icons.Default.Check,
                            isPrimary = nameChanged,
                            enabled = nameChanged,
                            onClick = onSaveDeviceName,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RightPanel(
    modifier: Modifier,
    showDiagnostics: Boolean,
    displayMode: VideoDisplayMode,
    sideImages: Map<SideImageSlot, String>,
    sideImageScale: Float,
    sideImageFit: SideImageFit,
    pairedClients: List<PairedClient>,
    logs: List<String>,
    lastError: String?,
    scale: Float,
    onPickSideImage: (SideImageSlot) -> Unit,
    onClearSideImage: (SideImageSlot) -> Unit,
    onChangeSideImageScale: (Float) -> Unit,
    onSelectSideImageFit: (SideImageFit) -> Unit,
    onRevokeClient: (String) -> Unit,
    onClearLogs: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colors.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLargeIncreased,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.7f)),
    ) {
        if (showDiagnostics) {
            DiagnosticsPanel(
                logs = logs,
                lastError = lastError,
                scale = scale,
                onClearLogs = onClearLogs,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding((18 * scale).dp),
                verticalArrangement = Arrangement.spacedBy((10 * scale).dp),
            ) {
                if (displayMode == VideoDisplayMode.AMBIENT) {
                    Surface(
                        color = colors.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.extraLarge,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding((16 * scale).dp),
                            verticalArrangement = Arrangement.spacedBy((10 * scale).dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy((10 * scale).dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    color = colors.primaryContainer,
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tv,
                                        contentDescription = null,
                                        tint = colors.onPrimaryContainer,
                                        modifier = Modifier
                                            .padding((8 * scale).dp)
                                            .size((18 * scale).dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.settings_side_images_title),
                                    color = colors.onSurface,
                                    style = MaterialTheme.typography.titleMedium.scaled(scale),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TvActionButton(
                                    label = stringResource(
                                        if (sideImages.containsKey(SideImageSlot.LEFT)) {
                                            R.string.action_change_left
                                        } else {
                                            R.string.action_choose_left
                                        },
                                    ),
                                    modifier = Modifier.weight(1f),
                                    onClick = { onPickSideImage(SideImageSlot.LEFT) },
                                )
                                TvActionButton(
                                    label = stringResource(
                                        if (sideImages.containsKey(SideImageSlot.RIGHT)) {
                                            R.string.action_change_right
                                        } else {
                                            R.string.action_choose_right
                                        },
                                    ),
                                    modifier = Modifier.weight(1f),
                                    onClick = { onPickSideImage(SideImageSlot.RIGHT) },
                                )
                            }
                            if (sideImages.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (sideImages.containsKey(SideImageSlot.LEFT)) {
                                        TvActionButton(
                                            label = stringResource(R.string.action_remove_left),
                                            modifier = Modifier.weight(1f),
                                            onClick = { onClearSideImage(SideImageSlot.LEFT) },
                                        )
                                    }
                                    if (sideImages.containsKey(SideImageSlot.RIGHT)) {
                                        TvActionButton(
                                            label = stringResource(R.string.action_remove_right),
                                            modifier = Modifier.weight(1f),
                                            onClick = { onClearSideImage(SideImageSlot.RIGHT) },
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    FieldLabel(stringResource(R.string.settings_size))
                                    Text(
                                        text = stringResource(
                                            R.string.settings_percent,
                                            (sideImageScale * 100).toInt(),
                                        ),
                                        color = colors.onSurface,
                                        style = MaterialTheme.typography.titleLarge.scaled(scale),
                                    )
                                }
                                TvActionButton(
                                    label = "−",
                                    onClick = { onChangeSideImageScale(sideImageScale - 0.1f) },
                                )
                                TvActionButton(
                                    label = "+",
                                    onClick = { onChangeSideImageScale(sideImageScale + 0.1f) },
                                )
                            }
                            FieldLabel(stringResource(R.string.settings_view))
                            TvOptionButtonGroup(
                                options = SideImageFit.entries,
                                selected = sideImageFit,
                                label = { sideImageFitLabel(it) },
                                onSelect = onSelectSideImageFit,
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(
                        R.string.settings_paired_clients,
                        pairedClients.size,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium.scaled(scale),
                )
                if (pairedClients.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = (20 * scale).dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_no_clients),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall.scaled(scale),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                } else {
                    pairedClients.forEach { client ->
                        PairedClientRow(
                            client = client,
                            scale = scale,
                            onRevoke = { onRevokeClient(client.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PairedClientRow(
    client: PairedClient,
    scale: Float,
    onRevoke: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = (14 * scale).dp, vertical = (10 * scale).dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.large,
            ) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding((8 * scale).dp)
                        .size((18 * scale).dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = client.deviceName,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall.scaled(scale),
                )
                Text(
                    text = stringResource(R.string.settings_client_id, client.id),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.scaled(scale),
                )
            }
            TvActionButton(
                label = stringResource(R.string.action_revoke),
                onClick = onRevoke,
            )
        }
    }
}

@Composable
private fun DiagnosticsPanel(
    logs: List<String>,
    lastError: String?,
    scale: Float,
    onClearLogs: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding((18 * scale).dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.settings_diagnostics_title),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium.scaled(scale),
                modifier = Modifier.weight(1f),
            )
            TvActionButton(
                label = stringResource(R.string.action_clear),
                onClick = onClearLogs,
            )
        }
        if (lastError != null) {
            Spacer(modifier = Modifier.height((6 * scale).dp))
            Text(
                text = stringResource(R.string.settings_last_error, lastError),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall.scaled(scale),
            )
        }
        Spacer(modifier = Modifier.height((8 * scale).dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            color = MaterialTheme.colorScheme.background,
            shape = MaterialTheme.shapes.large,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(logs.asReversed()) { line ->
                    val isError = line.contains("[ERROR") || line.contains("[CRASH")
                    Text(
                        text = line,
                        color = if (isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.monoLabelSmall.scaled(scale),
                    )
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium.scaled(LocalTvUiScale.current),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> TvOptionButtonGroup(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = mutableListOf<String>()
    for (option in options) {
        labels += label(option)
    }
    ButtonGroup(
        modifier = modifier.fillMaxWidth(),
        overflowIndicator = { menuState ->
            ButtonGroupDefaults.OverflowIndicator(menuState)
        },
    ) {
        for (index in options.indices) {
            val option = options[index]
            val optionLabel = labels[index]
            customItem(
                buttonGroupContent = {
                    TvActionButton(
                        label = optionLabel,
                        isPrimary = option == selected,
                        onClick = { onSelect(option) },
                    )
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        text = { Text(optionLabel) },
                        onClick = {
                            onSelect(option)
                            menuState.dismiss()
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun TvActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>(),
        label = "tvButtonFocusScale",
    )
    val baseModifier = modifier
        .bringIntoViewRequester(bringIntoViewRequester)
        .onFocusChanged { state ->
            focused = state.isFocused
            if (state.isFocused) {
                coroutineScope.launch {
                    runCatching { bringIntoViewRequester.bringIntoView() }
                }
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    val uiScale = LocalTvUiScale.current
    val labelStyle = MaterialTheme.typography.labelLarge.scaled(uiScale)
    val colors = MaterialTheme.colorScheme
    val containerColor = when {
        !enabled -> colors.surfaceContainerHighest
        focused -> colors.primary
        isPrimary -> colors.primaryContainer
        else -> colors.secondaryContainer
    }
    val contentColor = when {
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        focused -> colors.onPrimary
        isPrimary -> colors.onPrimaryContainer
        else -> colors.onSecondaryContainer
    }
    Button(
        onClick = onClick,
        modifier = baseModifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = colors.surfaceContainerHighest,
            disabledContentColor = colors.onSurface.copy(alpha = 0.38f),
        ),
        contentPadding = PaddingValues(
            horizontal = (18 * uiScale).dp,
            vertical = (10 * uiScale).dp,
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size((18 * uiScale).dp),
            )
            Spacer(modifier = Modifier.size((8 * uiScale).dp))
        }
        Text(
            text = label,
            style = labelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun videoDisplayModeLabel(mode: VideoDisplayMode): String = stringResource(
    when (mode) {
        VideoDisplayMode.ADJUST -> R.string.mode_adjust
        VideoDisplayMode.FILL -> R.string.mode_fill
        VideoDisplayMode.ROTATE -> R.string.mode_rotate
        VideoDisplayMode.AMBIENT -> R.string.mode_ambient
    },
)

@Composable
private fun sideImageFitLabel(fit: SideImageFit): String = stringResource(
    when (fit) {
        SideImageFit.FIT -> R.string.fit_adjust
        SideImageFit.CROP -> R.string.fit_crop
    },
)

@Composable
private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return stringResource(R.string.bytes_zero)
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(java.util.Locale.US, stringResource(R.string.bytes_gb), mb / 1024.0)
    } else {
        String.format(java.util.Locale.US, stringResource(R.string.bytes_mb), mb)
    }
}
