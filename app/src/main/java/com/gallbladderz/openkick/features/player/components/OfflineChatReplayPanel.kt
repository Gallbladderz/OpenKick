/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.player.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.data.local.DownloadEntity
import com.gallbladderz.openkick.core.data.local.DownloadMediaType
import com.gallbladderz.openkick.core.data.repository.ClipRepository
import com.gallbladderz.openkick.core.datastore.ChatSettings
import com.gallbladderz.openkick.core.datastore.SettingsRepository
import com.gallbladderz.openkick.core.domain.chat.ChatReplaySource
import com.gallbladderz.openkick.core.network.api.KickApiService
import com.gallbladderz.openkick.features.downloads.chatIntervalNeedsOnlineFallback
import com.gallbladderz.openkick.features.downloads.chatReplaySource
import com.gallbladderz.openkick.features.downloads.downloadChatReplay
import com.gallbladderz.openkick.features.downloads.listOfflineChatChunkFiles
import com.gallbladderz.openkick.features.downloads.loadOfflineChatChunksForPosition
import com.gallbladderz.openkick.features.downloads.loadOfflineChatManifest
import com.gallbladderz.openkick.features.downloads.loadOfflineChatReplay
import com.gallbladderz.openkick.features.downloads.mergeChatWithOnlineFallback
import com.gallbladderz.openkick.features.downloads.offlineChatChunkIndex
import com.gallbladderz.openkick.features.downloads.offlineChatChunksNeeded
import com.gallbladderz.openkick.features.downloads.offlineChatFileForVideo
import com.gallbladderz.openkick.features.downloads.offlineChatManifestFile
import com.gallbladderz.openkick.features.downloads.visibleOfflineChatMessages
import com.gallbladderz.openkick.features.player.ReplayChatMessage
import com.gallbladderz.openkick.features.profile.StreamerProfileRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject

private sealed interface OfflineChatState {
    data object Loading : OfflineChatState
    data class Saved(val messages: List<ReplayChatMessage>) : OfflineChatState
    data class Chunked(val directory: File, val source: ChatReplaySource?) : OfflineChatState
    data class Online(val source: ChatReplaySource, val channelSlug: String) : OfflineChatState
    data object NotDownloaded : OfflineChatState
    data object Unavailable : OfflineChatState
}

/**
 * Chat replay for a downloaded VOD/clip, shown under the offline player.
 *
 * Priority:
 * 1. Per-hour chunk files (`chat-XXXX.json`) saved next to the video — works
 *    fully offline; only the hours around the playback position are loaded.
 *    Hours the manifest marks as failed/truncated fall back to the online
 *    replay for that hour when a connection is available.
 * 2. Legacy single `chat.json` (first version of this feature).
 * 3. Online fallback: the chat source stored on the download, or resolved
 *    once via fetchVideoPlayback/fetchClip. This is what makes downloads
 *    made before this feature show chat again without re-downloading.
 * 4. A clear notice when neither is available.
 */
@Composable
internal fun OfflineChatReplayPanel(
    entry: DownloadEntity,
    playback: RecordedPlayback,
    modifier: Modifier = Modifier
) {
    val videos = koinInject<StreamerProfileRepository>()
    val clips = koinInject<ClipRepository>()
    var state by remember(entry.id, entry.filePath) {
        mutableStateOf<OfflineChatState>(OfflineChatState.Loading)
    }
    LaunchedEffect(entry.id, entry.filePath) {
        state = OfflineChatState.Loading
        val videoFile = entry.filePath?.let(::File)
        val directory = videoFile?.parentFile
        val file = videoFile?.let(::offlineChatFileForVideo)
        val saved = file?.let { loadOfflineChatReplay(it) }
        if (saved != null) {
            state = OfflineChatState.Saved(saved)
            return@LaunchedEffect
        }
        if (directory != null && listOfflineChatChunkFiles(directory).isNotEmpty()) {
            state = OfflineChatState.Chunked(directory, entry.chatReplaySource())
            return@LaunchedEffect
        }
        val stored = entry.chatReplaySource()
        if (stored != null) {
            state = OfflineChatState.Online(stored, entry.channelName)
            return@LaunchedEffect
        }
        state = try {
            when (entry.mediaType) {
                DownloadMediaType.VOD -> {
                    val video = videos.fetchVideoPlayback(entry.sourceId, entry.title).getOrNull()
                    if (video == null) OfflineChatState.NotDownloaded
                    else video.chatReplay?.let { OfflineChatState.Online(it, video.channelSlug) }
                        ?: OfflineChatState.Unavailable
                }
                DownloadMediaType.CLIP -> {
                    val clip = clips.fetchClip(entry.sourceId).getOrNull()
                    if (clip == null) OfflineChatState.NotDownloaded
                    else clip.chatReplay?.let { OfflineChatState.Online(it, clip.streamerDisplayName) }
                        ?: OfflineChatState.Unavailable
                }
            }
        } catch (_: Exception) {
            OfflineChatState.NotDownloaded
        }
    }

    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(
                if (state is OfflineChatState.Saved || state is OfflineChatState.Chunked) R.string.chat_replay_saved
                else R.string.chat_replay
            ),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        when (val current = state) {
            OfflineChatState.Loading -> Box(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            is OfflineChatState.Saved -> OfflineChatMessages(current.messages, playback)
            is OfflineChatState.Chunked -> OfflineChunkedChatMessages(current.directory, current.source, playback)
            is OfflineChatState.Online -> ChatReplayPanel(
                current.source, playback, Modifier, channelSlug = current.channelSlug
            )
            OfflineChatState.NotDownloaded ->
                OfflineChatNotice(R.string.chat_replay_offline_not_downloaded)
            OfflineChatState.Unavailable ->
                OfflineChatNotice(R.string.chat_replay_unavailable)
        }
    }
}

/**
 * Chunked offline chat: only the hour containing [playback] position plus
 * its neighbours are kept in memory. When the manifest says that hour is
 * incomplete, the same hour is also fetched online (if possible) and merged
 * in, so a failed chunk does not leave the viewer with no chat at all.
 */
@Composable
private fun OfflineChunkedChatMessages(
    directory: File,
    source: ChatReplaySource?,
    playback: RecordedPlayback
) {
    val api = koinInject<KickApiService>()
    val chunks = remember(directory) {
        androidx.compose.runtime.mutableStateMapOf<Int, List<ReplayChatMessage>>()
    }
    val currentChunk = offlineChatChunkIndex(playback.positionMs)
    LaunchedEffect(directory, currentChunk) {
        val needed = offlineChatChunksNeeded(playback.positionMs)
        val loaded = loadOfflineChatChunksForPosition(directory, playback.positionMs)
        chunks.keys.filter { it !in needed }.forEach(chunks::remove)
        chunks.putAll(loaded)
        // Online fallback for incomplete hours, best-effort and silent offline.
        val manifest = loadOfflineChatManifest(offlineChatManifestFile(directory))
        val fallbackSource = source
        if (fallbackSource != null && manifest != null) {
            for (index in needed) {
                if (!chatIntervalNeedsOnlineFallback(manifest, index * 3_600_000L)) continue
                val startMs = manifest.rangeStartMs + index * 3_600_000L
                val endMs = minOf(startMs + 3_600_000L, manifest.rangeEndMs)
                if (endMs <= startMs) continue
                try {
                    val online = downloadChatReplay(fallbackSource, startMs, endMs) { timestamp ->
                        api.getChatReplay(fallbackSource.channelId, timestamp.toString()).data
                    }.map { it.copy(offsetMs = it.offsetMs + index * 3_600_000L + manifest.trimOffsetMs) }
                    val merged = mergeChatWithOnlineFallback(chunks[index].orEmpty(), online)
                    if (merged.isNotEmpty()) chunks[index] = merged
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Offline or rate-limited: keep the saved messages as-is.
                }
            }
        }
    }
    val messages = chunks.values.flatten().sortedBy { it.offsetMs }
    if (chunks.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
    } else {
        OfflineChatMessages(messages, playback)
    }
}

@Composable
private fun OfflineChatMessages(messages: List<ReplayChatMessage>, playback: RecordedPlayback) {
    val settingsRepository = koinInject<SettingsRepository>()
    val settings by settingsRepository.chatSettingsFlow
        .collectAsStateWithLifecycle(ChatSettings(sevenTvEmotes = false))
    val visible = remember(messages, playback.positionMs) {
        visibleOfflineChatMessages(messages, playback.positionMs).asReversed()
    }
    val listState = rememberLazyListState()
    var follow by remember(messages) { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
            .collect { (scrolling, index) ->
                if (scrolling) follow = index < 2
            }
    }
    LaunchedEffect(visible.firstOrNull()?.message?.id, follow) {
        if (follow && visible.isNotEmpty()) listState.scrollToItem(0)
    }

    SevenTvChat(settings.sevenTvEmotes, null) {
        if (visible.isNotEmpty()) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                verticalArrangement = Arrangement.Bottom,
                contentPadding = PaddingValues(vertical = 4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visible, key = { it.message.id }, contentType = { "replay_message" }) { entry ->
                    ChatMessageItem(entry.message, settings, settings.animatedEmotes, canReply = false)
                }
            }
        } else {
            OfflineChatNotice(R.string.chat_replay_empty)
        }
    }
}

@Composable
private fun OfflineChatNotice(message: Int) {
    Text(
        stringResource(message),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}
