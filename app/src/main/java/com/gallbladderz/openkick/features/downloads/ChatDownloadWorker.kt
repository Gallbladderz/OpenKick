
/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import android.content.Context
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gallbladderz.openkick.core.data.local.ChatDownloadStatus
import com.gallbladderz.openkick.core.data.local.DownloadDao
import com.gallbladderz.openkick.core.data.local.DownloadEntity
import com.gallbladderz.openkick.core.network.api.KickApiService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal val chatWorkScheduling = Mutex()

internal fun chatWorkName(id: String) = "download-chat:$id"

internal fun chatStatusAfterWorkerExit(state: WorkInfo.State?, progress: Int): ChatDownloadStatus? =
    when (state) {
        WorkInfo.State.CANCELLED -> ChatDownloadStatus.CANCELLED
        null, WorkInfo.State.FAILED, WorkInfo.State.SUCCEEDED ->
            if (progress > 0) ChatDownloadStatus.PARTIAL else ChatDownloadStatus.FAILED
        else -> null
    }

internal fun ChatBatchResult.chatStatus(): ChatDownloadStatus = when {
    complete -> ChatDownloadStatus.COMPLETED
    failed && progress > 0 -> ChatDownloadStatus.PARTIAL
    failed -> ChatDownloadStatus.FAILED
    else -> ChatDownloadStatus.QUEUED
}

@UnstableApi
internal suspend fun scheduleChatDownload(
    workManager: WorkManager,
    dao: DownloadDao,
    entry: DownloadEntity,
    progress: Int = entry.chatProgress,
    continuation: Boolean = false
): Unit = chatWorkScheduling.withLock {
    val request = OneTimeWorkRequestBuilder<ChatDownloadWorker>()
        .setInputData(workDataOf(ChatDownloadWorker.DOWNLOAD_ID to entry.id))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    val workId = request.id.toString()
    if (dao.claimChatWork(entry.id, entry.chatWorkId, entry.chatStatus, workId, progress) == 0) return@withLock
    try {
        val policy = if (continuation) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
        workManager.enqueueUniqueWork(chatWorkName(entry.id), policy, request).result.get()
        Unit
    } catch (e: Exception) {
        dao.updateChatStatus(entry.id, workId, ChatDownloadStatus.FAILED.name, progress)
        Log.w("ChatDownloadWorker", "Could not schedule chat download", e)
    }
}

@UnstableApi
internal class ChatDownloadWorker(
    context: Context,
    parameters: WorkerParameters,
    private val dao: DownloadDao,
    private val api: KickApiService
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val entryId = inputData.getString(DOWNLOAD_ID) ?: return@withContext Result.failure()
        val entry = dao.get(entryId) ?: return@withContext Result.success()
        val workId = id.toString()
        val source = entry.chatReplaySource()
        val range = entry.chatMediaRange()
        val directory = entry.existingFile()?.parentFile
        var progress = entry.chatProgress
        if (dao.updateChatStatus(entryId, workId, ChatDownloadStatus.DOWNLOADING.name, progress) == 0) {
            return@withContext Result.success()
        }
        try {
            if (source == null || range == null || directory == null) {
                dao.updateChatStatus(entryId, workId, ChatDownloadStatus.FAILED.name, progress)
                return@withContext Result.success()
            }
            val batch = downloadChatBatch(source, range, directory, onCheckpoint = { current ->
                progress = current
                if (dao.updateChatStatus(entryId, workId, ChatDownloadStatus.DOWNLOADING.name, current) == 0) {
                    throw CancellationException()
                }
            }) { timestamp ->
                api.getChatReplay(source.channelId, timestamp.toString()).data
            }
            val status = batch.chatStatus()
            if (status == ChatDownloadStatus.QUEUED) {
                withContext(NonCancellable) {
                    scheduleChatDownload(
                        WorkManager.getInstance(applicationContext), dao,
                        entry.copy(chatStatus = ChatDownloadStatus.DOWNLOADING.name),
                        progress = batch.progress, continuation = true
                    )
                }
            } else {
                dao.updateChatStatus(entryId, workId, status.name, batch.progress)
            }
            Result.success()
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                dao.updateChatStatus(entryId, workId, ChatDownloadStatus.QUEUED.name, progress)
            }
            throw e
        } catch (e: Exception) {
            Log.w("ChatDownloadWorker", "Chat replay download failed for $entryId", e)
            dao.updateChatStatus(entryId, workId, ChatBatchResult(progress, false, true).chatStatus().name, progress)
            Result.success()
        }
    }

    companion object {
        const val DOWNLOAD_ID = "downloadId"
    }
}
