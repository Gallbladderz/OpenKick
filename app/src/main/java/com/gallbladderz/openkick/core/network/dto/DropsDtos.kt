/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class DropResponse<T>(val data: T)

@Serializable
internal data class DropCampaign(
    val id: String,
    val name: String,
    val status: String,
    val category: DropCategory? = null,
    val organization: DropOrganization? = null,
    val channels: List<DropChannel>? = null,
    val rewards: List<DropReward>? = null,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("connect_url") val connectUrl: String? = null,
    @SerialName("user_app_connected") val connected: Boolean? = null,
    @SerialName("progress_units") val progressMinutes: Int? = null
)

@Serializable
internal data class DropCategory(
    val name: String,
    val slug: String,
    @SerialName("image_url") val imageUrl: String? = null
)

@Serializable
internal data class DropOrganization(val name: String)

@Serializable
internal data class DropChannel(val slug: String, val user: DropChannelUser? = null)

@Serializable
internal data class DropChannelUser(val username: String)

@Serializable
internal data class DropReward(
    val id: String,
    val name: String,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("required_units") val requiredMinutes: Int? = null,
    val claimed: Boolean = false
)

@Serializable
internal data class DropClaim(
    @SerialName("campaign_id") val campaignId: String,
    @SerialName("reward_id") val rewardId: String
)

@Serializable
internal data class RewardInventory(val rewards: List<InventoryReward>? = null)

@Serializable
internal data class InventoryReward(
    val id: String,
    @SerialName("display_label") val label: String,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("source_label") val source: String? = null,
    val type: String? = null,
    val rarity: String? = null
)
