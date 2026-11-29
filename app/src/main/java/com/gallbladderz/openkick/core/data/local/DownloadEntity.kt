/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val mediaType: DownloadMediaType,
    val sourceId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val qualityLabel: String,
    val qualityKey: String?,
    val startSec: Long?,
    val endSec: Long?,
    val filePath: String? = null,
    val fileSizeBytes: Long = 0,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Int = 0,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val workId: String,
    val durationSec: Long? = null,
    val channelAvatarUrl: String? = null,
    /** Kick channel id + broadcast start, persisted so offline chat can be fetched later. */
    val channelId: Long? = null,
    val chatStartedAt: String? = null,
    /** Offline chat download state: NONE, QUEUED, DOWNLOADING, COMPLETED, PARTIAL, FAILED, CANCELLED. */
    val chatStatus: String = ChatDownloadStatus.NONE.name,
    val chatProgress: Int = 0,
    val chatWorkId: String? = null,
    /** How much earlier (ms) the first saved HLS segment starts than the requested trim start. */
    val trimOffsetMs: Long = 0L,
    val chatStartMs: Long? = null,
    val chatEndMs: Long? = null
)

enum class ChatDownloadStatus { NONE, QUEUED, DOWNLOADING, COMPLETED, PARTIAL, FAILED, CANCELLED }

enum class DownloadMediaType { CLIP, VOD }
enum class DownloadStatus { QUEUED, DOWNLOADING, COMPLETED, FAILED, CANCELLED }
