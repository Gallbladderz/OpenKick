/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.gallbladderz.openkick.core.data.local.DownloadEntity
import com.gallbladderz.openkick.core.data.local.ChatDownloadStatus
import com.gallbladderz.openkick.core.data.local.DownloadMediaType
import com.gallbladderz.openkick.core.data.local.DownloadStatus
import com.gallbladderz.openkick.core.datastore.AppTheme
import com.gallbladderz.openkick.core.ui.theme.OpenKickTheme
import com.gallbladderz.openkick.features.downloads.DownloadsContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun cardActionsAndFiltersUseTheCorrectDownload() {
        val recording = DownloadEntity(
            id = "saved",
            mediaType = DownloadMediaType.VOD,
            sourceId = "source",
            title = "Saved broadcast fixture",
            channelName = "Test channel",
            thumbnailUrl = "",
            qualityLabel = "1080p",
            qualityKey = null,
            startSec = 0,
            endSec = 39,
            filePath = "index.m3u8",
            fileSizeBytes = 38_000_000,
            status = DownloadStatus.COMPLETED,
            progress = 100,
            workId = "saved",
            chatStatus = ChatDownloadStatus.DOWNLOADING.name,
            chatProgress = 27
        )
        val pending = recording.copy(
            id = "pending",
            title = "Pending broadcast fixture",
            filePath = null,
            fileSizeBytes = 0,
            status = DownloadStatus.DOWNLOADING,
            progress = 42,
            chatStatus = ChatDownloadStatus.NONE.name,
            chatProgress = 0
        )
        val context = instrumentation.targetContext
        var played: String? = null
        var exported: String? = null
        var deleted: String? = null
        var cancelled: String? = null
        var retriedChat: String? = null
        val recordingState = mutableStateOf(recording)
        val theme = mutableStateOf(AppTheme.CATPPUCCIN_LATTE)
        val dynamicColors = mutableStateOf(false)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    OpenKickTheme(appTheme = theme.value, useDynamicColors = dynamicColors.value) {
                        DownloadsContent(
                            downloads = listOf(recordingState.value, pending),
                            sharing = null,
                            onBack = {},
                            onPlay = { played = it },
                            onCancel = {
                                cancelled = it
                                if (it == recording.id) {
                                    recordingState.value = recording.copy(chatStatus = ChatDownloadStatus.CANCELLED.name)
                                }
                            },
                            onRetry = {},
                            onRetryChat = { retriedChat = it },
                            onDelete = { deleted = it },
                            onShare = { exported = it.id }
                        )
                    }
                }
            }

            click(awaitLabel(recording.title))
            scenario.onActivity { assertEquals(recording.id, played) }

            val menu = context.getString(R.string.download_more_actions)
            awaitLabel(context.getString(R.string.chat_downloading, 27))
            click(awaitLabel(menu))
            click(awaitLabel(context.getString(R.string.chat_download_cancel)))
            scenario.onActivity { assertEquals(recording.id, cancelled) }
            awaitLabel(context.getString(R.string.chat_download_cancelled))
            click(awaitLabel(menu))
            click(awaitLabel(context.getString(R.string.chat_retry)))
            scenario.onActivity { assertEquals(recording.id, retriedChat) }

            click(awaitLabel(menu))
            click(awaitLabel(context.getString(R.string.download_hls_share)))
            scenario.onActivity { assertEquals(recording.id, exported) }

            val delete = context.getString(R.string.download_delete)
            click(awaitLabel(menu))
            click(awaitLabel(delete))
            awaitLabel(context.getString(R.string.download_delete_message))
            scenario.onActivity { assertEquals(null, deleted) }
            click(awaitLabel(delete, requireClick = true))
            scenario.onActivity { assertEquals(recording.id, deleted) }

            awaitLabel(context.getString(R.string.download_percent, 42))
            click(awaitLabel(context.getString(R.string.download_cancel)))
            scenario.onActivity { assertEquals(pending.id, cancelled) }
            click(awaitLabel(context.getString(R.string.download_clips)))
            val empty = context.getString(R.string.download_empty_clips)
            awaitLabel(empty)
            for ((nextTheme, dynamic) in listOf(AppTheme.LIGHT to false, AppTheme.DARK to false, AppTheme.DARK to true)) {
                scenario.onActivity {
                    theme.value = nextTheme
                    dynamicColors.value = dynamic
                }
                instrumentation.waitForIdleSync()
                awaitLabel(empty)
            }
        }
    }

    private fun awaitLabel(label: String, requireClick: Boolean = false): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            nodes(instrumentation.uiAutomation.rootInActiveWindow).firstOrNull { node ->
                node.isVisibleToUser &&
                    (node.text?.contains(label) == true || node.contentDescription?.toString() == label) &&
                    (!requireClick || generateSequence(node) { it.parent }.any { it.isClickable })
            }?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError("Visible label missing: $label")
    }

    private fun nodes(node: AccessibilityNodeInfo?): Sequence<AccessibilityNodeInfo> = sequence {
        if (node == null) return@sequence
        yield(node)
        for (index in 0 until node.childCount) yieldAll(nodes(node.getChild(index)))
    }

    private fun click(node: AccessibilityNodeInfo) {
        val target = generateSequence(node) { it.parent }.first { it.isClickable }
        assertTrue(target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
}
