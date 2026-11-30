/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.gallbladderz.openkick.core.domain.model.StreamUiModel
import com.gallbladderz.openkick.features.home.HomeScreen
import com.gallbladderz.openkick.features.home.HomeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Test
    fun heroPagesFilterStateAndStreamActionsRemainIndependent() {
        val streams = (1..6).map { i ->
            StreamUiModel(
                id = "$i",
                streamerName = "channel-$i",
                title = "Fixture stream $i",
                viewers = 100 + i,
                category = "Fixture game",
                categorySlug = "fixture-game",
                thumbnailUrl = "",
                avatarUrl = "android.resource://${context.packageName}/${R.drawable.ic_stream_notification}",
                displayName = "Fixture streamer $i"
            )
        }
        val activeFilters = mutableStateOf(false)
        var profile: String? = null
        var played: String? = null
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        HomeScreen(
                            state = HomeUiState.Success(streams, emptyList()),
                            isRefreshing = false,
                            onRefresh = {},
                            onLoadMoreStreams = {},
                            onLoadMoreClips = {},
                            onFetchHomeData = {},
                            onSearchClick = {},
                            onStreamClick = { played = it },
                            onProfileClick = { profile = it },
                            onFilterClick = { activeFilters.value = true },
                            isGridMode = false,
                            onGridModeChange = {},
                            hasActiveStreamFilters = activeFilters.value
                        )
                    }
                }
            }

            awaitState(context.getString(R.string.home_hero_page, 1, 5))
            val scrollRight = AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT.id
            val pager = awaitNode("hero pager") { node -> node.actionList.any { it.id == scrollRight } }
            assertTrue(pager.performAction(scrollRight))
            awaitState(context.getString(R.string.home_hero_page, 2, 5))

            val filterLabel = context.getString(R.string.filter_sort)
            val gridLabel = context.getString(R.string.toggle_view)
            val gridBounds = buttonBounds(awaitLabel(gridLabel))
            val filterBounds = buttonBounds(awaitLabel(filterLabel))
            assertEquals(gridBounds.width(), filterBounds.width())
            assertEquals(gridBounds.height(), filterBounds.height())
            assertEquals(gridBounds.centerY(), filterBounds.centerY())

            click(awaitLabel(filterLabel))
            awaitState(context.getString(R.string.home_filters_active))
            assertEquals(filterBounds, buttonBounds(awaitLabel(filterLabel)))
            val actions = context.getString(R.string.home_stream_actions)
            val goToProfile = context.getString(R.string.action_go_to_profile)
            click(awaitLabel(actions))
            click(awaitLabel(goToProfile))
            scenario.onActivity {
                assertEquals("channel-6", profile)
                assertEquals(null, played)
            }

            val feed = awaitLabel(streams.last().title)
            val longPress = generateSequence(feed) { it.parent }.first { it.isLongClickable }
            assertTrue(longPress.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK))
            awaitLabel(goToProfile)
        }
    }

    private fun awaitLabel(label: String) = awaitNode(label) {
        it.text?.contains(label) == true || it.contentDescription?.toString() == label
    }

    private fun awaitState(label: String) = awaitNode(label) { it.stateDescription?.toString() == label }

    private fun awaitNode(label: String, matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            nodes(instrumentation.uiAutomation.rootInActiveWindow)
                .firstOrNull { it.isVisibleToUser && matches(it) }?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError("Visible node missing: $label")
    }

    private fun nodes(node: AccessibilityNodeInfo?): Sequence<AccessibilityNodeInfo> = sequence {
        if (node == null) return@sequence
        yield(node)
        for (index in 0 until node.childCount) yieldAll(nodes(node.getChild(index)))
    }

    private fun click(node: AccessibilityNodeInfo) {
        assertTrue(button(node).performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun buttonBounds(node: AccessibilityNodeInfo): Rect = Rect().also(button(node)::getBoundsInScreen)

    private fun button(node: AccessibilityNodeInfo) =
        generateSequence(node) { it.parent }.first { it.isClickable }
}
