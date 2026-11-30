/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.rewards

import com.gallbladderz.openkick.core.network.dto.RewardAccountLevel
import com.gallbladderz.openkick.core.network.dto.RewardAccountResponse
import com.gallbladderz.openkick.core.network.dto.RewardStreak
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RewardAccountProgressTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun levelUsesProgressWithinTheCurrentLevelAndKeepsTheChatBadge() {
        val level = json.decodeFromString<RewardAccountResponse<RewardAccountLevel>>(
            """
            {"data":{"level":29,"total_xp":30164,"progress_xp":1996,"xp_to_next_level":1111,
              "badge":{"name":"level","image_url":"https://ext.cdn.kick.com/chat/badges/29_example.png"}},"message":"success"}
            """.trimIndent()
        ).data

        assertEquals(29, level.level)
        assertEquals(64, level.progress?.let { (it * 100).toInt() })
        assertEquals("https://ext.cdn.kick.com/chat/badges/29_example.png", level.badge?.imageUrl)
        assertNull(RewardAccountLevel(level = 100).progress)
    }

    @Test
    fun streakKeepsZeroBalanceAndDisplaysFutureCellsAndRestoredDays() {
        val streak = json.decodeFromString<RewardAccountResponse<RewardStreak>>(
            """
            {"data":{"current_streak":12,"recharge":{"balance":0,"gap":null},"window":{"start":8,"end":14,
              "cells":[{"status":"claimed","streak_number":8},{"status":"recharged","streak_number":9},
                       {"status":"claimed","streak_number":10},{"status":"claimed","streak_number":11},
                       {"status":"claimed","streak_number":12}],"previous_cells":[]}}}
            """.trimIndent()
        ).data

        val days = requireNotNull(streak.window).days
        assertEquals(12, streak.currentStreak)
        assertEquals(0, streak.recharge?.balance)
        assertEquals((8..14).toList(), days.map { it.streakNumber })
        assertEquals(listOf("claimed", "recharged", "claimed", "claimed", "claimed", null, null), days.map { it.status })
    }
}
