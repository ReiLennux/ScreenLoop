package org.screenloop.player.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.screenloop.player.R
import org.screenloop.player.data.PairedClient
import org.screenloop.player.data.PinState
import org.screenloop.player.data.SideImageFit
import org.screenloop.player.data.SideImageSlot
import org.screenloop.player.data.VideoDisplayMode
import org.screenloop.shared.PlayerStatusResponse
import org.screenloop.shared.ScreenLoopProtocol

/**
 * D-pad navigable Settings & Diagnostics overlay for Fire TV remote control.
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
    var editedName by remember(deviceName) { mutableStateOf(deviceName) }
    var showDiagnostics by remember { mutableStateOf(false) }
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

    val qrBitmap = remember(ipAddress, pairingMode) {
        if (pairingMode) {
            ipAddress?.let {
                QrCodeGenerator.generateBitmap(
                    ScreenLoopProtocol.formatEndpointUrl(it, ScreenLoopProtocol.DEFAULT_PORT),
                )
            }
        } else {
            null
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE60B1120)),
    ) {
        // Scale for HD, Full HD and 4K panels and keep content inside the
        // overscan-safe area of the TV.
        val base = minOf(maxWidth.value, maxHeight.value)
        val scale = (base / 768f).coerceIn(0.8f, 1.35f)
        val safePadding = (base * 0.035f).coerceIn(16f, 40f).dp
        val qrSize = (base * 0.18f).coerceIn(110f, 180f).dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(safePadding),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        color = Color.White,
                        fontSize = (24 * scale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val statusText = stringResource(
                        if (playerStatus.isPlaying) R.string.status_playing
                        else R.string.status_standby,
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_status,
                            statusText,
                            playlistCount,
                            formatBytes(freeSpaceBytes),
                            formatBytes(totalSpaceBytes),
                        ),
                        color = Color(0xFF94A3B8),
                        fontSize = (13 * scale).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Left Panel: Connection, QR, PIN, Device Name
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    color = Color(0xFF1E293B),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (pairingMode) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (qrBitmap != null) {
                                    Image(
                                        bitmap = qrBitmap.asImageBitmap(),
                                        contentDescription = stringResource(R.string.cd_qr_connection),
                                        modifier = Modifier
                                            .size(qrSize)
                                            .background(Color.White, RoundedCornerShape(8.dp))
                                            .padding((6 * scale).dp),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(qrSize)
                                            .background(Color(0xFF334155), RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            stringResource(R.string.settings_no_wifi),
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 13.sp,
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        stringResource(R.string.settings_local_address),
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                    )
                                    Text(
                                        text = endpointUrl,
                                        color = Color(0xFF38BDF8),
                                        fontSize = (18 * scale).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        stringResource(R.string.settings_pairing_pin),
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                    )
                                    Text(
                                        text = pinState.pin.chunked(3).joinToString(" "),
                                        color = Color(0xFFFACC15),
                                        fontSize = (32 * scale).sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.settings_pin_expires,
                                            pinSecondsLeft / 60,
                                            pinSecondsLeft % 60,
                                        ),
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.settings_attempts_left,
                                            pinState.remainingAttempts,
                                        ),
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        TvActionButton(
                                            label = stringResource(R.string.action_generate_pin),
                                            onClick = onRegeneratePin,
                                        )
                                        TvActionButton(
                                            label = stringResource(R.string.action_hide_qr_pin),
                                            onClick = { onTogglePairingMode(false) },
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_pairing_disabled),
                                    color = Color.White,
                                    fontSize = (18 * scale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.settings_pairing_disabled_hint),
                                    color = Color(0xFF94A3B8),
                                    fontSize = 14.sp,
                                )
                                TvActionButton(
                                    label = stringResource(R.string.action_enable_pairing),
                                    isPrimary = true,
                                    onClick = { onTogglePairingMode(true) },
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.settings_video_mode),
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VideoDisplayMode.entries.forEach { mode ->
                                    val modeLabel = videoDisplayModeLabel(mode)
                                    TvActionButton(
                                        label = if (displayMode == mode) {
                                            stringResource(R.string.settings_selected_item, modeLabel)
                                        } else {
                                            modeLabel
                                        },
                                        isPrimary = displayMode == mode,
                                        onClick = { onSelectDisplayMode(mode) },
                                    )
                                }
                            }
                            Text(
                                stringResource(R.string.settings_screen_name),
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = editedName,
                                    onValueChange = { editedName = it },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = Color(0xFF38BDF8),
                                        unfocusedBorderColor = Color(0xFF475569),
                                    ),
                                )
                                TvActionButton(
                                    label = stringResource(R.string.action_save),
                                    onClick = { onSaveDeviceName(editedName) },
                                )
                            }
                        }
                    }
                }

                // Right Panel: Paired Controllers OR Diagnostic Logs
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    color = Color(0xFF1E293B),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (!showDiagnostics) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                        ) {
                            if (displayMode == VideoDisplayMode.AMBIENT) {
                                Text(
                                    text = stringResource(R.string.settings_side_images_title),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TvActionButton(
                                        label = stringResource(
                                            if (sideImages.containsKey(SideImageSlot.LEFT)) {
                                                R.string.action_change_left
                                            } else {
                                                R.string.action_choose_left
                                            },
                                        ),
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
                                        onClick = { onPickSideImage(SideImageSlot.RIGHT) },
                                    )
                                }
                                if (sideImages.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (sideImages.containsKey(SideImageSlot.LEFT)) {
                                            TvActionButton(
                                                label = stringResource(R.string.action_remove_left),
                                                onClick = { onClearSideImage(SideImageSlot.LEFT) },
                                            )
                                        }
                                        if (sideImages.containsKey(SideImageSlot.RIGHT)) {
                                            TvActionButton(
                                                label = stringResource(R.string.action_remove_right),
                                                onClick = { onClearSideImage(SideImageSlot.RIGHT) },
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        stringResource(R.string.settings_size),
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                    )
                                    TvActionButton(
                                        label = "−",
                                        onClick = { onChangeSideImageScale(sideImageScale - 0.1f) },
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.settings_percent,
                                            (sideImageScale * 100).toInt(),
                                        ),
                                        color = Color.White,
                                        fontSize = 13.sp,
                                    )
                                    TvActionButton(
                                        label = "+",
                                        onClick = { onChangeSideImageScale(sideImageScale + 0.1f) },
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.settings_view),
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                    )
                                    SideImageFit.entries.forEach { fit ->
                                        val fitLabel = sideImageFitLabel(fit)
                                        TvActionButton(
                                            label = if (sideImageFit == fit) {
                                                stringResource(R.string.settings_selected_item, fitLabel)
                                            } else {
                                                fitLabel
                                            },
                                            isPrimary = sideImageFit == fit,
                                            onClick = { onSelectSideImageFit(fit) },
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                            Text(
                                text = stringResource(
                                    R.string.settings_paired_clients,
                                    pairedClients.size,
                                ),
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (pairedClients.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_no_clients),
                                        color = Color(0xFF94A3B8),
                                        fontSize = 14.sp,
                                    )
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(pairedClients, key = { it.id }) { client ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column {
                                                Text(client.deviceName, color = Color.White, fontWeight = FontWeight.Medium)
                                                Text(
                                                    stringResource(R.string.settings_client_id, client.id),
                                                    color = Color(0xFF64748B),
                                                    fontSize = 12.sp,
                                                )
                                            }
                                            TvActionButton(
                                                label = stringResource(R.string.action_revoke),
                                                onClick = { onRevokeClient(client.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_diagnostics_title),
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                TvActionButton(
                                    label = stringResource(R.string.action_clear),
                                    onClick = onClearLogs,
                                )
                            }
                            val lastError = playerStatus.lastError
                            if (lastError != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(
                                        R.string.settings_last_error,
                                        lastError,
                                    ),
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 12.sp,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                reverseLayout = true,
                            ) {
                                items(logs.asReversed()) { line ->
                                    Text(
                                        text = line,
                                        color = if (line.contains("[ERROR") || line.contains("[CRASH")) {
                                            Color(0xFFFCA5A5)
                                        } else {
                                            Color(0xFFCBD5E1)
                                        },
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused) Color(0xFFFACC15) else Color.Transparent

    if (isPrimary) {
        Button(
            onClick = onClick,
            modifier = modifier
                .onFocusChanged { focused = it.isFocused }
                .border(2.dp, borderColor, CircleShape),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (focused) Color(0xFF0284C7) else Color(0xFF0EA5E9),
                contentColor = Color.White,
            ),
        ) {
            Text(label, fontWeight = FontWeight.SemiBold)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier
                .onFocusChanged { focused = it.isFocused }
                .border(2.dp, borderColor, CircleShape),
            border = BorderStroke(1.dp, if (focused) Color(0xFFFACC15) else Color(0xFF475569)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (focused) Color(0xFF334155) else Color.Transparent,
                contentColor = Color.White,
            ),
        ) {
            Text(label)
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
