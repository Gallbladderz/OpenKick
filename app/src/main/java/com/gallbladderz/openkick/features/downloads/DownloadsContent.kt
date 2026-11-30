/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.data.local.ChatDownloadStatus
import com.gallbladderz.openkick.core.data.local.DownloadEntity
import com.gallbladderz.openkick.core.data.local.DownloadMediaType
import com.gallbladderz.openkick.core.data.local.DownloadStatus
import com.gallbladderz.openkick.core.ui.components.OpenKickTopBarScaffold
import com.gallbladderz.openkick.core.ui.utils.formatTime

@Composable
internal fun DownloadsContent(
    downloads: List<DownloadEntity>?,
    sharing: String?,
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRetryChat: (String) -> Unit,
    onDelete: (String) -> Unit,
    onShare: (DownloadEntity) -> Unit
) {
    var filter by rememberSaveable { mutableStateOf<DownloadMediaType?>(null) }
    var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val visible = downloads.orEmpty().filter { filter == null || it.mediaType == filter }

    OpenKickTopBarScaffold(title = stringResource(R.string.downloads), onBack = onBack) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).navigationBarsPadding()
        ) {
            if (downloads == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                DownloadStorageSummary(downloads.filter { it.status == DownloadStatus.COMPLETED })
                DownloadFilters(filter = filter, onFilter = { filter = it })
                if (visible.isEmpty()) {
                    EmptyDownloads(filter)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(visible, key = { it.id }) { entry ->
                            DownloadCard(
                                entry = entry,
                                sharing = sharing == entry.id,
                                onPlay = { onPlay(entry.id) },
                                onActions = { actionsFor = entry.id },
                                onCancel = { onCancel(entry.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    downloads?.firstOrNull { it.id == actionsFor }?.let { entry ->
        DownloadActionsSheet(
            entry = entry,
            canShare = sharing == null,
            onDismiss = { actionsFor = null },
            onShare = { onShare(entry) },
            onRetry = { onRetry(entry.id) },
            onRetryChat = { onRetryChat(entry.id) },
            onDelete = { deleting = entry.id },
            onCancel = { onCancel(entry.id) }
        )
    }
    deleting?.let { id ->
        DownloadDeleteDialog(onDismiss = { deleting = null }) {
            deleting = null
            onDelete(id)
        }
    }
}

@Composable
private fun DownloadStorageSummary(saved: List<DownloadEntity>) {
    val colors = MaterialTheme.colorScheme
    val count = pluralStringResource(R.plurals.download_file_count, saved.size, saved.size)
    val size = Formatter.formatShortFileSize(LocalContext.current, saved.sumOf { it.fileSizeBytes })
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Rounded.Storage, contentDescription = null, tint = colors.onSurfaceVariant)
            Text(
                stringResource(R.string.download_storage_summary, count, size),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface
            )
        }
    }
}

@Composable
private fun DownloadFilters(filter: DownloadMediaType?, onFilter: (DownloadMediaType?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val filters = listOf(
        null to R.string.download_all,
        DownloadMediaType.CLIP to R.string.download_clips,
        DownloadMediaType.VOD to R.string.download_vods
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(filters) { (type, label) ->
            FilterChip(
                selected = filter == type,
                onClick = { onFilter(type) },
                label = { Text(stringResource(label), maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = colors.surfaceContainerLow,
                    labelColor = colors.onSurfaceVariant,
                    selectedContainerColor = colors.primary,
                    selectedLabelColor = colors.onPrimary,
                    selectedLeadingIconColor = colors.onPrimary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = filter == type,
                    borderColor = colors.outlineVariant.copy(alpha = 0.5f),
                    selectedBorderColor = colors.primary
                )
            )
        }
    }
}

@Composable
private fun DownloadCard(
    entry: DownloadEntity,
    sharing: Boolean,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val completed = entry.status == DownloadStatus.COMPLETED
    val size = entry.fileSizeText()
    val metadata = listOfNotNull(entry.qualityLabel.takeIf(String::isNotBlank), size.takeIf { completed }).joinToString(" · ")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .then(if (completed) Modifier.clickable(role = Role.Button, onClick = onPlay) else Modifier)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DownloadThumbnail(entry, width = 132.dp, showBadges = true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    DownloadTitle(entry)
                    if (metadata.isNotEmpty()) {
                        Text(
                            metadata,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (completed) {
                        val chatStatus = when (entry.chatStatus) {
                            ChatDownloadStatus.DOWNLOADING.name ->
                                stringResource(R.string.chat_downloading, entry.chatProgress)
                            ChatDownloadStatus.COMPLETED.name -> stringResource(R.string.chat_downloaded)
                            ChatDownloadStatus.PARTIAL.name -> stringResource(R.string.chat_download_partial)
                            ChatDownloadStatus.FAILED.name -> stringResource(R.string.chat_download_failed)
                            ChatDownloadStatus.CANCELLED.name -> stringResource(R.string.chat_download_cancelled)
                            ChatDownloadStatus.QUEUED.name -> stringResource(R.string.chat_download_queued)
                            else -> null
                        }
                        chatStatus?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
                IconButton(onClick = onActions, enabled = !sharing) {
                    Icon(Icons.Rounded.MoreVert, stringResource(R.string.download_more_actions), tint = colors.onSurfaceVariant)
                }
            }
            if (!completed) DownloadStatusFooter(entry, size, onCancel)
        }
    }
}

@Composable
private fun DownloadStatusFooter(entry: DownloadEntity, size: String?, onCancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val active = entry.status.isActive()
    val progress = entry.progress.coerceIn(0, 100)
    val status = stringResource(when (entry.status) {
        DownloadStatus.QUEUED -> R.string.download_queued
        DownloadStatus.DOWNLOADING -> R.string.download_in_progress
        DownloadStatus.COMPLETED -> R.string.download_completed
        DownloadStatus.FAILED -> R.string.download_failed
        DownloadStatus.CANCELLED -> R.string.download_cancelled
    })
    val message = when {
        active -> listOfNotNull(status, stringResource(R.string.download_percent, progress), size).joinToString(" · ")
        entry.status == DownloadStatus.FAILED -> entry.errorMessage?.takeIf(String::isNotBlank) ?: status
        else -> status
    }
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        if (active) {
            val animatedProgress by animateFloatAsState(progress / 100f, label = "Download progress")
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = colors.primary,
                trackColor = colors.surfaceContainerHighest,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {}
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                message,
                modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = if (entry.status == DownloadStatus.FAILED) colors.error else colors.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (active) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.download_cancel)) }
            }
        }
    }
}

@Composable
private fun DownloadTitle(entry: DownloadEntity) {
    val colors = MaterialTheme.colorScheme
    Text(
        entry.title.ifBlank { stringResource(R.string.untitled) },
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    if (entry.channelName.isNotBlank()) {
        Text(
            entry.channelName,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DownloadThumbnail(entry: DownloadEntity, width: Dp, showBadges: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.width(width).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerHighest)
    ) {
        AsyncImage(
            model = entry.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (showBadges) {
            val badgeBackground = Color.Black.copy(alpha = 0.72f)
            val badgeShape = RoundedCornerShape(6.dp)
            if (entry.status == DownloadStatus.COMPLETED) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(32.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(4.dp)
                )
            }
            Text(
                entry.mediaType.name,
                modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                    .background(badgeBackground, badgeShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
            val duration = if (entry.startSec != null && entry.endSec != null) {
                entry.endSec - entry.startSec
            } else entry.durationSec
            duration?.takeIf { it > 0 }?.let {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.38f)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                )
                Text(
                    formatTime(it * 1000),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                        .background(badgeBackground, badgeShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadActionsSheet(
    entry: DownloadEntity,
    canShare: Boolean,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onRetryChat: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLow,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DownloadThumbnail(entry, width = 88.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    DownloadTitle(entry)
                    entry.fileSizeText()?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant) }
                }
            }
            HorizontalDivider(Modifier.padding(bottom = 4.dp), color = colors.outlineVariant.copy(alpha = 0.4f))
            when {
                entry.status.isActive() -> DownloadSheetAction(R.string.download_cancel, Icons.Rounded.Close) {
                    onDismiss()
                    onCancel()
                }
                entry.status == DownloadStatus.COMPLETED -> {
                    DownloadSheetAction(entry.shareLabel(), Icons.Rounded.Share, enabled = canShare) {
                        onDismiss()
                        onShare()
                    }
                    if (entry.isChatDownloading()) {
                        DownloadSheetAction(R.string.chat_download_cancel, Icons.Rounded.Close) {
                            onDismiss()
                            onCancel()
                        }
                    }
                    if (entry.chatStatus in listOf(
                            ChatDownloadStatus.FAILED.name,
                            ChatDownloadStatus.PARTIAL.name,
                            ChatDownloadStatus.CANCELLED.name
                        )
                    ) {
                        DownloadSheetAction(R.string.chat_retry, Icons.Rounded.Refresh) {
                            onDismiss()
                            onRetryChat()
                        }
                    }
                }
                else -> DownloadSheetAction(R.string.retry, Icons.Rounded.Refresh) {
                    onDismiss()
                    onRetry()
                }
            }
            if (!entry.status.isActive()) {
                DownloadSheetAction(R.string.download_delete, Icons.Rounded.DeleteOutline, destructive = true) {
                    onDismiss()
                    onDelete()
                }
            }
        }
    }
}

@Composable
private fun DownloadSheetAction(
    label: Int,
    icon: ImageVector,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val foreground = when {
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        destructive -> colors.error
        else -> colors.onSurface
    }
    ListItem(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        headlineContent = { Text(stringResource(label)) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(
            containerColor = colors.surfaceContainerLow,
            headlineColor = foreground,
            leadingIconColor = if (enabled && !destructive) colors.primary else foreground
        )
    )
}

@Composable
private fun EmptyDownloads(filter: DownloadMediaType?) {
    val (title, hint) = when (filter) {
        DownloadMediaType.CLIP -> R.string.download_empty_clips to R.string.download_empty_clips_hint
        DownloadMediaType.VOD -> R.string.download_empty_vods to R.string.download_empty_vods_hint
        null -> R.string.download_empty to R.string.download_empty_hint
    }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier.size(72.dp).background(colors.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(32.dp))
            }
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = colors.onSurface)
            Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun DownloadEntity.fileSizeText(): String? =
    if (status == DownloadStatus.COMPLETED || fileSizeBytes > 0) {
        Formatter.formatShortFileSize(LocalContext.current, fileSizeBytes)
    } else null
