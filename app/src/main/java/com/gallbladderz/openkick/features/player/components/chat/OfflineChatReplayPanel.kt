/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.player.components.chat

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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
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
import com.gallbladderz.openkick.features.downloads.StoredChatManifest
import com.gallbladderz.openkick.features.downloads.chatIntervalOffsetMs
import com.gallbladderz.openkick.features.downloads.chatPlaybackStartMs
import com.gallbladderz.openkick.features.downloads.chatReplaySource
import com.gallbladderz.openkick.features.downloads.fileForChatInterval
import com.gallbladderz.openkick.features.downloads.observePlaybackChatManifest
import com.gallbladderz.openkick.features.downloads.onlineChatWindow
import com.gallbladderz.openkick.core.data.local.ChatDownloadStatus
import com.gallbladderz.openkick.features.downloads.loadOfflineChatReplay
import com.gallbladderz.openkick.features.downloads.mergeChatWithOnlineFallback
import com.gallbladderz.openkick.features.downloads.offlineChatFileForVideo
import com.gallbladderz.openkick.features.downloads.visibleOfflineChatMessages
import com.gallbladderz.openkick.features.player.CHAT_REPLAY_WINDOW_MS
import com.gallbladderz.openkick.features.player.ReplayChatMessage
import com.gallbladderz.openkick.features.player.fetchChatReplayWindow
import com.gallbladderz.openkick.features.profile.StreamerProfileRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject
import com.gallbladderz.openkick.features.player.components.RecordedPlayback

private sealed interface OfflineChatState {
    data object Loading : OfflineChatState
    data class Saved(val messages: List<ReplayChatMessage>) : OfflineChatState
    data class Online(val source: ChatReplaySource, val channelSlug: String) : OfflineChatState
    data object NotDownloaded : OfflineChatState
    data object Unavailable : OfflineChatState
}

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
    val directory = remember(entry.filePath) { entry.filePath?.let(::File)?.parentFile }
    val active = entry.chatStatus == ChatDownloadStatus.QUEUED.name ||
        entry.chatStatus == ChatDownloadStatus.DOWNLOADING.name
    val manifest by produceState<StoredChatManifest?>(null, directory, active, entry.chatWorkId) {
        if (directory != null) observePlaybackChatManifest(directory, active).collect { value = it }
        else value = null
    }
    LaunchedEffect(entry.id, entry.filePath, entry.channelId, entry.chatStartedAt) {
        state = OfflineChatState.Loading
        val videoFile = entry.filePath?.let(::File)
        val file = videoFile?.let(::offlineChatFileForVideo)
        val saved = file?.let { loadOfflineChatReplay(it) }
        if (saved != null) {
            state = OfflineChatState.Saved(saved)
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
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            OfflineChatState.NotDownloaded
        }
    }

    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(
                if (state is OfflineChatState.Saved || manifest?.intervals?.isNotEmpty() == true) R.string.chat_replay_saved
                else R.string.chat_replay
            ),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        val checkpoint = manifest
        if (directory != null && checkpoint != null) {
            OfflineChunkedChatMessages(
                directory, checkpoint, entry.chatReplaySource(), entry.chatPlaybackStartMs(), playback
            )
        } else when (val current = state) {
            OfflineChatState.Loading -> Box(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            is OfflineChatState.Saved -> OfflineChatMessages(current.messages, playback)
            is OfflineChatState.Online -> ChatReplayPanel(
                current.source, playback, channelSlug = current.channelSlug,
                broadcastOffsetMs = entry.chatPlaybackStartMs(), showTitle = false
            )
            OfflineChatState.NotDownloaded ->
                OfflineChatNotice(R.string.chat_replay_offline_not_downloaded)
            OfflineChatState.Unavailable ->
                OfflineChatNotice(R.string.chat_replay_unavailable)
        }
    }
}

@Composable
private fun OfflineChunkedChatMessages(
    directory: File,
    manifest: StoredChatManifest,
    source: ChatReplaySource?,
    playbackStartMs: Long,
    playback: RecordedPlayback
) {
    val api = koinInject<KickApiService>()
    val duration = playback.durationMs
    val window = playback.positionMs.coerceIn(0, (duration - 1).coerceAtLeast(0)) / CHAT_REPLAY_WINDOW_MS
    val online = remember(directory, source, playbackStartMs) {
        mutableStateMapOf<Long, List<ReplayChatMessage>>()
    }
    var saved by remember(directory) { mutableStateOf(emptyList<ReplayChatMessage>()) }
    LaunchedEffect(directory, manifest, window, duration, source, playbackStartMs) {
        if (duration <= 0) return@LaunchedEffect
        val windows = (window - 2).coerceAtLeast(0)..window + 1
        online.keys.filter { it !in windows }.forEach(online::remove)
        val rangeStart = windows.first * CHAT_REPLAY_WINDOW_MS
        val rangeEnd = minOf((windows.last + 1) * CHAT_REPLAY_WINDOW_MS, duration)
        val offset = manifest.chatIntervalOffsetMs()
        val missingFiles = mutableSetOf<Int>()
        saved = buildList {
            for (interval in manifest.intervals) {
                if (interval.messageCount == 0 ||
                    interval.startMs + offset >= rangeEnd || interval.endMs + offset <= rangeStart
                ) continue
                val messages = loadOfflineChatReplay(manifest.fileForChatInterval(directory, interval.index))
                if (messages == null) missingFiles += interval.index else addAll(messages)
            }
        }
        if (source == null) return@LaunchedEffect
        for (index in listOf(window, window - 1, window - 2, window + 1)) {
            if (index in online) continue
            val range = onlineChatWindow(index, duration, playbackStartMs, manifest, missingFiles) ?: continue
            try {
                online[index] = fetchChatReplayWindow(source, range.startMs, range.endMs) { timestamp ->
                    api.getChatReplay(source.channelId, timestamp.toString()).data
                }.map { it.copy(offsetMs = it.offsetMs - playbackStartMs) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                break
            }
        }
    }
    val onlineMessages = (window - 2..window).flatMap { online[it].orEmpty() }
    val messages = remember(saved, onlineMessages) { mergeChatWithOnlineFallback(saved, onlineMessages) }
    OfflineChatMessages(messages, playback)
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
    var follow by remember { mutableStateOf(true) }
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
