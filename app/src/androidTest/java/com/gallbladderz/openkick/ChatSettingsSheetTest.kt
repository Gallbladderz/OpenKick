/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.gallbladderz.openkick.core.datastore.ChatSettings
import com.gallbladderz.openkick.features.player.components.chat.ChatSettingsSheet
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSettingsSheetTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val context get() = instrumentation.targetContext

    @Test
    fun scrollingKeepsThePreviewPinnedAndTheSheetCanBeDismissed() {
        val show = mutableStateOf(false)
        val settings = mutableStateOf(ChatSettings())
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        TextButton(onClick = { show.value = true }) { Text("Open test sheet") }
                        if (show.value) {
                            val config = Configuration(LocalConfiguration.current).apply { screenHeightDp = 500 }
                            CompositionLocalProvider(LocalConfiguration provides config) {
                                ChatSettingsSheet(
                                    settings.value,
                                    onSettingsChange = { settings.value = it },
                                    onDismiss = { show.value = false }
                                )
                            }
                        }
                    }
                }
            }

            val preview = context.getString(R.string.chat_preview_message)
            val title = context.getString(R.string.chat_settings_title)
            val badges = context.getString(R.string.chat_channel_badges)
            val open = "Open test sheet"

            click(awaitLabel(open))
            awaitLabel(title)
            automation.waitForIdle(350, 5_000)
            val sheet = bounds(awaitNode("bottom sheet") { it.paneTitle != null })
            val windowBottom = bounds(automation.rootInActiveWindow).bottom
            assertEquals(windowBottom, sheet.bottom)
            assertTrue(sheet.height() <= (325 * context.resources.displayMetrics.density).roundToInt())
            val previewBounds = bounds(awaitLabel(preview))
            val list = bounds(awaitNode("settings list") { it.isScrollable })
            val gestureLimit = windowBottom - (48 * context.resources.displayMetrics.density).roundToInt()
            repeat(2) {
                swipe(list.centerX(), minOf(list.bottom - 20, gestureLimit), list.top + 20)
                automation.waitForIdle(350, 5_000)
            }
            awaitLabel(badges)
            assertEquals(previewBounds.top, bounds(awaitLabel(preview)).top)
            click(awaitLabel(badges))
            scenario.onActivity { assertTrue(!settings.value.showChannelBadges) }
            assertEquals(previewBounds.top, bounds(awaitLabel(preview)).top)

            val scroller = awaitNode("settings list") { it.isScrollable }
            assertTrue(scroller.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))
            automation.waitForIdle(350, 5_000)
            awaitNode("settings list") { it.isScrollable }.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            awaitLabel(context.getString(R.string.chat_text_size))
            automation.waitForIdle(350, 5_000)
            val atTop = bounds(awaitNode("settings list") { it.isScrollable })
            swipe(atTop.centerX(), atTop.top + 20, minOf(atTop.bottom - 8, gestureLimit))
            awaitLabel(open)

            click(awaitLabel(open))
            click(awaitLabel(context.getString(R.string.chat_settings_close)))
            awaitLabel(open)
            click(awaitLabel(open))
            awaitLabel(title)
            assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
            awaitLabel(open)
        }
    }

    private fun awaitLabel(label: String): AccessibilityNodeInfo = awaitNode(label) {
        it.text?.contains(label) == true || it.contentDescription?.toString() == label
    }

    private fun awaitNode(label: String, matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            nodes(automation.rootInActiveWindow).firstOrNull { it.isVisibleToUser && matches(it) }?.let { return it }
            SystemClock.sleep(50)
        }
        val visible = nodes(automation.rootInActiveWindow).filter { it.isVisibleToUser }
            .map { "${it.text ?: it.contentDescription ?: it.className} ${bounds(it)}" }.toList()
        throw AssertionError("Visible node missing: $label. Found $visible")
    }

    private fun nodes(node: AccessibilityNodeInfo?): Sequence<AccessibilityNodeInfo> = sequence {
        if (node == null) return@sequence
        yield(node)
        for (index in 0 until node.childCount) yieldAll(nodes(node.getChild(index)))
    }

    private fun bounds(node: AccessibilityNodeInfo) = Rect().also(node::getBoundsInScreen)

    private fun click(node: AccessibilityNodeInfo) {
        val target = generateSequence(node) { it.parent }.first { it.isClickable }
        assertTrue(target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun swipe(x: Int, start: Int, end: Int) {
        val down = SystemClock.uptimeMillis()
        for (step in 0..10) {
            val action = when (step) {
                0 -> MotionEvent.ACTION_DOWN
                10 -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x.toFloat(), start + (end - start) * step / 10f, 0)
            try {
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                assertTrue(automation.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
            SystemClock.sleep(16)
        }
    }
}
