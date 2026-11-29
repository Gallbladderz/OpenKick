
/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import com.gallbladderz.openkick.core.data.local.DownloadEntity
import com.gallbladderz.openkick.core.domain.chat.ChatReplaySource
import com.gallbladderz.openkick.core.network.chat.ChatReplayPageDto
import com.gallbladderz.openkick.features.player.CHAT_REPLAY_WINDOW_MS
import com.gallbladderz.openkick.features.player.ReplayChatMessage
import com.gallbladderz.openkick.features.player.fetchChatReplayWindow
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull

internal data class ChatMediaRange(val startMs: Long, val endMs: Long)

internal data class DownloadedMedia(val file: File, val replayRange: ChatMediaRange? = null)

internal fun savedSegmentRange(firstStartUs: Long, lastStartUs: Long, lastDurationUs: Long) =
    ChatMediaRange(firstStartUs / 1000, (lastStartUs + lastDurationUs + 999) / 1000)

internal fun DownloadEntity.chatPlaybackStartMs(): Long =
    chatStartMs ?: ((startSec ?: 0L) * 1000 - trimOffsetMs).coerceAtLeast(0)

internal fun DownloadEntity.chatMediaRange(): ChatMediaRange? {
    val start = chatPlaybackStartMs()
    val end = chatEndMs ?: (endSec ?: durationSec)?.times(1000) ?: return null
    return if (end > start) ChatMediaRange(start, minOf(end, start + MAX_OFFLINE_CHAT_RANGE_MS)) else null
}

internal const val CHAT_CHECKPOINT_MS = 60_000L
private const val CHAT_MANIFEST_VERSION = 3
private const val CHAT_BATCH_LIMIT = 20
private const val CHAT_BATCH_BUDGET_MS = 240_000L
private const val CHAT_CHECKPOINT_TIMEOUT_MS = 45_000L
internal const val CHAT_WINDOW_PREFIX = "chat-window-"

internal fun chatWindowFile(directory: File, index: Int): File =
    File(directory, "$CHAT_WINDOW_PREFIX${index.toString().padStart(4, '0')}.json")

internal fun chatCheckpointManifestFile(directory: File) = File(directory, "chat-manifest-v3.json")

internal fun StoredChatManifest.chatIntervalOffsetMs(): Long =
    if (version >= CHAT_MANIFEST_VERSION) 0L else trimOffsetMs

internal fun StoredChatManifest.fileForChatInterval(directory: File, index: Int): File =
    if (version >= CHAT_MANIFEST_VERSION) chatWindowFile(directory, index) else offlineChatChunkFile(directory, index)

internal suspend fun loadPlaybackChatManifest(directory: File): StoredChatManifest? =
    loadOfflineChatManifest(chatCheckpointManifestFile(directory))
        ?: loadOfflineChatManifest(offlineChatManifestFile(directory))

internal fun observePlaybackChatManifest(
    directory: File,
    downloading: Boolean,
    awaitCheckpoint: suspend () -> Unit = { delay(2_000) }
): Flow<StoredChatManifest?> = flow {
    do {
        emit(loadPlaybackChatManifest(directory))
        if (downloading) awaitCheckpoint()
    } while (downloading)
}.distinctUntilChanged()

internal data class ChatBatchResult(val progress: Int, val complete: Boolean, val failed: Boolean)

internal suspend fun downloadChatBatch(
    source: ChatReplaySource,
    range: ChatMediaRange,
    directory: File,
    batchLimit: Int = CHAT_BATCH_LIMIT,
    clockMs: () -> Long = { System.nanoTime() / 1_000_000 },
    onCheckpoint: suspend (Int) -> Unit = {},
    fetchPage: suspend (Instant) -> ChatReplayPageDto
): ChatBatchResult {
    val duration = range.endMs - range.startMs
    require(duration > 0 && batchLimit > 0)
    val count = ((duration - 1) / CHAT_CHECKPOINT_MS + 1).toInt()
    val manifestFile = chatCheckpointManifestFile(directory)
    val previous = loadOfflineChatManifest(manifestFile)?.takeIf {
        it.version == CHAT_MANIFEST_VERSION && it.channelId == source.channelId &&
            it.startedAtEpochMs == source.startedAt.toEpochMilli() &&
            it.rangeStartMs == range.startMs && it.rangeEndMs == range.endMs
    }
    val saved = previous?.intervals.orEmpty().filter {
        it.index in 0 until count && it.status == ChatIntervalStatus.COMPLETE.name &&
            (it.messageCount == 0 || chatWindowFile(directory, it.index).isFile)
    }.associateBy { it.index }.toMutableMap()
    val started = clockMs()
    var attempted = 0
    val progress = { if (saved.isEmpty()) 0 else (saved.size * 100 / count).coerceAtLeast(1) }
    for (index in 0 until count) {
        if (index in saved) continue
        if (attempted >= batchLimit || (attempted > 0 && clockMs() - started >= CHAT_BATCH_BUDGET_MS)) break
        attempted++
        currentCoroutineContext().ensureActive()
        val start = index * CHAT_CHECKPOINT_MS
        val end = minOf(start + CHAT_CHECKPOINT_MS, duration)
        val entries = try {
            withTimeoutOrNull(CHAT_CHECKPOINT_TIMEOUT_MS) {
                fetchChatReplayWindow(source, range.startMs + start, range.startMs + end, fetchPage)
                    .map { it.copy(offsetMs = it.offsetMs - range.startMs) }
            } ?: return ChatBatchResult(progress(), complete = false, failed = true)
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            return ChatBatchResult(progress(), complete = false, failed = true)
        }
        if (entries.isNotEmpty() && !saveOfflineChatReplay(chatWindowFile(directory, index), entries)) {
            return ChatBatchResult(progress(), complete = false, failed = true)
        }
        saved[index] = StoredChatInterval(index, start, end, entries.size)
        val checkpoint = StoredChatManifest(
            version = CHAT_MANIFEST_VERSION,
            channelId = source.channelId,
            startedAtEpochMs = source.startedAt.toEpochMilli(),
            rangeStartMs = range.startMs,
            rangeEndMs = range.endMs,
            intervals = saved.values.sortedBy { it.index }
        )
        if (!saveOfflineChatManifest(manifestFile, checkpoint)) {
            saved.remove(index)
            return ChatBatchResult(progress(), complete = false, failed = true)
        }
        onCheckpoint(progress())
    }
    return ChatBatchResult(progress(), complete = saved.size == count, failed = false)
}

internal fun onlineChatWindow(
    window: Long,
    playbackDurationMs: Long,
    playbackStartMs: Long,
    manifest: StoredChatManifest?,
    missingFiles: Set<Int> = emptySet()
): ChatMediaRange? {
    val start = window * CHAT_REPLAY_WINDOW_MS
    val end = minOf(start + CHAT_REPLAY_WINDOW_MS, playbackDurationMs)
    if (start < 0 || end <= start) return null
    var covered = start
    val offset = manifest?.chatIntervalOffsetMs() ?: 0
    for (interval in manifest?.intervals.orEmpty()) {
        if (interval.index in missingFiles || interval.truncated || interval.status != ChatIntervalStatus.COMPLETE.name) continue
        val intervalStart = interval.startMs + offset
        val intervalEnd = interval.endMs + offset
        if (intervalStart <= covered && intervalEnd > covered) covered = intervalEnd
        if (covered >= end) return null
    }
    return ChatMediaRange(start + playbackStartMs, end + playbackStartMs)
}
