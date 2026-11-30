/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.home.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.domain.model.StreamUiModel
import com.gallbladderz.openkick.core.ui.components.KickAvatar
import com.gallbladderz.openkick.core.ui.components.StreamActionsSheet
import com.gallbladderz.openkick.core.ui.components.ViewerCountBadge

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StreamCard(
    stream: StreamUiModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onProfileClick: () -> Unit,
    showChannelDetails: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    var showMenu by remember(stream.id) { mutableStateOf(false) }

    ElevatedCard(
        modifier = modifier.fillMaxWidth().combinedClickable(
            onClick = onClick,
            onLongClick = { showMenu = true }
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = colors.surface.copy(alpha = 0f),
            contentColor = colors.onSurface
        )
    ) {
        StreamPreview(stream) {
            val badgeModifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
            if (showChannelDetails) {
                StreamViewerBadge(stream.viewers, badgeModifier)
            } else {
                ViewerCountBadge(
                    viewers = stream.viewers,
                    modifier = badgeModifier
                        .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        if (showChannelDetails) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                KickAvatar(stream.avatarUrl, stream.displayName.ifBlank { stringResource(R.string.unknown_value) }, size = 38.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stream.title.ifBlank { stringResource(R.string.untitled) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        stream.displayName.ifBlank { stringResource(R.string.unknown_value) },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StreamCategoryBadge(stream.category.ifBlank { stringResource(R.string.no_stream_category) })
                }
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.home_stream_actions),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else {
            CompactStreamMetadata(stream)
        }
    }

    if (showMenu) {
        StreamPreviewActions(stream, onDismiss = { showMenu = false }, onProfileClick = onProfileClick)
    }
}

@Composable
private fun CompactStreamMetadata(stream: StreamUiModel) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(top = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stream.title.ifBlank { stringResource(R.string.untitled) },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stream.streamerName.ifBlank { stringResource(R.string.unknown_value) },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (stream.category.isNotBlank()) {
                StreamCategoryBadge(
                    stream.category,
                    modifier = Modifier.padding(start = 6.dp),
                    containerColor = colors.surfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun StreamPreview(
    stream: StreamUiModel,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier.fillMaxWidth().aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        AsyncImage(
            model = stream.thumbnailUrl,
            contentDescription = stringResource(R.string.thumbnail_desc),
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        overlay()
    }
}

@Composable
internal fun StreamViewerBadge(viewers: Int, modifier: Modifier = Modifier) {
    ViewerCountBadge(
        viewers = viewers,
        modifier = modifier.background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        textColor = Color.White
    )
}

@Composable
internal fun StreamCategoryBadge(
    category: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            category,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun StreamPreviewActions(stream: StreamUiModel, onDismiss: () -> Unit, onProfileClick: () -> Unit) {
    StreamActionsSheet(
        title = stream.title.ifBlank { stringResource(R.string.untitled) },
        streamerName = stream.displayName.ifBlank { stringResource(R.string.unknown_value) },
        channelSlug = stream.streamerName,
        thumbnailUrl = stream.thumbnailUrl,
        onDismiss = onDismiss,
        onProfileClick = onProfileClick
    )
}
