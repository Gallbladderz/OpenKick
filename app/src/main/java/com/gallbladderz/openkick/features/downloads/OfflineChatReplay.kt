/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import com.gallbladderz.openkick.core.data.local.DownloadEntity
import com.gallbladderz.openkick.core.domain.chat.ChatBadge
import com.gallbladderz.openkick.core.domain.chat.ChatBadgeKind
import com.gallbladderz.openkick.core.domain.chat.ChatEmoteParser
import com.gallbladderz.openkick.core.domain.chat.ChatMessage
import com.gallbladderz.openkick.core.domain.chat.ChatReplaySource
import com.gallbladderz.openkick.core.domain.chat.ReplyToInfo
import com.gallbladderz.openkick.core.network.chat.ChatReplayPageDto
import com.gallbladderz.openkick.features.player.CHAT_REPLAY_WINDOW_MS
import com.gallbladderz.openkick.features.player.ReplayChatMessage
import com.gallbladderz.openkick.features.player.fetchChatReplayWindow
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Legacy single chat file (v1 downloads); chunked downloads use chat-XXXX.json instead. */
const val OFFLINE_CHAT_FILE_NAME = "chat.json"

/** Manifest written next to the chat chunks; records per-interval coverage. */
const val OFFLINE_CHAT_MANIFEST_FILE_NAME = "chat-manifest.json"

/** One chat chunk covers one hour of the downloaded video. */
const val OFFLINE_CHAT_CHUNK_MS = 3_600_000L

/**
 * Maximum messages stored per one-hour chunk. A busy hour can produce more;
 * the extra messages are dropped and the chunk is marked truncated in the
 * manifest, so playback knows that hour is incomplete and can fall back to
 * the online replay for it.
 */
const val MAX_OFFLINE_CHAT_MESSAGES_PER_CHUNK = 2_000

/** Maximum chat range fetched at download time (24h guard against runaway API calls). */
const val MAX_OFFLINE_CHAT_RANGE_MS = 24L * 60L * 60L * 1000L

private val offlineChatJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
data class StoredChatBadge(
    val name: String,
    val kind: String = "GLOBAL",
    val imageUrl: String? = null,
    val giftedSubscriptions: Int? = null
)

@Serializable
data class StoredReply(
    val messageId: String = "",
    val senderName: String = "",
    val content: String = ""
)

@Serializable
data class StoredChatMessage(
    /** Milliseconds from the start of the *downloaded* video (0 = video start). */
    val offsetMs: Long,
    val id: String,
    val sender: String,
    val avatarUrl: String = "",
    val senderColor: String = "",
    val content: String,
    val badges: List<StoredChatBadge> = emptyList(),
    val replyTo: StoredReply? = null
)

@Serializable
data class StoredChatReplay(
    val version: Int = 1,
    val messages: List<StoredChatMessage> = emptyList()
)

/** Per-interval coverage of one hour of chat, as recorded in chat-manifest.json. */
enum class ChatIntervalStatus { COMPLETE, TRUNCATED, FAILED, MISSING }

@Serializable
data class StoredChatInterval(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val messageCount: Int = 0,
    /** True when the 2000-message cap cut this hour short. */
    val truncated: Boolean = false,
    /** COMPLETE, TRUNCATED, FAILED or MISSING. */
    val status: String = ChatIntervalStatus.COMPLETE.name
)

/**
 * Manifest for a chunked offline chat download. Written next to the chunks
 * after every chunk completes, so a cancelled or failed chat download still
 * leaves an accurate record of what was saved.
 */
@Serializable
data class StoredChatManifest(
    val version: Int = 2,
    val channelId: Long? = null,
    val startedAtEpochMs: Long? = null,
    val rangeStartMs: Long = 0L,
    val rangeEndMs: Long = 0L,
    /** Ms the first saved HLS segment starts before the requested trim start. */
    val trimOffsetMs: Long = 0L,
    val intervals: List<StoredChatInterval> = emptyList()
)

internal fun ReplayChatMessage.toStored(): StoredChatMessage = StoredChatMessage(
    offsetMs = offsetMs,
    id = message.id,
    sender = message.sender,
    avatarUrl = message.avatarUrl,
    senderColor = message.senderColor,
    content = message.content,
    badges = message.badges.map {
        StoredChatBadge(it.name, it.kind.name, it.imageUrl, it.giftedSubscriptions)
    },
    replyTo = message.replyTo?.let { StoredReply(it.messageId, it.senderName, it.content) }
)

internal fun StoredChatMessage.toReplay(): ReplayChatMessage = ReplayChatMessage(
    offsetMs = offsetMs,
    message = ChatMessage(
        id = id,
        sender = sender,
        avatarUrl = avatarUrl,
        senderColor = senderColor,
        content = content,
        tokens = ChatEmoteParser.parseEmotes(content),
        badges = badges.map {
            ChatBadge(
                it.name,
                runCatching { ChatBadgeKind.valueOf(it.kind) }.getOrDefault(ChatBadgeKind.GLOBAL),
                it.imageUrl,
                it.giftedSubscriptions
            )
        },
        replyTo = replyTo?.let { ReplyToInfo(it.messageId, it.senderName, it.content) }
    )
)

fun offlineChatFile(directory: File): File = File(directory, OFFLINE_CHAT_FILE_NAME)
fun offlineChatManifestFile(directory: File): File = File(directory, OFFLINE_CHAT_MANIFEST_FILE_NAME)
fun offlineChatFileForVideo(videoFile: File): File? = videoFile.parentFile?.let { offlineChatFile(it) }

/** Index of the one-hour chunk containing a download-relative [offsetMs]. */
fun offlineChatChunkIndex(offsetMs: Long): Int =
    (offsetMs.coerceAtLeast(0L) / OFFLINE_CHAT_CHUNK_MS).toInt()

/** File name of a chunk, e.g. `chat-0000.json` for the first hour. */
fun offlineChatChunkFileName(chunkIndex: Int): String = "chat-%04d.json".format(chunkIndex)

fun offlineChatChunkFile(directory: File, chunkIndex: Int): File =
    File(directory, offlineChatChunkFileName(chunkIndex))

private val chunkFileRegex = Regex("""chat-(\d{4})\.json""")

/** Chunk index encoded in a chunk file name, or null for any other file. */
fun offlineChatChunkIndexForFile(file: File): Int? =
    chunkFileRegex.matchEntire(file.name)?.groupValues?.getOrNull(1)?.toIntOrNull()

/**
 * True for every file that belongs to the offline chat (chunks, legacy file
 * and manifest). These files must never leave the device in a share/export.
 */
fun isOfflineChatFile(fileName: String): Boolean =
    fileName == OFFLINE_CHAT_FILE_NAME ||
        fileName == OFFLINE_CHAT_MANIFEST_FILE_NAME ||
        chunkFileRegex.matches(fileName)

fun listOfflineChatChunkFiles(directory: File): List<File> =
    directory.listFiles().orEmpty()
        .filter { offlineChatChunkIndexForFile(it) != null }
        .sortedBy { offlineChatChunkIndexForFile(it) }

fun offlineChatChunkStartMs(chunkIndex: Int): Long = chunkIndex.toLong() * OFFLINE_CHAT_CHUNK_MS

fun offlineChatChunksNeeded(positionMs: Long): Set<Int> {
    val current = offlineChatChunkIndex(positionMs)
    return setOf(current - 1, current, current + 1).filter { it >= 0 }.toSet()
}

fun DownloadEntity.chatReplaySource(): ChatReplaySource? =
    ChatReplaySource.from(channelId, chatStartedAt)

/** Convert an absolute offset (from the broadcast start) to a download-relative offset. */
fun rebaseChatOffset(absoluteOffsetMs: Long, startMs: Long): Long =
    (absoluteOffsetMs - startMs).coerceAtLeast(0)

/**
 * Apply the trimmed-download offset: the video starts [trimOffsetMs] after the
 * first saved segment actually begins, so a message at download-relative
 * offset [offsetMs] appears [trimOffsetMs] later in the trimmed video.
 */
fun applyTrimOffset(offsetMs: Long, trimOffsetMs: Long): Long =
    (offsetMs + trimOffsetMs.coerceAtLeast(0L)).coerceAtLeast(0L)

fun offlineChatRangeMs(
    startSec: Long?,
    endSec: Long?,
    durationSec: Long?,
    durationFormatted: String? = null
): Pair<Long, Long>? {
    val startMs = (startSec ?: 0L).coerceAtLeast(0L) * 1000L
    val endSecResolved = endSec ?: durationSec ?: parseDurationFormattedSeconds(durationFormatted)
        ?: return null
    val endMs = endSecResolved.coerceAtLeast(0L) * 1000L
    if (endMs <= startMs) return null
    return startMs to endMs
}

fun parseDurationFormattedSeconds(value: String?): Long? {
    val parts = value?.trim()?.split(":")?.takeIf { it.size == 2 || it.size == 3 } ?: return null
    val numbers = parts.map { it.toLongOrNull() ?: return null }
    if (numbers.any { it < 0 }) return null
    if (numbers.size == 3 && (numbers[1] >= 60 || numbers[2] >= 60)) return null
    if (numbers.size == 2 && numbers[1] >= 60) return null
    return if (numbers.size == 3) numbers[0] * 3600 + numbers[1] * 60 + numbers[2]
    else numbers[0] * 60 + numbers[1]
}

/** Intervals of [manifest] that are not fully saved and need a retry / online fallback. */
fun chatIntervalsNeedingRetry(manifest: StoredChatManifest): List<StoredChatInterval> =
    manifest.intervals.filter {
        it.status == ChatIntervalStatus.FAILED.name ||
            it.status == ChatIntervalStatus.MISSING.name ||
            it.truncated
    }

/** True when the hour containing [positionMs] has no complete saved chat. */
fun chatIntervalNeedsOnlineFallback(manifest: StoredChatManifest?, positionMs: Long): Boolean {
    if (manifest == null) return false
    val index = offlineChatChunkIndex(positionMs)
    val interval = manifest.intervals.firstOrNull { it.index == index } ?: return true
    return interval.status != ChatIntervalStatus.COMPLETE.name || interval.truncated
}

/**
 * Merge saved messages with online-fallback messages for the same range:
 * saved messages win, online ones fill the gaps, de-duplicated by id.
 */
internal fun mergeChatWithOnlineFallback(
    saved: List<ReplayChatMessage>,
    online: List<ReplayChatMessage>
): List<ReplayChatMessage> {
    val byId = LinkedHashMap<String, ReplayChatMessage>()
    for (entry in online) byId[entry.message.id] = entry
    for (entry in saved) byId[entry.message.id] = entry
    return byId.values.sortedBy { it.offsetMs }
}

internal suspend fun downloadChatReplay(
    source: ChatReplaySource,
    startMs: Long,
    endMs: Long,
    maxMessages: Int = MAX_OFFLINE_CHAT_MESSAGES_PER_CHUNK,
    fetchPage: suspend (Instant) -> ChatReplayPageDto
): List<ReplayChatMessage> {
    if (endMs <= startMs) return emptyList()
    val cappedEnd = minOf(endMs, startMs + MAX_OFFLINE_CHAT_RANGE_MS)
    val collected = LinkedHashMap<String, ReplayChatMessage>()
    var windowStart = startMs
    while (windowStart < cappedEnd && collected.size < maxMessages) {
        val windowEnd = minOf(windowStart + CHAT_REPLAY_WINDOW_MS, cappedEnd)
        val window = fetchChatReplayWindow(source, windowStart, windowEnd, fetchPage)
        for (entry in window) {
            if (entry.message.id !in collected) {
                collected[entry.message.id] =
                    entry.copy(offsetMs = rebaseChatOffset(entry.offsetMs, startMs))
            }
            if (collected.size >= maxMessages) break
        }
        windowStart = windowEnd
    }
    return collected.values.sortedBy { it.offsetMs }
}

data class ChunkedChatDownloadResult(
    val chunksWritten: List<Int> = emptyList(),
    val totalMessages: Int = 0,
    val failedChunk: Int? = null,
    val truncatedChunks: List<Int> = emptyList(),
    /** True when every interval in range was saved completely (no failure, no truncation). */
    val complete: Boolean = false
)

/**
 * Fetch chat replay for [startMs, endMs) chunk-by-chunk (one hour per chunk)
 * and write each chunk to `chat-XXXX.json` as soon as it completes, together
 * with an updated `chat-manifest.json` recording per-interval coverage.
 *
 * [alreadyComplete] lists chunk indices that are already fully saved (from a
 * previous run's manifest) — they are skipped, so a retry only fetches the
 * missing ones. [trimOffsetMs] is added to every stored offset so chat lines
 * up with a trimmed video whose first segment starts early.
 *
 * A failed chunk stops fetching (later chunks are left MISSING in the
 * manifest) but never throws, except for CancellationException — the video
 * is already marked COMPLETED by the time this runs, and must stay intact.
 */
internal suspend fun downloadChatReplayChunked(
    source: ChatReplaySource,
    startMs: Long,
    endMs: Long,
    directory: File,
    trimOffsetMs: Long = 0L,
    alreadyComplete: Set<Int> = emptySet(),
    fetchPage: suspend (Instant) -> ChatReplayPageDto
): ChunkedChatDownloadResult {
    if (endMs <= startMs) return ChunkedChatDownloadResult(complete = true)
    val cappedEnd = minOf(endMs, startMs + MAX_OFFLINE_CHAT_RANGE_MS)
    val lastChunk = offlineChatChunkIndex(cappedEnd - startMs - 1)
    val intervals = mutableListOf<StoredChatInterval>()
    val written = mutableListOf<Int>()
    val truncated = mutableListOf<Int>()
    var total = 0
    var failedChunk: Int? = null
    for (chunk in 0..lastChunk) {
        val chunkStart = startMs + offlineChatChunkStartMs(chunk)
        val chunkEnd = minOf(chunkStart + OFFLINE_CHAT_CHUNK_MS, cappedEnd)
        if (chunkEnd <= chunkStart) break
        if (chunk in alreadyComplete) {
            val existing = loadOfflineChatReplay(offlineChatChunkFile(directory, chunk)).orEmpty()
            intervals += StoredChatInterval(
                chunk, offlineChatChunkStartMs(chunk), offlineChatChunkStartMs(chunk) + (chunkEnd - chunkStart),
                existing.size, truncated = existing.size >= MAX_OFFLINE_CHAT_MESSAGES_PER_CHUNK,
                status = ChatIntervalStatus.COMPLETE.name
            )
            total += existing.size
            continue
        }
        val messages = try {
            downloadChatReplay(source, chunkStart, chunkEnd, fetchPage = fetchPage)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            failedChunk = chunk
            intervals += StoredChatInterval(
                chunk, offlineChatChunkStartMs(chunk), offlineChatChunkStartMs(chunk) + (chunkEnd - chunkStart),
                0, status = ChatIntervalStatus.FAILED.name
            )
            break
        }
        val isTruncated = messages.size >= MAX_OFFLINE_CHAT_MESSAGES_PER_CHUNK
        if (isTruncated) truncated += chunk
        if (messages.isNotEmpty()) {
            val rebased = messages.map {
                it.copy(offsetMs = applyTrimOffset(it.offsetMs + offlineChatChunkStartMs(chunk), trimOffsetMs))
            }
            val saved = saveOfflineChatReplay(offlineChatChunkFile(directory, chunk), rebased)
            if (!saved) {
                failedChunk = chunk
                intervals += StoredChatInterval(
                    chunk, offlineChatChunkStartMs(chunk), offlineChatChunkStartMs(chunk) + (chunkEnd - chunkStart),
                    0, status = ChatIntervalStatus.FAILED.name
                )
                break
            }
            written += chunk
            total += rebased.size
        }
        intervals += StoredChatInterval(
            chunk, offlineChatChunkStartMs(chunk), offlineChatChunkStartMs(chunk) + (chunkEnd - chunkStart),
            messages.size, truncated = isTruncated,
            status = if (isTruncated) ChatIntervalStatus.TRUNCATED.name else ChatIntervalStatus.COMPLETE.name
        )
        saveOfflineChatManifest(
            offlineChatManifestFile(directory),
            StoredChatManifest(
                channelId = source.channelId,
                startedAtEpochMs = source.startedAt.toEpochMilli(),
                rangeStartMs = startMs,
                rangeEndMs = cappedEnd,
                trimOffsetMs = trimOffsetMs,
                intervals = intervals.toList()
            )
        )
    }
    // Intervals after a failure were never attempted: record them as MISSING.
    if (failedChunk != null) {
        for (chunk in failedChunk + 1..lastChunk) {
            intervals += StoredChatInterval(
                chunk, offlineChatChunkStartMs(chunk), offlineChatChunkStartMs(chunk) + OFFLINE_CHAT_CHUNK_MS,
                0, status = ChatIntervalStatus.MISSING.name
            )
        }
        saveOfflineChatManifest(
            offlineChatManifestFile(directory),
            StoredChatManifest(
                channelId = source.channelId,
                startedAtEpochMs = source.startedAt.toEpochMilli(),
                rangeStartMs = startMs,
                rangeEndMs = cappedEnd,
                trimOffsetMs = trimOffsetMs,
                intervals = intervals.toList()
            )
        )
    }
    return ChunkedChatDownloadResult(
        written, total, failedChunk, truncated,
        complete = failedChunk == null && truncated.isEmpty()
    )
}

internal suspend fun loadOfflineChatChunksForPosition(
    directory: File,
    positionMs: Long
): Map<Int, List<ReplayChatMessage>> {
    val needed = offlineChatChunksNeeded(positionMs)
    val result = LinkedHashMap<Int, List<ReplayChatMessage>>()
    for (index in needed) {
        result[index] = loadOfflineChatReplay(offlineChatChunkFile(directory, index)).orEmpty()
    }
    return result
}

internal suspend fun saveOfflineChatReplay(file: File, messages: List<ReplayChatMessage>): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            file.writeText(
                offlineChatJson.encodeToString(
                    StoredChatReplay.serializer(),
                    StoredChatReplay(messages = messages.map { it.toStored() })
                )
            )
            true
        }.getOrDefault(false)
    }

internal suspend fun loadOfflineChatReplay(file: File): List<ReplayChatMessage>? =
    withContext(Dispatchers.IO) {
        runCatching {
            if (!file.isFile) return@runCatching null
            offlineChatJson.decodeFromString(StoredChatReplay.serializer(), file.readText())
                .messages.map { it.toReplay() }.sortedBy { it.offsetMs }
        }.getOrNull()
    }

internal suspend fun saveOfflineChatManifest(file: File, manifest: StoredChatManifest): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            file.writeText(offlineChatJson.encodeToString(StoredChatManifest.serializer(), manifest))
            true
        }.getOrDefault(false)
    }

internal suspend fun loadOfflineChatManifest(file: File): StoredChatManifest? =
    withContext(Dispatchers.IO) {
        runCatching {
            if (!file.isFile) return@runCatching null
            offlineChatJson.decodeFromString(StoredChatManifest.serializer(), file.readText())
        }.getOrNull()
    }

internal fun visibleOfflineChatMessages(
    messages: List<ReplayChatMessage>,
    positionMs: Long,
    limit: Int = 100
): List<ReplayChatMessage> =
    messages.filter { it.offsetMs <= positionMs.coerceAtLeast(0) }
        .sortedBy { it.offsetMs }
        .takeLast(limit.coerceAtLeast(0))
