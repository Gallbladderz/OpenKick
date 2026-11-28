/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import com.gallbladderz.openkick.core.domain.chat.ChatReplaySource
import com.gallbladderz.openkick.core.network.chat.ChatMessageDataDto
import com.gallbladderz.openkick.core.network.chat.ChatReplayPageDto
import com.gallbladderz.openkick.features.player.ReplayChatMessage
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineChatReplayV2Test {
    private val start = Instant.parse("2026-11-06T17:52:03Z")
    private val source = ChatReplaySource(16_957_782, start)

    @Test
    fun chatFilesAreIdentifiedForExportExclusion() {
        assertTrue(isOfflineChatFile("chat.json"))
        assertTrue(isOfflineChatFile("chat-manifest.json"))
        assertTrue(isOfflineChatFile("chat-0000.json"))
        assertTrue(isOfflineChatFile("chat-0009.json"))
        assertFalse(isOfflineChatFile("video.m3u8"))
        assertFalse(isOfflineChatFile("video-0.ts"))
        assertFalse(isOfflineChatFile("video-0.m4s"))
        assertFalse(isOfflineChatFile("index.m3u8"))
        assertFalse(isOfflineChatFile("chat-1.json"))
    }

    @Test
    fun chunkFileNamesRoundTrip() {
        assertEquals("chat-0000.json", offlineChatChunkFileName(0))
        assertEquals("chat-0009.json", offlineChatChunkFileName(9))
        assertEquals(9, offlineChatChunkIndexForFile(File("chat-0009.json")))
        assertEquals(null, offlineChatChunkIndexForFile(File("video.m3u8")))
        assertEquals(0, offlineChatChunkIndex(0L))
        assertEquals(1, offlineChatChunkIndex(3_600_000L))
        assertEquals(9, offlineChatChunkIndex(9 * 3_600_000L + 1_000L))
    }

    @Test
    fun trimOffsetShiftsStoredOffsets() {
        assertEquals(2_000L, applyTrimOffset(0L, 2_000L))
        assertEquals(62_000L, applyTrimOffset(60_000L, 2_000L))
        assertEquals(0L, applyTrimOffset(0L, 0L))
        assertEquals(5_000L, applyTrimOffset(5_000L, -1_000L))
    }

    @Test
    fun manifestListsFailedMissingAndTruncatedIntervalsForRetry() {
        val manifest = StoredChatManifest(
            intervals = listOf(
                StoredChatInterval(0, 0, 3_600_000, 10, status = ChatIntervalStatus.COMPLETE.name),
                StoredChatInterval(1, 3_600_000, 7_200_000, 0, status = ChatIntervalStatus.FAILED.name),
                StoredChatInterval(2, 7_200_000, 10_800_000, 0, status = ChatIntervalStatus.MISSING.name),
                StoredChatInterval(3, 10_800_000, 14_400_000, 2_000, truncated = true,
                    status = ChatIntervalStatus.TRUNCATED.name)
            )
        )
        assertEquals(listOf(1, 2, 3), chatIntervalsNeedingRetry(manifest).map { it.index })
        assertFalse(chatIntervalNeedsOnlineFallback(manifest, 1_000L))
        assertTrue(chatIntervalNeedsOnlineFallback(manifest, 3_600_000L + 1_000L))
        assertTrue(chatIntervalNeedsOnlineFallback(manifest, 10_800_000L))
        assertTrue(chatIntervalNeedsOnlineFallback(manifest, 99 * 3_600_000L))
        assertFalse(chatIntervalNeedsOnlineFallback(null, 1_000L))
    }

    @Test
    fun onlineFallbackMergesWithoutDuplicatingSavedMessages() {
        val saved = listOf(replay("a", 1_000L, "hello"), replay("b", 2_000L, "world"))
        val online = listOf(
            replay("b", 2_000L, "world-changed"),
            replay("c", 1_500L, "gap message")
        )
        val merged = mergeChatWithOnlineFallback(saved, online)
        assertEquals(listOf("a", "c", "b"), merged.map { it.message.id })
        assertEquals("world", merged.last().message.content)
    }

    @Test
    fun visibleMessagesAreBoundedByPosition() {
        val messages = listOf(replay("a", 1_000L), replay("b", 5_000L), replay("c", 9_000L))
        assertEquals(listOf("a", "b"), visibleOfflineChatMessages(messages, 5_000L).map { it.message.id })
        assertEquals(listOf("b"), visibleOfflineChatMessages(messages, 5_000L, limit = 1).map { it.message.id })
        assertEquals(emptyList<ReplayChatMessage>(), visibleOfflineChatMessages(messages, 0L))
    }

    @Test
    fun chunkedDownloadWritesManifestWithTrimOffset() = runBlocking {
        val dir = createTempDir("chat-v2")
        try {
            val result = downloadChatReplayChunked(
                source, 0L, 2 * 3_600_000L, dir, trimOffsetMs = 2_000L
            ) { timestamp -> oneMessagePage(timestamp) }
            assertTrue(result.complete)
            assertEquals(listOf(0, 1), result.chunksWritten)
            assertTrue(result.totalMessages > 0)
            val manifest = loadOfflineChatManifest(offlineChatManifestFile(dir))
            assertEquals(2_000L, manifest?.trimOffsetMs)
            assertEquals(2, manifest?.intervals?.size)
            assertTrue(manifest?.intervals?.all { it.status == ChatIntervalStatus.COMPLETE.name } == true)
            // Every stored offset carries the 2s trim offset.
            val first = loadOfflineChatReplay(offlineChatChunkFile(dir, 0)).orEmpty()
            assertTrue(first.isNotEmpty())
            assertTrue(first.all { it.offsetMs >= 2_000L })
            assertTrue(first.all { it.offsetMs % 1_000L == 0L })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun failedChunkIsRecordedAndLaterChunksStayMissing() = runBlocking {
        val dir = createTempDir("chat-v2-fail")
        try {
            val result = downloadChatReplayChunked(source, 0L, 3 * 3_600_000L, dir) { timestamp ->
                if (timestamp >= start.plusMillis(3_600_000L)) throw RuntimeException("rate limited")
                oneMessagePage(timestamp)
            }
            assertEquals(1, result.failedChunk)
            assertFalse(result.complete)
            assertEquals(listOf(0), result.chunksWritten)
            val manifest = loadOfflineChatManifest(offlineChatManifestFile(dir))
            val byIndex = manifest?.intervals?.associateBy { it.index }.orEmpty()
            assertEquals(ChatIntervalStatus.COMPLETE.name, byIndex[0]?.status)
            assertEquals(ChatIntervalStatus.FAILED.name, byIndex[1]?.status)
            assertEquals(ChatIntervalStatus.MISSING.name, byIndex[2]?.status)
            assertEquals(listOf(1, 2), chatIntervalsNeedingRetry(manifest!!).map { it.index })
            // The completed video chunk is still on disk after the failure.
            assertTrue(offlineChatChunkFile(dir, 0).isFile)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun retrySkipsAlreadyCompleteChunks() = runBlocking {
        val dir = createTempDir("chat-v2-retry")
        try {
            downloadChatReplayChunked(source, 0L, 2 * 3_600_000L, dir) { timestamp ->
                oneMessagePage(timestamp)
            }
            var chunk0Fetches = 0
            val result = downloadChatReplayChunked(
                source, 0L, 2 * 3_600_000L, dir, alreadyComplete = setOf(0)
            ) { timestamp ->
                if (timestamp < start.plusMillis(3_600_000L)) chunk0Fetches++
                oneMessagePage(timestamp)
            }
            assertEquals(0, chunk0Fetches)
            assertTrue(result.complete)
            assertEquals(listOf(1), result.chunksWritten)
            assertTrue(offlineChatChunkFile(dir, 0).isFile)
            assertTrue(offlineChatChunkFile(dir, 1).isFile)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun downloadChatReplayRespectsThePerChunkCap() = runBlocking {
        val messages = downloadChatReplay(source, 0L, 60_000L, maxMessages = 3) { timestamp ->
            ChatReplayPageDto(
                List(25) { index ->
                    ChatMessageDataDto(
                        id = "m-${timestamp.epochSecond}-$index",
                        content = "x",
                        createdAt = timestamp.plusSeconds(1).toString()
                    )
                }
            )
        }
        assertEquals(3, messages.size)
    }

    private fun oneMessagePage(timestamp: Instant) =
        ChatReplayPageDto(
            listOf(
                ChatMessageDataDto(
                    id = "m-${timestamp.epochSecond}",
                    content = "hello",
                    createdAt = timestamp.plusSeconds(2).toString()
                )
            )
        )

    private fun replay(id: String, offsetMs: Long, content: String = id) =
        ReplayChatMessage(
            offsetMs,
            com.gallbladderz.openkick.core.domain.chat.ChatMessage(
                id = id, sender = "user", senderColor = "", content = content, tokens = emptyList()
            )
        )
}
