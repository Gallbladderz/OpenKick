/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import android.content.Context
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.gallbladderz.openkick.core.data.local.ChatDownloadStatus
import com.gallbladderz.openkick.core.data.local.DownloadDao
import com.gallbladderz.openkick.core.data.local.DownloadStatus
import com.gallbladderz.openkick.core.network.api.KickApiService
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downloads the chat replay for an already-completed video, as a job of its
 * own — separate from [DownloadWorker], with its own progress and status.
 *
 * Cancelling or failing this job never touches the video: it only writes
 * `chat-XXXX.json` chunk files plus `chat-manifest.json` next to it, and
 * records FAILED/PARTIAL in the download row. A later run (manual "retry
 * chat", or a re-enqueue) reads the manifest and fetches only the intervals
 * that are still missing, truncated or failed.
 *
 * A full 10h chat is thousands of API calls and may hit Kick rate limits;
 * chunks already written are kept, so the video still has partial chat.
 */
@UnstableApi
internal class ChatDownloadWorker(
    context: Context,
    parameters: WorkerParameters,
    private val dao: DownloadDao,
    private val api: KickApiService
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val entryId = inputData.getString(DOWNLOAD_ID) ?: return@withContext Result.failure()
        val entry = dao.get(entryId) ?: return@withContext Result.failure()
        // The video must already be completed; this job never creates or
        // deletes video files, and never runs for a failed/cancelled video.
        if (entry.status != DownloadStatus.COMPLETED) return@withContext Result.success()
        val source = entry.chatReplaySource() ?: run {
            dao.updateChatStatus(entryId, ChatDownloadStatus.NONE.name, 0)
            return@withContext Result.success()
        }
        val directory = downloadDirectory(applicationContext, entry)
        if (!directory.isDirectory) {
            dao.updateChatStatus(entryId, ChatDownloadStatus.FAILED.name, 0)
            return@withContext Result.success()
        }
        val range = offlineChatRangeMs(entry.startSec, entry.endSec, entry.durationSec)
            ?: run {
                Log.i(TAG, "Skipping chat replay for $entryId: unknown download end")
                dao.updateChatStatus(entryId, ChatDownloadStatus.NONE.name, 0)
                return@withContext Result.success()
            }
        dao.updateChatStatus(entryId, ChatDownloadStatus.DOWNLOADING.name, 0)
        try {
            val existingManifest = loadOfflineChatManifest(offlineChatManifestFile(directory))
            val alreadyComplete = existingManifest?.intervals
                ?.filter { it.status == ChatIntervalStatus.COMPLETE.name && !it.truncated }
                ?.map { it.index }?.toSet().orEmpty()
            val totalChunks = offlineChatChunkIndex(range.second - range.first - 1) + 1
            val result = downloadChatReplayChunked(
                source, range.first, range.second, directory,
                trimOffsetMs = entry.trimOffsetMs,
                alreadyComplete = alreadyComplete
            ) { timestamp ->
                api.getChatReplay(source.channelId, timestamp.toString()).data
            }
            val progress = if (totalChunks > 0) {
                ((result.chunksWritten.size + alreadyComplete.size).coerceAtMost(totalChunks) * 100 / totalChunks)
            } else 100
            val status = when {
                result.complete -> ChatDownloadStatus.COMPLETED
                result.chunksWritten.isNotEmpty() || alreadyComplete.isNotEmpty() -> ChatDownloadStatus.PARTIAL
                else -> ChatDownloadStatus.FAILED
            }
            dao.updateChatStatus(entryId, status.name, progress)
            if (result.failedChunk != null) {
                Log.w(TAG, "Chat replay for $entryId stopped at chunk ${result.failedChunk} " +
                    "(${result.totalMessages} messages kept, ${result.truncatedChunks.size} truncated)")
            } else {
                Log.i(TAG, "Chat replay saved for $entryId: ${result.totalMessages} messages, " +
                    "complete=${result.complete}")
            }
            // Always success: a chat failure is not a video failure, and
            // WorkManager must not retry by deleting anything.
            Result.success()
        } catch (e: CancellationException) {
            // Cancelled mid-download: keep whatever chunks were written and
            // leave the manifest as-is, so a retry resumes from there.
            dao.updateChatStatus(entryId, ChatDownloadStatus.FAILED.name, entry.chatProgress)
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Chat replay download failed for $entryId", e)
            dao.updateChatStatus(entryId, ChatDownloadStatus.FAILED.name, entry.chatProgress)
            Result.success()
        }
    }

    companion object {
        const val DOWNLOAD_ID = "downloadId"
        private const val TAG = "ChatDownloadWorker"
    }
}
