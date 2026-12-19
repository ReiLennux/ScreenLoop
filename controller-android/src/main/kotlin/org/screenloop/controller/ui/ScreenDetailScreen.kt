package org.screenloop.controller.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.screenloop.controller.ui.components.ScreenLoopTextField
import org.screenloop.shared.PlaylistItem
import org.screenloop.shared.Response
import org.screenloop.shared.ScreenLoopProtocol
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenDetailScreen(
    state: ScreenDetailUiState,
    uploadState: UploadProgressUi?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onPickVideo: () -> Unit,
    onPlayerAction: (String) -> Unit,
    onToggleItem: (String) -> Unit,
    onMoveItem: (index: Int, delta: Int) -> Unit,
    onDeleteVideo: (String) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<PlaylistItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.screen.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualizar")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onPickVideo,
                icon = { Icon(Icons.Default.Upload, contentDescription = null) },
                text = { Text("Subir video") },
            )
        },
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Wide layouts (tablets, foldables, landscape phones) show the player
            // controls and the playlist side by side; narrow phones stack them.
            val isWide = maxWidth >= 600.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .imePadding(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 16.dp,
                            end = 6.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        addControlItems(state, uploadState, onPlayerAction)
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .imePadding(),
                        contentPadding = PaddingValues(
                            start = 6.dp,
                            top = 16.dp,
                            end = 16.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        addPlaylistItems(state, onToggleItem, onMoveItem) { pendingDelete = it }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 16.dp,
                        end = 16.dp,
                        bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    addControlItems(state, uploadState, onPlayerAction)
                    addPlaylistItems(state, onToggleItem, onMoveItem) { pendingDelete = it }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            modifier = Modifier.imePadding(),
            title = { Text("Eliminar video") },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .imePadding(),
                ) {
                    Text("¿Borrar '${target.title}' de la Fire TV?")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteVideo(target.id)
                        pendingDelete = null
                    },
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
            },
        )
    }
}

private fun LazyListScope.addControlItems(
    state: ScreenDetailUiState,
    uploadState: UploadProgressUi?,
    onPlayerAction: (String) -> Unit,
) {
    when (val status = state.status) {
        is Response.Loading -> item {
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        is Response.Error -> item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                Text(
                    text = status.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        // Idle y Success no dibujan nada: la lista se pinta con los datos.
        else -> Unit
    }

    if (uploadState != null) {
        item {
            Card {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (uploadState.isRunning) {
                            "Subiendo: ${uploadState.title} (${uploadState.percent}%)"
                        } else {
                            uploadState.error ?: uploadState.title
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (uploadState.isRunning) {
                        LinearWavyProgressIndicator(
                            progress = { uploadState.percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    item {
        DeviceControlCard(state, onPlayerAction)
    }
}

private fun LazyListScope.addPlaylistItems(
    state: ScreenDetailUiState,
    onToggleItem: (String) -> Unit,
    onMoveItem: (index: Int, delta: Int) -> Unit,
    onRequestDelete: (PlaylistItem) -> Unit,
) {
    item {
        Text(
            text = "Playlist (${state.playlistItems.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }

    if (state.playlistItems.isEmpty()) {
        item {
            Text(
                text = "La playlist está vacía. Pulsa 'Subir video' para enviar un MP4 a la Fire TV.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        itemsIndexed(state.playlistItems, key = { _, item -> item.id }) { index, item ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            item.file,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        enabled = index > 0,
                        onClick = { onMoveItem(index, -1) },
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Subir")
                    }
                    IconButton(
                        enabled = index < state.playlistItems.lastIndex,
                        onClick = { onMoveItem(index, 1) },
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Bajar")
                    }
                    Switch(
                        checked = item.enabled,
                        onCheckedChange = { onToggleItem(item.id) },
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { onRequestDelete(item) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Borrar video")
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceControlCard(
    state: ScreenDetailUiState,
    onPlayerAction: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val info = state.info
            val status = state.playerStatus
            Text(
                text = "${state.screen.host}:${state.screen.port}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (info != null) {
                Text(
                    text = "Espacio libre: ${formatBytes(info.freeSpaceBytes)} / ${formatBytes(info.totalSpaceBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (status != null) {
                val nowPlaying = status.currentTitle ?: "Sin reproducción activa"
                Text(
                    text = "${if (status.isPlaying) "Reproduciendo" else "Pausado"}: $nowPlaying",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }

            ButtonGroup(
                modifier = Modifier.fillMaxWidth(),
                overflowIndicator = { menuState ->
                    ButtonGroupDefaults.OverflowIndicator(menuState)
                },
            ) {
                customItem(
                    buttonGroupContent = {
                        OutlinedButton(
                            onClick = { onPlayerAction(ScreenLoopProtocol.ACTION_PLAY) },
                            modifier = Modifier.weight(1f),
                            shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Reproducir")
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text("Reproducir") },
                            onClick = {
                                onPlayerAction(ScreenLoopProtocol.ACTION_PLAY)
                                menuState.dismiss()
                            },
                        )
                    },
                )
                customItem(
                    buttonGroupContent = {
                        OutlinedButton(
                            onClick = { onPlayerAction(ScreenLoopProtocol.ACTION_PAUSE) },
                            modifier = Modifier.weight(1f),
                            shape = ShapeDefaults.Small,
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = "Pausar")
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text("Pausar") },
                            onClick = {
                                onPlayerAction(ScreenLoopProtocol.ACTION_PAUSE)
                                menuState.dismiss()
                            },
                        )
                    },
                )
                customItem(
                    buttonGroupContent = {
                        OutlinedButton(
                            onClick = { onPlayerAction(ScreenLoopProtocol.ACTION_NEXT) },
                            modifier = Modifier.weight(1f),
                            shape = ShapeDefaults.Small,
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Siguiente")
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text("Siguiente") },
                            onClick = {
                                onPlayerAction(ScreenLoopProtocol.ACTION_NEXT)
                                menuState.dismiss()
                            },
                        )
                    },
                )
                customItem(
                    buttonGroupContent = {
                        OutlinedButton(
                            onClick = { onPlayerAction(ScreenLoopProtocol.ACTION_RELOAD) },
                            modifier = Modifier.weight(1f),
                            shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Recargar")
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text("Recargar") },
                            onClick = {
                                onPlayerAction(ScreenLoopProtocol.ACTION_RELOAD)
                                menuState.dismiss()
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun VideoTitlePromptDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (Uri, String) -> Unit,
) {
    var title by remember(uri) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = { Text("Enviar video a la TV") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Puedes poner un título para identificar este video en la playlist (opcional).")
                ScreenLoopTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Título (ej. Promo verano)",
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(uri, title) }) {
                Text("Subir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.1f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.0f MB", mb)
    }
}
