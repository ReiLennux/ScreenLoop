package org.screenloop.controller.ui

import android.net.Uri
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.screenloop.controller.R
import org.screenloop.controller.ui.components.ScreenLoopTextField
import org.screenloop.controller.ui.theme.monoBodySmall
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
    onPickSideImage: (String) -> Unit,
    onDeleteSideImage: (String) -> Unit,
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
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            onPlayerAction(ScreenLoopProtocol.ACTION_RELOAD)
                            onRefresh()
                        },
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.cd_reload),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onPickVideo,
                icon = { Icon(Icons.Default.Upload, contentDescription = null) },
                text = { Text(stringResource(R.string.action_upload_video)) },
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
                        addControlItems(
                            state = state,
                            uploadState = uploadState,
                            onPlayerAction = onPlayerAction,
                            onPickSideImage = onPickSideImage,
                            onDeleteSideImage = onDeleteSideImage,
                        )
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
                    addControlItems(
                        state = state,
                        uploadState = uploadState,
                        onPlayerAction = onPlayerAction,
                        onPickSideImage = onPickSideImage,
                        onDeleteSideImage = onDeleteSideImage,
                    )
                    addPlaylistItems(state, onToggleItem, onMoveItem) { pendingDelete = it }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            modifier = Modifier.imePadding(),
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .imePadding(),
                ) {
                    Text(stringResource(R.string.dialog_delete_message, target.title))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteVideo(target.id)
                        pendingDelete = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private fun LazyListScope.addControlItems(
    state: ScreenDetailUiState,
    uploadState: UploadProgressUi?,
    onPlayerAction: (String) -> Unit,
    onPickSideImage: (String) -> Unit,
    onDeleteSideImage: (String) -> Unit,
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
                            stringResource(
                                R.string.upload_progress,
                                uploadState.title,
                                uploadState.percent,
                            )
                        } else {
                            uploadState.error ?: uploadState.title
                        },
                        style = MaterialTheme.typography.titleSmall,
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

    item {
        SideImagesCard(
            state = state,
            onPickSideImage = onPickSideImage,
            onDeleteSideImage = onDeleteSideImage,
        )
    }
}

@Composable
private fun SideImagesCard(
    state: ScreenDetailUiState,
    onPickSideImage: (String) -> Unit,
    onDeleteSideImage: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.side_images_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.side_images_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SideImageSlotRow(
                title = stringResource(R.string.side_image_left),
                configured = state.sideImages.left.configured,
                busy = state.sideImageBusySlot == ScreenLoopProtocol.SIDE_IMAGE_SLOT_LEFT,
                onPick = { onPickSideImage(ScreenLoopProtocol.SIDE_IMAGE_SLOT_LEFT) },
                onDelete = { onDeleteSideImage(ScreenLoopProtocol.SIDE_IMAGE_SLOT_LEFT) },
            )
            SideImageSlotRow(
                title = stringResource(R.string.side_image_right),
                configured = state.sideImages.right.configured,
                busy = state.sideImageBusySlot == ScreenLoopProtocol.SIDE_IMAGE_SLOT_RIGHT,
                onPick = { onPickSideImage(ScreenLoopProtocol.SIDE_IMAGE_SLOT_RIGHT) },
                onDelete = { onDeleteSideImage(ScreenLoopProtocol.SIDE_IMAGE_SLOT_RIGHT) },
            )
            state.sideImageError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SideImageSlotRow(
    title: String,
    configured: Boolean,
    busy: Boolean,
    onPick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(
                    if (configured) R.string.side_image_configured
                    else R.string.side_image_empty,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
            )
        } else {
            IconButton(onClick = onPick) {
                Icon(
                    imageVector = Icons.Default.Upload,
                    contentDescription = stringResource(R.string.cd_pick_side_image, title),
                )
            }
            if (configured) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.cd_delete_side_image, title),
                    )
                }
            }
        }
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
            text = stringResource(R.string.playlist_title, state.playlistItems.size),
            style = MaterialTheme.typography.titleMedium,
        )
    }

    if (state.playlistItems.isEmpty()) {
        item {
            Text(
                text = stringResource(R.string.playlist_empty),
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
                            style = MaterialTheme.typography.titleSmall,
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
                        Icon(
                            Icons.Default.ArrowUpward,
                            contentDescription = stringResource(R.string.cd_move_up),
                        )
                    }
                    IconButton(
                        enabled = index < state.playlistItems.lastIndex,
                        onClick = { onMoveItem(index, 1) },
                    ) {
                        Icon(
                            Icons.Default.ArrowDownward,
                            contentDescription = stringResource(R.string.cd_move_down),
                        )
                    }
                    Switch(
                        checked = item.enabled,
                        onCheckedChange = { onToggleItem(item.id) },
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { onRequestDelete(item) }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.cd_delete_video),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceControlCard(
    state: ScreenDetailUiState,
    onPlayerAction: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val status = state.playerStatus
            val isPlaying = status?.isPlaying == true
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = state.screen.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            status == null -> stringResource(R.string.status_no_connection)
                            else -> {
                                val title = status.currentTitle
                                    ?: stringResource(R.string.status_nothing_playing)
                                stringResource(
                                    if (isPlaying) R.string.status_playing_title
                                    else R.string.status_paused_title,
                                    title,
                                )
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = { onPlayerAction(ScreenLoopProtocol.ACTION_NEXT) },
                        modifier = Modifier.size(44.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.SkipNext,
                                contentDescription = stringResource(R.string.cd_next),
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            onPlayerAction(
                                if (isPlaying) ScreenLoopProtocol.ACTION_PAUSE
                                else ScreenLoopProtocol.ACTION_PLAY,
                            )
                        },
                        modifier = Modifier.size(60.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.cd_pause else R.string.cd_play,
                                ),
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }
            }
            val metaParts = mutableListOf(
                stringResource(R.string.meta_ip, state.screen.host, state.screen.port),
            )
            state.info?.let {
                metaParts += stringResource(
                    R.string.meta_free_space,
                    formatBytes(it.freeSpaceBytes),
                    formatBytes(it.totalSpaceBytes),
                )
            }
            val meta = metaParts.joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.monoBodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
        title = { Text(stringResource(R.string.dialog_upload_title)) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.dialog_upload_message))
                ScreenLoopTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = stringResource(R.string.field_video_title),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(uri, title) }) {
                Text(stringResource(R.string.action_upload))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return stringResource(R.string.bytes_zero)
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, stringResource(R.string.bytes_gb), mb / 1024.0)
    } else {
        String.format(Locale.US, stringResource(R.string.bytes_mb), mb)
    }
}
