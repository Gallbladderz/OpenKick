/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.downloads

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gallbladderz.openkick.MainActivity
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.data.local.ChatDownloadStatus
import com.gallbladderz.openkick.core.data.local.DownloadDao
import com.gallbladderz.openkick.core.data.local.DownloadEntity
import com.gallbladderz.openkick.core.data.local.DownloadMediaType
import com.gallbladderz.openkick.core.data.local.DownloadStatus
import com.gallbladderz.openkick.core.data.repository.ClipRepository
import com.gallbladderz.openkick.core.domain.chat.ChatReplaySource
import com.gallbladderz.openkick.features.profile.StreamerProfileRepository
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Downloads the video only. The video is marked COMPLETED (progress 100) as
 * soon as its own download finishes — it no longer waits at 99% for chat.
 * Chat replay is a separate job ([ChatDownloadWorker], enqueued below):
 * cancelling or failing it leaves the completed video untouched.
 */
@UnstableApi
internal class DownloadWorker(
    context: Context,
    parameters: WorkerParameters,
    private val dao: DownloadDao,
    private val engine: DownloadEngine,
    private val clips: ClipRepository,
    private val videos: StreamerProfileRepository
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val entryId = inputData.getString(DOWNLOAD_ID) ?: return@withContext Result.failure()
        val entry = dao.get(entryId) ?: return@withContext Result.failure()
        val workId = id.toString()
        if (dao.updateActive(entryId, workId, DownloadStatus.DOWNLOADING, 0) == 0) {
            return@withContext Result.success()
        }
        val directory = downloadDirectory(applicationContext, entry)
        try {
            directory.deleteRecursively()
            if (!directory.mkdirs()) throw IOException()
            setForeground(notification(entry.title, 0))
            val metadata = when (entry.mediaType) {
                DownloadMediaType.CLIP -> clips.fetchClip(entry.sourceId).getOrThrow().let {
                    DownloadMetadata(it.videoUrl, it.chatReplay, null, it.durationFormatted)
                }
                DownloadMediaType.VOD -> videos.fetchVideoPlayback(entry.sourceId, entry.title).getOrThrow().let {
                    DownloadMetadata(it.videoUrl, it.chatReplay, it.broadcastEndedAt, it.durationFormatted)
                }
            }
            // Persist the chat source before the video completes, so the
            // separate chat job can run (or be retried) even after a restart.
            val trimOffsetMs = computeTrimOffsetMs(metadata.videoUrl, entry)
            metadata.chatReplay?.let { source ->
                dao.updateChatSource(entryId, source.channelId, source.startedAt.toString(), trimOffsetMs)
            } ?: dao.updateChatSource(entryId, null, null, trimOffsetMs)
            ensureActive()
            var lastProgress = 0
            val file = engine.download(metadata.videoUrl, entry, directory) { progress ->
                if (progress == lastProgress) return@download
                if (dao.updateActive(entryId, workId, DownloadStatus.DOWNLOADING, progress) == 0) {
                    throw CancellationException()
                }
                lastProgress = progress
                setForeground(notification(entry.title, progress))
            }
            // Video first: complete it now, then hand chat over to its own job.
            // Enqueueing chat must never fail the already-completed video.
            val size = directory.listFiles().orEmpty().sumOf { it.length() }
            dao.complete(entryId, workId, file.absolutePath, size)
            runCatching { enqueueChatDownload(entryId, metadata) }
                .onFailure {
                    dao.updateChatStatus(entryId, ChatDownloadStatus.FAILED.name, 0)
                }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = when (e.message) {
                "range" -> R.string.download_range_error
                "quality" -> R.string.download_quality_unavailable
                "unsupported" -> R.string.download_unsupported
                else -> R.string.download_error
            }
            dao.updateActive(entryId, workId, DownloadStatus.FAILED, dao.get(entryId)?.progress ?: 0,
                applicationContext.getString(message))
            Result.failure()
        } finally {
            withContext(NonCancellable) {
                val persisted = dao.get(entryId)
                // Only a failed/cancelled video loses its directory. A
                // completed video is never deleted because of chat.
                if (persisted?.workId != workId || persisted.status != DownloadStatus.COMPLETED) {
                    directory.deleteRecursively()
                }
            }
        }
    }

    /**
     * How much earlier the first saved HLS segment starts than the requested
     * trim start, in ms. 0 for full downloads and non-HLS videos.
     */
    private suspend fun computeTrimOffsetMs(videoUrl: String, entry: DownloadEntity): Long {
        val startSec = entry.startSec ?: return 0L
        val actualStartSec = try {
            engine.firstSegmentStartSec(videoUrl, entry)
        } catch (_: Exception) {
            null
        } ?: return 0L
        return ((startSec - actualStartSec) * 1000L).coerceAtLeast(0L)
    }

    private suspend fun enqueueChatDownload(entryId: String, metadata: DownloadMetadata) {
        val source = metadata.chatReplay ?: return
        val range = offlineChatRangeMs(
            dao.get(entryId)?.startSec, dao.get(entryId)?.endSec,
            dao.get(entryId)?.durationSec, metadata.durationFormatted
        ) ?: return
        if (range.second <= range.first) return
        val request = OneTimeWorkRequestBuilder<ChatDownloadWorker>()
            .setInputData(workDataOf(ChatDownloadWorker.DOWNLOAD_ID to entryId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        dao.updateChatStatus(entryId, ChatDownloadStatus.QUEUED.name, 0)
        dao.updateChatWorkId(entryId, request.id.toString())
        WorkManager.getInstance(applicationContext).enqueue(request)
    }

    private fun notification(title: String, progress: Int): ForegroundInfo {
        val context = applicationContext
        val channel = "downloads"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, context.getString(R.string.downloads), NotificationManager.IMPORTANCE_LOW)
        )
        val openApp = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val content = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.download_in_progress))
            .setProgress(100, progress, progress == 0)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(openApp)
            .addAction(0, context.getString(R.string.download_cancel),
                WorkManager.getInstance(context).createCancelPendingIntent(id))
            .build()
        val notificationId = (id.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(notificationId, content, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, content)
        }
    }

    companion object {
        const val DOWNLOAD_ID = "downloadId"
    }
}

internal data class DownloadMetadata(
    val videoUrl: String,
    val chatReplay: ChatReplaySource?,
    val broadcastEndedAt: Instant?,
    /** Duration formatted as "MM:SS"/"H:MM:SS"; only a last-resort chat-range fallback. */
    val durationFormatted: String?
)
