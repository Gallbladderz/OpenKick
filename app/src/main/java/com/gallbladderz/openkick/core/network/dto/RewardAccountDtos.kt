/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class RewardAccountResponse<T>(val data: T)

@Serializable
internal data class RewardAccountLevel(
    val level: Int,
    val badge: RewardLevelBadge? = null,
    @SerialName("progress_xp") private val progressXp: Long? = null,
    @SerialName("xp_to_next_level") private val remainingXp: Long? = null
) {
    val progress: Float?
        get() {
            val earned = progressXp ?: return null
            val remaining = remainingXp ?: return null
            val total = earned.toDouble() + remaining.toDouble()
            if (earned < 0 || remaining < 0 || total == 0.0) return null
            return (earned / total).toFloat()
        }
}

@Serializable
internal data class RewardLevelBadge(
    @SerialName("image_url") val imageUrl: String? = null,
    val metadata: RewardLevelMetadata? = null
)

@Serializable
internal data class RewardLevelMetadata(val level: Int? = null)

internal const val RewardStreakWindowSize = 7

@Serializable
internal data class RewardStreak(
    @SerialName("current_streak") val currentStreak: Int,
    val recharge: RewardStreakRecharge? = null,
    val window: RewardStreakWindow? = null
)

@Serializable
internal data class RewardStreakRecharge(val balance: Int? = null)

@Serializable
internal data class RewardStreakWindow(
    val start: Int,
    val end: Int,
    private val cells: List<RewardStreakCell> = emptyList()
) {
    val days: List<RewardStreakCell>
        get() {
            val byDay = cells.associateBy(RewardStreakCell::streakNumber)
            return (start..end).asSequence().take(RewardStreakWindowSize).map { day ->
                byDay[day] ?: RewardStreakCell(day)
            }.toList()
        }
}

@Serializable
internal data class RewardStreakCell(
    @SerialName("streak_number") val streakNumber: Int,
    val status: String? = null
)
