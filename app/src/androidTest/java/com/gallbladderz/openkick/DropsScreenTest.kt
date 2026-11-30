/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.gallbladderz.openkick.core.network.dto.DropCampaign
import com.gallbladderz.openkick.core.network.dto.DropCategory
import com.gallbladderz.openkick.core.network.dto.DropReward
import com.gallbladderz.openkick.features.drops.DropsContent
import com.gallbladderz.openkick.features.drops.DropsState
import com.gallbladderz.openkick.features.drops.DropsTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DropsScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun campaignShowsProgressDetailsAndCategoryAction() {
        val campaign = DropCampaign(
            id = "campaign",
            name = "Major test campaign",
            status = "active",
            category = DropCategory("Counter-Strike 2", "counter-strike-2"),
            rewards = listOf(DropReward("reward", "Emote", requiredMinutes = 60))
        )
        val upcoming = campaign.copy(id = "upcoming", name = "Future test campaign", status = "upcoming")
        val state = DropsState(
            generation = 1L,
            catalog = listOf(campaign, upcoming),
            progress = listOf(campaign.copy(progressMinutes = 30))
        )
        val context = instrumentation.targetContext
        val selected = mutableStateOf(DropsTab.CAMPAIGNS)
        var destination: String? = null
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        DropsContent(
                            tab = selected.value,
                            onSelectTab = { selected.value = it },
                            state = state,
                            onBack = {},
                            onSignIn = {},
                            onRefresh = {},
                            onClaim = {},
                            onCategoryClick = { destination = it },
                            onChannelClick = {}
                        )
                    }
                }
            }

            val remaining = context.getString(R.string.drops_watch_remaining, context.getString(R.string.drops_minutes, 30))
            awaitText(remaining)
            click(awaitText(context.getString(R.string.drops_more_details)))
            awaitText(context.getString(R.string.drops_details_channels))
            awaitText(context.getString(R.string.drops_details_category_wide))
            awaitText(context.getString(R.string.drops_details_how_to_earn))
            click(awaitText(context.getString(R.string.drops_details_close)))
            val participate = context.getString(R.string.drops_participate)
            click(awaitText(participate))
            scenario.onActivity { assertEquals("counter-strike-2", destination) }

            click(awaitText(context.getString(R.string.drops_coming_soon)))
            awaitText("Future test campaign")
            assertTrue(instrumentation.uiAutomation.rootInActiveWindow.findAccessibilityNodeInfosByText(participate).isEmpty())
        }
    }

    private fun awaitText(text: String): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            val root = instrumentation.uiAutomation.rootInActiveWindow
            nodes(root).firstOrNull { it.isVisibleToUser && it.text?.toString() == text }?.let { return it }
            SystemClock.sleep(50)
        }
        val visible = nodes(instrumentation.uiAutomation.rootInActiveWindow)
            .filter { it.isVisibleToUser }.mapNotNull { it.text }.toList()
        throw AssertionError("Visible text missing: $text. Found $visible")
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
