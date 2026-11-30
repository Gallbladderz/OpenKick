/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick

import android.content.res.Configuration
import android.graphics.Rect
import android.os.SystemClock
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
import com.gallbladderz.openkick.core.ui.components.StreamFilterBottomSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamFilterBottomSheetTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val context get() = instrumentation.targetContext

    @Test
    fun resetChangesTheDraftAndApplySubmitsTheSelectedFilters() {
        val show = mutableStateOf(false)
        var applied: Pair<String, Set<String>>? = null
        val open = "Open filters fixture"
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        TextButton(onClick = { show.value = true }) { Text(open) }
                        if (show.value) {
                            val config = Configuration(LocalConfiguration.current).apply { screenHeightDp = 420 }
                            CompositionLocalProvider(LocalConfiguration provides config) {
                                StreamFilterBottomSheet(
                                    currentSort = "featured",
                                    currentLanguages = setOf("en"),
                                    onDismissRequest = { show.value = false },
                                    onApply = { sort, languages ->
                                        applied = sort to languages
                                        show.value = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            val reset = context.getString(R.string.stream_filters_reset)
            val apply = context.getString(R.string.apply)
            click(awaitLabel(open))
            awaitLabel(reset)
            automation.waitForIdle(350, 5_000)
            val sheet = awaitNode("bottom sheet") { it.paneTitle != null }
            assertEquals(bounds(automation.rootInActiveWindow).bottom, bounds(sheet).bottom)
            val applyBounds = bounds(awaitLabel(apply))
            val scroll = awaitNode("scrollable filter options") { it.isScrollable }
            assertTrue(scroll.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))
            automation.waitForIdle(350, 5_000)
            assertEquals(applyBounds, bounds(awaitLabel(apply)))
            click(awaitLabel(reset))
            scenario.onActivity { assertEquals(null, applied) }
            click(awaitLabel(apply))
            scenario.onActivity { assertEquals("viewer_count_desc" to emptySet<String>(), applied) }

            click(awaitLabel(open))
            click(awaitLabel(context.getString(R.string.english_lang)))
            click(awaitLabel(context.getString(R.string.russian_lang)))
            awaitLabel(context.getString(R.string.stream_languages_selected, 1))
            click(awaitLabel(apply))
            scenario.onActivity { assertEquals("featured" to setOf("ru"), applied) }
        }
    }

    private fun awaitLabel(label: String): AccessibilityNodeInfo = awaitNode(label) {
        it.text?.toString() == label || it.contentDescription?.toString() == label
    }

    private fun awaitNode(label: String, matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            nodes(automation.rootInActiveWindow).firstOrNull { it.isVisibleToUser && matches(it) }?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError("Visible node missing: $label")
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
}
