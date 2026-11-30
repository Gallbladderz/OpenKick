/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.data.local.ChatDownloadStatus
import com.gallbladderz.openkick.core.data.local.DownloadEntity
import com.gallbladderz.openkick.core.data.local.DownloadMediaType
import com.gallbladderz.openkick.core.data.local.DownloadStatus
import com.gallbladderz.openkick.core.player.VodPlaybackProgress
import com.gallbladderz.openkick.core.player.PlayerExpandedState
import com.gallbladderz.openkick.core.player.vodProgressKey
import com.gallbladderz.openkick.core.ui.utils.formatTime
import com.gallbladderz.openkick.features.player.components.RecordedInfoPanel
import com.gallbladderz.openkick.features.player.components.RecordedPlayerPlaceholder
import com.gallbladderz.openkick.features.player.components.chat.OfflineChatReplayPanel
import com.gallbladderz.openkick.features.player.components.RecordedPlayerScreen
import com.gallbladderz.openkick.features.player.components.RecordedShareButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun DownloadsScreen(onBack: () -> Unit, onPlay: (String) -> Unit) {
    val repository = koinInject<DownloadsRepository>()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloads by repository.downloads.collectAsStateWithLifecycle(initialValue = null)
    var sharing by remember { mutableStateOf<String?>(null) }
    val hasActive = downloads.orEmpty().any { it.status.isActive() || it.isChatDownloading() }
    LaunchedEffect(hasActive) {
        do {
            repository.reconcile()
            if (hasActive) delay(2_000)
        } while (hasActive)
    }
    DownloadsContent(
        downloads = downloads,
        sharing = sharing,
        onBack = onBack,
        onPlay = onPlay,
        onCancel = { id -> scope.launch { runDownloadAction(context) { repository.cancel(id) } } },
        onRetry = { id -> scope.launch { runDownloadAction(context) { repository.retry(id) } } },
        onRetryChat = { id -> scope.launch { runDownloadAction(context) { repository.retryChat(id) } } },
        onDelete = { id -> scope.launch { runDownloadAction(context) { repository.delete(id) } } },
        onShare = { entry ->
            if (sharing == null) {
                sharing = entry.id
                scope.launch {
                    try {
                        runDownloadAction(context) {
                            context.startActivity(Intent.createChooser(repository.share(entry), null))
                        }
                    } finally {
                        sharing = null
                    }
                }
            }
        }
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun OfflineDownloadScreen(
    id: String,
    dragState: AnchoredDraggableState<PlayerExpandedState>,
    onBack: () -> Unit
) {
    val repository = koinInject<DownloadsRepository>()
    val items by repository.downloads.collectAsStateWithLifecycle(initialValue = null)
    val entry = items?.firstOrNull { it.id == id }
    val file = entry?.existingFile()
    if (file == null) {
        RecordedPlayerPlaceholder(
            dragState, entry?.title ?: stringResource(R.string.downloads), onBack,
            error = R.string.download_missing.takeIf { items != null }
        )
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = koinInject<VodPlaybackProgress>()
    val progressKey = if (entry.mediaType == DownloadMediaType.VOD) {
        vodProgressKey(entry.sourceId, entry.startSec, entry.endSec)
    } else null
    val restoredPosition by produceState<Long?>(if (progressKey == null) 0L else null, progressKey) {
        value = if (progressKey == null) 0L else progress.position(progressKey)
    }
    val startPosition = restoredPosition
    if (startPosition == null) {
        RecordedPlayerPlaceholder(dragState, entry.title, onBack)
        return
    }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)), startPosition)
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player, progressKey) {
        val tracking = progressKey?.let { progress.track(player, it, scope) }
        onDispose {
            tracking?.close()
            player.release()
        }
    }
    RecordedPlayerScreen(
        player, dragState, entry.title, entry.channelName, onBack, offline = true,
        chat = { playback, modifier -> OfflineChatReplayPanel(entry, playback, modifier) }
    ) { playback ->
        RecordedInfoPanel(
            title = entry.title,
            channelName = entry.channelName,
            avatarUrl = entry.channelAvatarUrl.orEmpty(),
            metadata = listOfNotNull(
                entry.qualityLabel.takeIf(String::isNotBlank),
                Formatter.formatShortFileSize(context, entry.fileSizeBytes),
                entry.timeLabel() ?: playback.durationMs.takeIf { it > 0 }?.let(::formatTime)
            )
        ) {
            RecordedShareButton(
                description = entry.shareLabel(),
                enabled = !sharing,
                onShare = {
                    sharing = true
                    scope.launch {
                        try {
                            runDownloadAction(context) {
                                context.startActivity(Intent.createChooser(repository.share(entry), null))
                            }
                        } finally {
                            sharing = false
                        }
                    }
                }
            )
            IconButton(onClick = { deleting = true }, modifier = Modifier.size(40.dp), enabled = !sharing) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.download_delete),
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
            }
        }
    }
    if (deleting) DownloadDeleteDialog(onDismiss = { deleting = false }) {
        deleting = false
        scope.launch {
            runDownloadAction(context) {
                player.pause()
                repository.delete(id)
                onBack()
            }
        }
    }
}

@Composable
internal fun DownloadDeleteDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.download_delete)) },
        text = { Text(stringResource(R.string.download_delete_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.download_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.download_close)) } }
    )
}

internal fun DownloadEntity.shareLabel() =
    if (filePath?.endsWith(".m3u8") == true) R.string.download_hls_share else R.string.share_desc

private fun DownloadEntity.timeLabel(): String? =
    if (startSec != null && endSec != null) "${formatTime(startSec * 1000)} – ${formatTime(endSec * 1000)}"
    else durationSec?.takeIf { it > 0 }?.let { formatTime(it * 1000) }

internal fun DownloadStatus.isActive() = this == DownloadStatus.QUEUED || this == DownloadStatus.DOWNLOADING

internal fun DownloadEntity.isChatDownloading() =
    chatStatus == ChatDownloadStatus.QUEUED.name || chatStatus == ChatDownloadStatus.DOWNLOADING.name
