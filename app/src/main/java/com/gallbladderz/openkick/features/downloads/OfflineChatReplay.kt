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
import com.gallbladderz.openkick.features.player.ReplayChatMessage
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Legacy single chat file (v1 downloads); chunked downloads use chat-XXXX.json instead. */
const val OFFLINE_CHAT_FILE_NAME = "chat.json"

/** Manifest written next to the chat chunks; records per-interval coverage. */
const val OFFLINE_CHAT_MANIFEST_FILE_NAME = "chat-manifest.json"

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

/** Coverage of a saved playback interval. */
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

/** File name of a chunk, e.g. `chat-0000.json` for the first hour. */
fun offlineChatChunkFileName(chunkIndex: Int): String = "chat-${chunkIndex.toString().padStart(4, '0')}.json"

fun offlineChatChunkFile(directory: File, chunkIndex: Int): File {
    val canonical = File(directory, offlineChatChunkFileName(chunkIndex))
    return if (canonical.isFile) canonical
    else directory.listFiles()?.firstOrNull { offlineChatChunkIndexForFile(it) == chunkIndex } ?: canonical
}

private val chunkFileRegex = Regex("""chat-(\p{Nd}{4})\.json""")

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
        chunkFileRegex.matches(fileName) ||
        fileName == "chat-manifest-v3.json" ||
        fileName.startsWith(CHAT_WINDOW_PREFIX) ||
        (fileName.startsWith("chat-") && fileName.endsWith(".tmp"))

fun DownloadEntity.chatReplaySource(): ChatReplaySource? =
    ChatReplaySource.from(channelId, chatStartedAt)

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

internal fun mergeChatWithOnlineFallback(
    saved: List<ReplayChatMessage>,
    online: List<ReplayChatMessage>
): List<ReplayChatMessage> {
    val byId = LinkedHashMap<String, ReplayChatMessage>()
    for (entry in online) byId[entry.message.id] = entry
    for (entry in saved) byId[entry.message.id] = entry
    return byId.values.sortedBy { it.offsetMs }
}

internal suspend fun saveOfflineChatReplay(file: File, messages: List<ReplayChatMessage>): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            file.writeChatCheckpoint(offlineChatJson.encodeToString(
                StoredChatReplay.serializer(),
                StoredChatReplay(messages = messages.map { it.toStored() })
            ))
        }.isSuccess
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
            file.writeChatCheckpoint(offlineChatJson.encodeToString(StoredChatManifest.serializer(), manifest))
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

private fun File.writeChatCheckpoint(json: String) {
    val temporary = Files.createTempFile(requireNotNull(parentFile).toPath(), "chat-", ".tmp")
    try {
        Files.write(temporary, json.toByteArray(Charsets.UTF_8))
        try {
            Files.move(temporary, toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        Files.deleteIfExists(temporary)
    }
}

internal fun visibleOfflineChatMessages(
    messages: List<ReplayChatMessage>,
    positionMs: Long,
    limit: Int = 100
): List<ReplayChatMessage> =
    messages.filter { it.offsetMs <= positionMs.coerceAtLeast(0) }
        .sortedBy { it.offsetMs }
        .takeLast(limit.coerceAtLeast(0))
