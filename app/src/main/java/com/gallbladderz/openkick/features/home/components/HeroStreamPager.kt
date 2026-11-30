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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.domain.model.StreamUiModel
import com.gallbladderz.openkick.core.ui.components.KickAvatar

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HeroStreamPager(
    streams: List<StreamUiModel>,
    onStreamClick: (String) -> Unit,
    onProfileClick: (String) -> Unit
) {
    if (streams.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { streams.size })
    val colors = MaterialTheme.colorScheme
    Column {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp),
            pageSpacing = 12.dp,
            key = { streams[it].id }
        ) { page ->
            val stream = streams[page]
            HeroStreamCard(
                stream = stream,
                onClick = { onStreamClick(stream.streamerName) },
                onProfileClick = { onProfileClick(stream.streamerName) }
            )
        }
        val pageLabel = stringResource(
            R.string.home_hero_page,
            pagerState.currentPage.coerceIn(streams.indices) + 1,
            streams.size
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                .semantics { stateDescription = pageLabel },
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(streams.size) { index ->
                val active = index == pagerState.currentPage
                Box(
                    Modifier.size(width = if (active) 16.dp else 6.dp, height = 6.dp)
                        .background(if (active) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.3f), CircleShape)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroStreamCard(stream: StreamUiModel, onClick: () -> Unit, onProfileClick: () -> Unit) {
    var showMenu by remember(stream.id) { mutableStateOf(false) }
    StreamPreview(
        stream = stream,
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = { showMenu = true })
    ) {
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.65f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
        )
        StreamViewerBadge(
            stream.viewers,
            Modifier.align(Alignment.TopStart).padding(10.dp)
        )
        Row(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KickAvatar(stream.avatarUrl, stream.displayName.ifBlank { stringResource(R.string.unknown_value) }, size = 34.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    stream.title.ifBlank { stringResource(R.string.untitled) },
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        stream.displayName.ifBlank { stringResource(R.string.unknown_value) },
                        modifier = Modifier.weight(1f, fill = false),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StreamCategoryBadge(
                        stream.category.ifBlank { stringResource(R.string.no_stream_category) },
                        modifier = Modifier.weight(1f, fill = false),
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White
                    )
                }
            }
        }
    }
    if (showMenu) {
        StreamPreviewActions(stream, onDismiss = { showMenu = false }, onProfileClick = onProfileClick)
    }
}
