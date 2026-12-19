package org.screenloop.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.screenloop.player.R
import org.screenloop.player.data.PairedClient
import org.screenloop.player.data.PinState
import org.screenloop.player.data.SideImageFit
import org.screenloop.player.data.SideImageSlot
import org.screenloop.player.data.VideoDisplayMode
import org.screenloop.player.ui.components.SettingsSectionCard
import org.screenloop.player.ui.components.TvActionButton
import org.screenloop.player.ui.components.TvActionFlow
import org.screenloop.player.ui.components.TvButtonSize
import org.screenloop.player.ui.components.TvButtonVariant
import org.screenloop.player.ui.components.TvCardVariant
import org.screenloop.player.ui.components.TvOptionGroup
import org.screenloop.player.ui.components.TvPinDisplay
import org.screenloop.player.ui.components.TvSettingRow
import org.screenloop.player.ui.components.TvTextField
import org.screenloop.player.ui.theme.PlayerTheme
import org.screenloop.player.ui.theme.monoLabelSmall
import org.screenloop.player.ui.theme.monoTitleMedium
import org.screenloop.shared.PlayerStatusResponse
import org.screenloop.shared.ScreenLoopProtocol

private enum class SettingsSection {
    CONNECTION,
    DISPLAY,
    CLIENTS,
    DIAGNOSTICS,
}

/**
 * Ajustes y diagnóstico navegables con D-pad. El layout se adapta al ancho:
 * dos paneles desde 840 dp (secciones a la izquierda, contenido con scroll a
 * la derecha) y una columna con pestañas arriba en anchos menores. Los
 * márgenes seguros son simétricos, del 5% del lado menor.
 */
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
    SettingsOverlayContent(
        deviceName = deviceName,
        ipAddress = ipAddress,
        pinState = pinState,
        pairedClients = pairedClients,
        playerStatus = playerStatus,
        freeSpaceBytes = freeSpaceBytes,
        totalSpaceBytes = totalSpaceBytes,
        playlistCount = playlistCount,
        logs = logs,
        pairingMode = pairingMode,
        displayMode = displayMode,
        sideImages = sideImages,
        sideImageScale = sideImageScale,
        sideImageFit = sideImageFit,
        onSelectDisplayMode = onSelectDisplayMode,
        onPickSideImage = onPickSideImage,
        onClearSideImage = onClearSideImage,
        onChangeSideImageScale = onChangeSideImageScale,
        onSelectSideImageFit = onSelectSideImageFit,
        onTogglePairingMode = onTogglePairingMode,
        onSaveDeviceName = onSaveDeviceName,
        onRegeneratePin = onRegeneratePin,
        onRevokeClient = onRevokeClient,
        onClearLogs = onClearLogs,
        onClose = onClose,
        initialSection = SettingsSection.CONNECTION,
    )
}

@Composable
private fun SettingsOverlayContent(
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
    initialSection: SettingsSection,
) {
    var editedName by remember(deviceName) { mutableStateOf(deviceName) }
    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }
    var pinSecondsLeft by remember(pinState.expiresAtEpochMs) { mutableStateOf(0L) }
    val initialContentFocusRequester = remember { FocusRequester() }

    BackHandler(onBack = onClose)

    LaunchedEffect(Unit) {
        runCatching { initialContentFocusRequester.requestFocus() }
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
            .background(MaterialTheme.colorScheme.background),
    ) {
        val twoPane = maxWidth >= 840.dp
        val safePadding = (minOf(maxWidth.value, maxHeight.value) * 0.05f).dp
        val sectionPanel: @Composable (Modifier) -> Unit = { panelModifier ->
            Column(
                modifier = panelModifier
                    .verticalScroll(rememberScrollState())
                    .padding(2.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (selectedSection) {
                    SettingsSection.CONNECTION -> ConnectionSection(
                        endpointUrl = endpointUrl,
                        qrImage = qrImage,
                        pinState = pinState,
                        pinSecondsLeft = pinSecondsLeft,
                        pairingMode = pairingMode,
                        initialFocusRequester = initialContentFocusRequester,
                        onTogglePairingMode = onTogglePairingMode,
                        onRegeneratePin = onRegeneratePin,
                    )
                    SettingsSection.DISPLAY -> DisplaySection(
                        deviceName = deviceName,
                        editedName = editedName,
                        onEditedNameChange = { editedName = it },
                        displayMode = displayMode,
                        sideImages = sideImages,
                        sideImageScale = sideImageScale,
                        sideImageFit = sideImageFit,
                        onSelectDisplayMode = onSelectDisplayMode,
                        onPickSideImage = onPickSideImage,
                        onClearSideImage = onClearSideImage,
                        onChangeSideImageScale = onChangeSideImageScale,
                        onSelectSideImageFit = onSelectSideImageFit,
                        onSaveDeviceName = { onSaveDeviceName(editedName.trim()) },
                    )
                    SettingsSection.CLIENTS -> ClientsSection(
                        pairedClients = pairedClients,
                        onRevokeClient = onRevokeClient,
                    )
                    SettingsSection.DIAGNOSTICS -> DiagnosticsSection(
                        logs = logs,
                        lastError = playerStatus.lastError,
                        onClearLogs = onClearLogs,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(safePadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val statusText = stringResource(
                if (playerStatus.isPlaying) R.string.status_playing else R.string.status_standby,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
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
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TvActionButton(
                    label = stringResource(R.string.action_close_back),
                    icon = Icons.Default.Close,
                    variant = TvButtonVariant.Outlined,
                    size = TvButtonSize.Compact,
                    onClick = onClose,
                )
            }

            if (twoPane) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.28f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SettingsSection.entries.forEach { section ->
                            val selected = section == selectedSection
                            TvActionButton(
                                label = sectionLabel(section),
                                icon = sectionIcon(section),
                                variant = if (selected) {
                                    TvButtonVariant.Tonal
                                } else {
                                    TvButtonVariant.Outlined
                                },
                                modifier = Modifier.fillMaxWidth(),
                                alignStart = true,
                                onClick = { selectedSection = section },
                            )
                        }
                    }

                    sectionPanel(
                        Modifier
                            .weight(0.72f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SettingsSection.entries.forEach { section ->
                            val selected = section == selectedSection
                            TvActionButton(
                                label = sectionLabel(section),
                                icon = sectionIcon(section),
                                variant = if (selected) {
                                    TvButtonVariant.Tonal
                                } else {
                                    TvButtonVariant.Outlined
                                },
                                size = TvButtonSize.Compact,
                                onClick = { selectedSection = section },
                            )
                        }
                    }

                    sectionPanel(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun sectionLabel(section: SettingsSection): String = stringResource(
    when (section) {
        SettingsSection.CONNECTION -> R.string.settings_section_connection
        SettingsSection.DISPLAY -> R.string.settings_section_display
        SettingsSection.CLIENTS -> R.string.settings_section_clients
        SettingsSection.DIAGNOSTICS -> R.string.settings_section_diagnostics
    },
)

private fun sectionIcon(section: SettingsSection): ImageVector = when (section) {
    SettingsSection.CONNECTION -> Icons.Default.Wifi
    SettingsSection.DISPLAY -> Icons.Default.Tv
    SettingsSection.CLIENTS -> Icons.Default.Link
    SettingsSection.DIAGNOSTICS -> Icons.Default.Warning
}

@Composable
private fun ConnectionSection(
    endpointUrl: String,
    qrImage: ImageBitmap?,
    pinState: PinState,
    pinSecondsLeft: Long,
    pairingMode: Boolean,
    initialFocusRequester: FocusRequester,
    onTogglePairingMode: (Boolean) -> Unit,
    onRegeneratePin: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (pairingMode) {
        SettingsSectionCard(
            title = stringResource(R.string.settings_qr_title),
            icon = Icons.Default.Link,
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth < 480.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ConnectionQrCode(
                            qrImage = qrImage,
                            modifier = Modifier
                                .widthIn(max = 200.dp)
                                .fillMaxWidth(),
                        )
                        ConnectionData(
                            endpointUrl = endpointUrl,
                            pinState = pinState,
                            pinSecondsLeft = pinSecondsLeft,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ConnectionQrCode(
                            qrImage = qrImage,
                            modifier = Modifier.weight(0.34f),
                        )
                        ConnectionData(
                            endpointUrl = endpointUrl,
                            pinState = pinState,
                            pinSecondsLeft = pinSecondsLeft,
                            modifier = Modifier.weight(0.66f),
                        )
                    }
                }
            }
            TvActionFlow(modifier = Modifier.fillMaxWidth()) {
                TvActionButton(
                    label = stringResource(R.string.action_generate_pin),
                    variant = TvButtonVariant.Tonal,
                    modifier = Modifier.focusRequester(initialFocusRequester),
                    onClick = onRegeneratePin,
                )
                TvActionButton(
                    label = stringResource(R.string.action_hide_qr_pin),
                    variant = TvButtonVariant.Outlined,
                    onClick = { onTogglePairingMode(false) },
                )
            }
        }
    } else {
        SettingsSectionCard(
            title = stringResource(R.string.settings_pairing_title),
            icon = Icons.Default.Link,
        ) {
            Text(
                text = stringResource(R.string.settings_pairing_disabled),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.settings_pairing_disabled_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.settings_local_address),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = endpointUrl,
                    style = MaterialTheme.typography.monoTitleMedium,
                    color = colors.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TvActionButton(
                label = stringResource(R.string.action_enable_pairing),
                icon = Icons.Default.Link,
                variant = TvButtonVariant.Primary,
                modifier = Modifier.focusRequester(initialFocusRequester),
                onClick = { onTogglePairingMode(true) },
            )
        }
    }
}

@Composable
private fun ConnectionQrCode(
    qrImage: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val qrModifier = modifier.aspectRatio(1f)
    if (qrImage != null) {
        Surface(
            modifier = qrModifier,
            color = colors.inverseSurface,
            shape = MaterialTheme.shapes.large,
        ) {
            Image(
                bitmap = qrImage,
                contentDescription = stringResource(R.string.cd_qr_connection),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
            )
        }
    } else {
        Surface(
            modifier = qrModifier,
            color = colors.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.settings_no_wifi),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ConnectionData(
    endpointUrl: String,
    pinState: PinState,
    pinSecondsLeft: Long,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_local_address),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = endpointUrl,
            style = MaterialTheme.typography.monoTitleMedium,
            color = colors.primary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.settings_pairing_pin),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
        TvPinDisplay(pin = pinState.pin)
        Text(
            text = stringResource(
                R.string.settings_pin_expires,
                pinSecondsLeft / 60,
                pinSecondsLeft % 60,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                R.string.settings_attempts_left,
                pinState.remainingAttempts,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun DisplaySection(
    deviceName: String,
    editedName: String,
    onEditedNameChange: (String) -> Unit,
    displayMode: VideoDisplayMode,
    sideImages: Map<SideImageSlot, String>,
    sideImageScale: Float,
    sideImageFit: SideImageFit,
    onSelectDisplayMode: (VideoDisplayMode) -> Unit,
    onPickSideImage: (SideImageSlot) -> Unit,
    onClearSideImage: (SideImageSlot) -> Unit,
    onChangeSideImageScale: (Float) -> Unit,
    onSelectSideImageFit: (SideImageFit) -> Unit,
    onSaveDeviceName: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val trimmedName = editedName.trim()
    val nameChanged = trimmedName.isNotEmpty() && trimmedName != deviceName

    SettingsSectionCard(
        title = stringResource(R.string.settings_video_mode),
        icon = Icons.Default.Tv,
    ) {
        TvOptionGroup(
            options = VideoDisplayMode.entries,
            selected = displayMode,
            label = { videoDisplayModeLabel(it) },
            onSelect = onSelectDisplayMode,
        )
    }

    if (displayMode == VideoDisplayMode.AMBIENT) {
        SettingsSectionCard(
            title = stringResource(R.string.settings_side_images_title),
            icon = Icons.Default.Tv,
        ) {
            val leftPath = sideImages[SideImageSlot.LEFT]
            val rightPath = sideImages[SideImageSlot.RIGHT]
            TvSettingRow(
                title = stringResource(R.string.side_left),
                supportingText = leftPath?.substringAfterLast('/')?.takeIf { it.isNotEmpty() },
                action = {
                    TvActionFlow {
                        TvActionButton(
                            label = stringResource(
                                if (leftPath != null) R.string.action_change_left
                                else R.string.action_choose_left,
                            ),
                            variant = TvButtonVariant.Outlined,
                            size = TvButtonSize.Compact,
                            onClick = { onPickSideImage(SideImageSlot.LEFT) },
                        )
                        if (leftPath != null) {
                            TvActionButton(
                                label = stringResource(R.string.action_remove_left),
                                variant = TvButtonVariant.Danger,
                                size = TvButtonSize.Compact,
                                onClick = { onClearSideImage(SideImageSlot.LEFT) },
                            )
                        }
                    }
                },
            )
            HorizontalDivider(color = colors.outlineVariant)
            TvSettingRow(
                title = stringResource(R.string.side_right),
                supportingText = rightPath?.substringAfterLast('/')?.takeIf { it.isNotEmpty() },
                action = {
                    TvActionFlow {
                        TvActionButton(
                            label = stringResource(
                                if (rightPath != null) R.string.action_change_right
                                else R.string.action_choose_right,
                            ),
                            variant = TvButtonVariant.Outlined,
                            size = TvButtonSize.Compact,
                            onClick = { onPickSideImage(SideImageSlot.RIGHT) },
                        )
                        if (rightPath != null) {
                            TvActionButton(
                                label = stringResource(R.string.action_remove_right),
                                variant = TvButtonVariant.Danger,
                                size = TvButtonSize.Compact,
                                onClick = { onClearSideImage(SideImageSlot.RIGHT) },
                            )
                        }
                    }
                },
            )
            HorizontalDivider(color = colors.outlineVariant)
            TvSettingRow(
                title = stringResource(R.string.settings_size),
                supportingText = stringResource(
                    R.string.settings_percent,
                    (sideImageScale * 100).toInt(),
                ),
                action = {
                    TvActionFlow {
                        TvActionButton(
                            label = "−",
                            variant = TvButtonVariant.Outlined,
                            size = TvButtonSize.Compact,
                            onClick = { onChangeSideImageScale(sideImageScale - 0.1f) },
                        )
                        TvActionButton(
                            label = "+",
                            variant = TvButtonVariant.Outlined,
                            size = TvButtonSize.Compact,
                            onClick = { onChangeSideImageScale(sideImageScale + 0.1f) },
                        )
                    }
                },
            )
            Text(
                text = stringResource(R.string.settings_view),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            TvOptionGroup(
                options = SideImageFit.entries,
                selected = sideImageFit,
                label = { sideImageFitLabel(it) },
                onSelect = onSelectSideImageFit,
            )
        }
    }

    SettingsSectionCard(
        title = stringResource(R.string.settings_screen_name),
        icon = Icons.Default.Edit,
    ) {
        Text(
            text = stringResource(R.string.settings_screen_name_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        TvTextField(
            value = editedName,
            onValueChange = onEditedNameChange,
            label = stringResource(R.string.settings_name_field_label),
            leadingIcon = Icons.Default.Tv,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TvActionButton(
                label = stringResource(R.string.action_save),
                icon = Icons.Default.Check,
                variant = TvButtonVariant.Primary,
                enabled = nameChanged,
                onClick = onSaveDeviceName,
            )
        }
    }
}

@Composable
private fun ClientsSection(
    pairedClients: List<PairedClient>,
    onRevokeClient: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    SettingsSectionCard(
        title = stringResource(R.string.settings_paired_clients, pairedClients.size),
        icon = Icons.Default.Link,
    ) {
        if (pairedClients.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_no_clients),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        } else {
            pairedClients.forEachIndexed { index, client ->
                TvSettingRow(
                    title = client.deviceName,
                    supportingText = stringResource(R.string.settings_client_id, client.id),
                    icon = Icons.Default.Link,
                    action = {
                        TvActionButton(
                            label = stringResource(R.string.action_revoke),
                            variant = TvButtonVariant.Danger,
                            size = TvButtonSize.Compact,
                            onClick = { onRevokeClient(client.id) },
                        )
                    },
                )
                if (index != pairedClients.lastIndex) {
                    HorizontalDivider(color = colors.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsSection(
    logs: List<String>,
    lastError: String?,
    onClearLogs: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    SettingsSectionCard(
        title = stringResource(R.string.settings_diagnostics_title),
        icon = Icons.Default.Warning,
        variant = TvCardVariant.Flat,
        action = {
            TvActionButton(
                label = stringResource(R.string.action_clear),
                variant = TvButtonVariant.Outlined,
                size = TvButtonSize.Compact,
                onClick = onClearLogs,
            )
        },
    ) {
        if (lastError != null) {
            Text(
                text = stringResource(R.string.settings_last_error, lastError),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
            )
        }
        if (logs.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_logs_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                logs.asReversed().forEach { line ->
                    val isError = line.contains("[ERROR") || line.contains("[CRASH")
                    Text(
                        text = line,
                        color = if (isError) colors.error else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.monoLabelSmall,
                    )
                }
            }
        }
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

@Composable
private fun SettingsPreviewContent(
    initialSection: SettingsSection,
    withVideo: Boolean,
) {
    PlayerTheme {
        SettingsOverlayContent(
            deviceName = "ScreenLoop TV",
            ipAddress = "192.168.1.50",
            pinState = PinState(
                pin = "123456",
                expiresAtEpochMs = System.currentTimeMillis() + 125_000L,
            ),
            pairedClients = listOf(
                PairedClient(
                    id = "a1b2c3d4",
                    deviceName = "Pixel de Ana",
                    token = "preview-token",
                    pairedAtEpochMs = 0L,
                ),
            ),
            playerStatus = PlayerStatusResponse(isPlaying = withVideo),
            freeSpaceBytes = 2L * 1024L * 1024L * 1024L,
            totalSpaceBytes = 8L * 1024L * 1024L * 1024L,
            playlistCount = if (withVideo) 3 else 0,
            logs = listOf(
                "2026-12-19 10:00:00 [INFO/Server] Servidor iniciado",
                "2026-12-19 10:01:00 [INFO/Player] Reproduciendo video",
            ),
            pairingMode = true,
            displayMode = VideoDisplayMode.AMBIENT,
            sideImages = if (withVideo) {
                mapOf(
                    SideImageSlot.LEFT to "/storage/emulated/0/Download/izquierda.png",
                    SideImageSlot.RIGHT to "/storage/emulated/0/Download/derecha.png",
                )
            } else {
                emptyMap()
            },
            sideImageScale = 1f,
            sideImageFit = SideImageFit.FIT,
            onSelectDisplayMode = {},
            onPickSideImage = {},
            onClearSideImage = {},
            onChangeSideImageScale = {},
            onSelectSideImageFit = {},
            onTogglePairingMode = {},
            onSaveDeviceName = {},
            onRegeneratePin = {},
            onRevokeClient = {},
            onClearLogs = {},
            onClose = {},
            initialSection = initialSection,
        )
    }
}

@Preview(name = "Ajustes 960x540", widthDp = 960, heightDp = 540, showBackground = true)
@Preview(name = "Ajustes 870x390", widthDp = 870, heightDp = 390, showBackground = true)
@Composable
private fun SettingsOverlayPreview() {
    SettingsPreviewContent(
        initialSection = SettingsSection.CONNECTION,
        withVideo = true,
    )
}

@Preview(name = "Pantalla con video 960x540", widthDp = 960, heightDp = 540, showBackground = true)
@Preview(name = "Pantalla con video 640x360", widthDp = 640, heightDp = 360, showBackground = true)
@Preview(name = "Pantalla con video 360x640", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun SettingsDisplayWithVideoPreview() {
    SettingsPreviewContent(
        initialSection = SettingsSection.DISPLAY,
        withVideo = true,
    )
}

@Preview(name = "Pantalla sin video 960x540", widthDp = 960, heightDp = 540, showBackground = true)
@Preview(name = "Pantalla sin video 640x360", widthDp = 640, heightDp = 360, showBackground = true)
@Preview(name = "Pantalla sin video 360x640", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun SettingsDisplayWithoutVideoPreview() {
    SettingsPreviewContent(
        initialSection = SettingsSection.DISPLAY,
        withVideo = false,
    )
}
