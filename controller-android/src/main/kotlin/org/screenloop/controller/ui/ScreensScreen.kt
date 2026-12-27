package org.screenloop.controller.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.screenloop.controller.R
import org.screenloop.controller.data.DiscoveredTv
import org.screenloop.controller.data.SavedScreen
import org.screenloop.controller.ui.components.ScreenLoopTextField
import org.screenloop.controller.ui.theme.monoBodyLarge
import org.screenloop.controller.ui.theme.monoBodySmall
import org.screenloop.shared.Response

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreensScreen(
    savedScreens: List<SavedScreen>,
    discoveredTvs: List<DiscoveredTv>,
    isScanning: Boolean,
    pairTarget: PairTarget?,
    pairing: Response<Unit>,
    pairingPin: String,
    onEvent: (ScreensFormEvent) -> Unit,
    onRefreshDiscovery: () -> Unit,
    onScanQrClick: () -> Unit,
    onSelectScreen: (SavedScreen) -> Unit,
    onDeleteScreen: (String) -> Unit,
    onAboutClick: () -> Unit,
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = onRefreshDiscovery) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.cd_search_tvs),
                        )
                    }
                    IconButton(onClick = onScanQrClick) {
                        Icon(
                            Icons.Default.QrCodeScanner,
                            contentDescription = stringResource(R.string.cd_scan_qr),
                        )
                    }
                    IconButton(onClick = { onEvent(ScreensFormEvent.ManualAddressDialogOpened) }) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(R.string.cd_manual_ip),
                        )
                    }
                    IconButton(onClick = onAboutClick) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = stringResource(R.string.cd_about),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val scanQrLabel = stringResource(R.string.action_scan_qr)
                val manualIpLabel = stringResource(R.string.action_manual_ip)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onScanQrClick,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(scanQrLabel)
                    }
                    OutlinedButton(
                        onClick = { onEvent(ScreensFormEvent.ManualAddressDialogOpened) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(manualIpLabel)
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.screens_my_title, savedScreens.size),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            if (savedScreens.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.screens_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(savedScreens, key = { it.deviceId }) { screen ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectScreen(screen) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Tv, contentDescription = null)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    screen.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${screen.host}:${screen.port}",
                                    style = MaterialTheme.typography.monoBodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onDeleteScreen(screen.deviceId) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.cd_forget_tv),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.screens_network_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (isScanning) {
                        Text(
                            text = stringResource(R.string.screens_searching),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (isScanning) {
                item { LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            if (discoveredTvs.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.screens_no_discovered),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(discoveredTvs, key = { "${it.host}:${it.port}" }) { tv ->
                    val alreadySaved = savedScreens.find { it.host == tv.host && it.port == tv.port }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (alreadySaved != null) {
                                    onSelectScreen(alreadySaved)
                                } else {
                                    onEvent(
                                        ScreensFormEvent.PairRequested(
                                            host = tv.host,
                                            port = tv.port,
                                            label = tv.serviceName,
                                        ),
                                    )
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    tv.serviceName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${tv.host}:${tv.port}",
                                    style = MaterialTheme.typography.monoBodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Button(
                                onClick = {
                                    if (alreadySaved != null) {
                                        onSelectScreen(alreadySaved)
                                    } else {
                                        onEvent(
                                            ScreensFormEvent.PairRequested(
                                                host = tv.host,
                                                port = tv.port,
                                                label = tv.serviceName,
                                            ),
                                        )
                                    }
                                },
                            ) {
                                Text(
                                    stringResource(
                                        if (alreadySaved != null) R.string.action_open
                                        else R.string.action_link,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (pairTarget != null) {
        PairingPinDialog(
            target = pairTarget,
            pin = pairingPin,
            error = (pairing as? Response.Error)?.message,
            isLoading = pairing is Response.Loading,
            onValueChange = { onEvent(ScreensFormEvent.PinChanged(it)) },
            onSubmit = { onEvent(ScreensFormEvent.PinSubmitted) },
            onDismiss = { onEvent(ScreensFormEvent.PairingDismissed) },
        )
    }
}

/**
 * Diálogo de conexión por IP manual, controlado por el ViewModel.
 *
 * @param value dirección escrita hasta el momento.
 * @param errorMessage mensaje de validación o `null` si no hay error.
 * @param onValueChange notifica cada cambio del campo.
 * @param onConfirm confirma el formulario.
 * @param onDismiss cierra el diálogo.
 */
@Composable
fun ManualIpDialog(
    value: String,
    errorMessage: String?,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = { Text(stringResource(R.string.dialog_connect_ip_title)) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.dialog_connect_ip_message))
                ScreenLoopTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = stringResource(R.string.field_ip_or_url),
                    errorMessage = errorMessage,
                    textStyle = MaterialTheme.typography.monoBodyLarge,
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.action_continue))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun PairingPinDialog(
    target: PairTarget,
    pin: String,
    error: String?,
    isLoading: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = { Text(stringResource(R.string.dialog_pair_title, target.label)) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.dialog_pair_message, target.host, target.port))
                ScreenLoopTextField(
                    value = pin,
                    onValueChange = onValueChange,
                    label = stringResource(R.string.field_pin),
                    keyboardType = KeyboardType.Number,
                    textStyle = MaterialTheme.typography.monoBodyLarge,
                )
                if (error != null) {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (isLoading) {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading && pin.length == Validations.PIN_LENGTH,
                onClick = onSubmit,
            ) {
                Text(stringResource(R.string.action_link))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
