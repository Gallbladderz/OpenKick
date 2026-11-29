/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import androidx.work.WorkInfo
import com.gallbladderz.openkick.core.data.local.ChatDownloadStatus
import com.gallbladderz.openkick.core.domain.chat.ChatMessage
import com.gallbladderz.openkick.core.domain.chat.ChatReplaySource
import com.gallbladderz.openkick.core.network.chat.ChatMessageDataDto
import com.gallbladderz.openkick.core.network.chat.ChatReplayPageDto
import com.gallbladderz.openkick.features.player.ReplayChatMessage
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineChatReplayV2Test {
    @get:Rule
    val temporary = TemporaryFolder()

    private val start = Instant.parse("2026-11-06T17:52:03Z")
    private val source = ChatReplaySource(16_957_782, start)

    @Test
    fun exportExcludesLegacyAndCheckpointChatFiles() {
        for (name in listOf(
            "chat.json", "chat-manifest.json", "chat-0009.json", "chat-٠٠٠٩.json",
            "chat-window-0009.json", "chat-manifest-v3.json", "chat-12345.tmp"
        )) assertTrue(name, isOfflineChatFile(name))
        for (name in listOf("video.m3u8", "video-0.ts", "video-0.m4s", "index.m3u8")) {
            assertFalse(name, isOfflineChatFile(name))
        }
    }

    @Test
    fun legacyLocalizedChunkNamesRemainReadable() {
        val dir = temporary.newFolder()
        val legacy = File(dir, "chat-٠٠٠٩.json").apply { writeText("") }
        assertEquals(9, offlineChatChunkIndexForFile(legacy))
        assertEquals(legacy, offlineChatChunkFile(dir, 9))
        assertEquals("chat-window-0009.json", chatWindowFile(dir, 9).name)
    }

    @Test
    fun seeksToLateWindowInTruncatedLegacyHour() {
        val hour = 3_600_000L
        val manifest = StoredChatManifest(intervals = listOf(
            StoredChatInterval(0, 0, hour, 2_000, truncated = true, status = ChatIntervalStatus.TRUNCATED.name),
            StoredChatInterval(1, hour, 2 * hour, messageCount = 10)
        ))
        assertEquals(ChatMediaRange(3_592_500, 3_607_500), onlineChatWindow(239, 2 * hour, 7_500, manifest))
        assertNull(onlineChatWindow(240, 2 * hour, 7_500, manifest))
        assertEquals(ChatMediaRange(hour, hour + 15_000), onlineChatWindow(
            240, 2 * hour, 0, manifest, missingFiles = setOf(1)
        ))
    }

    @Test
    fun onlineFallbackMergesWithoutDuplicatingSavedMessages() {
        val saved = listOf(replay("a", 1_000), replay("b", 2_000))
        val online = listOf(replay("b", 2_000), replay("c", 1_500))
        assertEquals(listOf("a", "c", "b"), mergeChatWithOnlineFallback(saved, online).map { it.message.id })
    }

    @Test
    fun visibleMessagesAreBoundedByPosition() {
        val messages = listOf(replay("a", 1_000), replay("b", 5_000), replay("c", 9_000))
        assertEquals(listOf("a", "b"), visibleOfflineChatMessages(messages, 5_000).map { it.message.id })
        assertEquals(listOf("b"), visibleOfflineChatMessages(messages, 5_000, limit = 1).map { it.message.id })
    }

    @Test
    fun storesChatFromActualFractionalStartOfFirstSavedSegment() = runBlocking {
        val dir = temporary.newFolder()
        val range = savedSegmentRange(9_750_000, 14_995_000, 5_005_000)
        assertEquals(ChatMediaRange(9_750, 20_000), range)
        val requests = mutableListOf<Instant>()
        val result = downloadChatBatch(source, range, dir) {
            requests += it
            page(it)
        }
        assertEquals(start.plusMillis(9_750), requests.first())
        assertTrue(result.complete)
        assertEquals(0L, loadOfflineChatReplay(chatWindowFile(dir, 0))?.first()?.offsetMs)
        assertEquals(9_750L, loadPlaybackChatManifest(dir)?.rangeStartMs)
    }

    @Test
    fun completedBatchResumesFromTheNextCheckpointAfterCancellation() = runBlocking {
        val dir = temporary.newFolder()
        val video = File(dir, "video.mp4").apply { writeText("saved video") }
        val range = ChatMediaRange(0, 180_000)
        val first = downloadChatBatch(source, range, dir, batchLimit = 1, fetchPage = ::page)
        assertEquals(ChatDownloadStatus.QUEUED, first.chatStatus())
        try {
            downloadChatBatch(source, range, dir, onCheckpoint = { throw CancellationException() }, fetchPage = ::page)
            error("Cancellation should propagate")
        } catch (_: CancellationException) {
            assertEquals("saved video", video.readText())
        }
        val requests = mutableListOf<Instant>()
        val last = downloadChatBatch(source, range, dir) { requests += it; page(it) }
        assertEquals(start.plusSeconds(120), requests.first())
        assertEquals(ChatDownloadStatus.COMPLETED, last.chatStatus())
        assertEquals(listOf(0, 1, 2), loadPlaybackChatManifest(dir)?.intervals?.map { it.index })
    }

    @Test
    fun failuresKeepSavedProgressAndStoppedJobsAreReconciled() = runBlocking {
        val dir = temporary.newFolder()
        val failed = downloadChatBatch(source, ChatMediaRange(0, 120_000), dir) {
            if (!it.isBefore(start.plusSeconds(60))) throw IOException("offline")
            page(it)
        }
        assertEquals(ChatDownloadStatus.PARTIAL, failed.chatStatus())
        assertEquals(50, failed.progress)
        assertEquals(listOf(0), loadPlaybackChatManifest(dir)?.intervals?.map { it.index })
        assertEquals(ChatDownloadStatus.CANCELLED, chatStatusAfterWorkerExit(WorkInfo.State.CANCELLED, 50))
        assertEquals(ChatDownloadStatus.PARTIAL, chatStatusAfterWorkerExit(WorkInfo.State.FAILED, 50))
        assertEquals(ChatDownloadStatus.FAILED, chatStatusAfterWorkerExit(null, 0))
        assertNull(chatStatusAfterWorkerExit(WorkInfo.State.BLOCKED, 50))
    }

    @Test
    fun coverageObserverDetectsNewFilesDuringTheSamePlaybackSession() = runBlocking {
        val dir = temporary.newFolder()
        val nextCheck = Channel<Unit>()
        val observed = mutableListOf<StoredChatManifest?>()
        val initialRead = CompletableDeferred<Unit>()
        val observation = launch {
            observePlaybackChatManifest(dir, downloading = true, awaitCheckpoint = { nextCheck.receive() })
                .onEach { initialRead.complete(Unit) }.take(2).toList(observed)
        }
        initialRead.await()
        downloadChatBatch(source, ChatMediaRange(0, 60_000), dir, fetchPage = ::page)
        nextCheck.send(Unit)
        observation.join()
        assertNull(observed.first())
        val saved = requireNotNull(observed.last())
        assertNull(onlineChatWindow(0, 60_000, 0, saved))
        assertTrue(chatWindowFile(dir, 0).isFile)
    }

    @Test
    fun downloadsPastTwoThousandMessagesInABusyHour() = runBlocking {
        val dir = temporary.newFolder()
        val range = ChatMediaRange(0, 480_000)
        val result = downloadChatBatch(source, range, dir) { timestamp ->
            ChatReplayPageDto(List(25) { index ->
                ChatMessageDataDto(id = "${timestamp.epochSecond}-$index", createdAt = timestamp.toString())
            })
        }
        assertTrue(result.complete)
        assertEquals(2_400, loadPlaybackChatManifest(dir)?.intervals?.sumOf { it.messageCount })
        assertEquals(420_000L, loadOfflineChatReplay(chatWindowFile(dir, 7))?.first()?.offsetMs)
    }

    private fun page(timestamp: Instant) = ChatReplayPageDto(listOf(
        ChatMessageDataDto(id = "message-$timestamp", content = "hello", createdAt = timestamp.toString())
    ))

    private fun replay(id: String, offset: Long) =
        ReplayChatMessage(offset, ChatMessage(id = id, sender = "user", senderColor = "", content = id, tokens = emptyList()))
}
