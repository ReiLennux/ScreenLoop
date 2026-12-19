package org.screenloop.controller.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.screenloop.controller.data.DiscoveredTv
import org.screenloop.controller.data.SavedScreen
import org.screenloop.controller.ui.components.ScreenLoopTextField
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
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "ScreenLoop Control",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = onRefreshDiscovery) {
                        Icon(Icons.Default.Refresh, contentDescription = "Buscar TVs")
                    }
                    IconButton(onClick = onScanQrClick) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Escanear QR")
                    }
                    IconButton(onClick = { onEvent(ScreensFormEvent.ManualAddressDialogOpened) }) {
                        Icon(Icons.Default.Add, contentDescription = "IP manual")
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
                ButtonGroup(
                    modifier = Modifier.fillMaxWidth(),
                    overflowIndicator = { menuState ->
                        ButtonGroupDefaults.OverflowIndicator(menuState)
                    },
                ) {
                    clickableItem(
                        onClick = onScanQrClick,
                        label = "Escanear QR",
                        icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null) },
                        weight = 1f,
                    )
                    clickableItem(
                        onClick = { onEvent(ScreensFormEvent.ManualAddressDialogOpened) },
                        label = "IP manual",
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        weight = 1f,
                    )
                }
            }

            item {
                Text(
                    text = "Mis pantallas (${savedScreens.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (savedScreens.isEmpty()) {
                item {
                    Text(
                        text = "No tienes pantallas vinculadas todavía. Selecciona una Fire TV detectada abajo o escanea su QR.",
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
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onDeleteScreen(screen.deviceId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Olvidar TV")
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
                        text = "Pantallas en la red (mDNS)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (isScanning) {
                        Text(
                            text = "Buscando...",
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
                        text = "No se han detectado TVs por mDNS aún. Si tu router bloquea mDNS, usa Escanear QR o IP manual.",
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
                                    style = MaterialTheme.typography.bodySmall,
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
                                Text(if (alreadySaved != null) "Abrir" else "Vincular")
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
        title = { Text("Conectar por IP") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Ingresa la IP o URL mostrada en la pantalla de la Fire TV (ej. 192.168.1.50:8765).")
                ScreenLoopTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = "IP o URL",
                    errorMessage = errorMessage,
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Continuar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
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
        title = { Text("Vincular con ${target.label}") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Introduce el PIN de 6 dígitos que aparece en la Fire TV " +
                        "(${target.host}:${target.port}). Si no lo ves, activa el modo emparejamiento en Ajustes de la TV.",
                )
                ScreenLoopTextField(
                    value = pin,
                    onValueChange = onValueChange,
                    label = "PIN (6 dígitos)",
                    keyboardType = KeyboardType.Number,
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
                Text("Vincular")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
