/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.drops

import com.gallbladderz.openkick.core.network.dto.DropCampaign
import com.gallbladderz.openkick.core.network.dto.DropClaim
import com.gallbladderz.openkick.core.network.dto.DropReward
import com.gallbladderz.openkick.core.network.dto.InventoryReward
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal enum class DropsTab {
    CAMPAIGNS, COMING_SOON, CLAIMED, EXPIRED, REWARDS
}

internal data class DropsState(
    val generation: Long? = null,
    val catalog: List<DropCampaign>? = null,
    val progress: List<DropCampaign>? = null,
    val inventory: List<InventoryReward>? = null,
    val refreshingCatalog: Boolean = false,
    val refreshingInventory: Boolean = false,
    val catalogFailed: Boolean = false,
    val progressFailed: Boolean = false,
    val inventoryFailed: Boolean = false,
    val claiming: DropClaim? = null,
    val claimFailed: Boolean = false
) {
    fun campaigns(tab: DropsTab): List<CampaignCard> {
        val tracked = progress.orEmpty().associateBy(DropCampaign::id)
        return (catalog.orEmpty() + progress.orEmpty())
            .distinctBy(DropCampaign::id)
            .map { campaign -> CampaignCard(campaign, tracked[campaign.id], progress != null) }
            .filter { card ->
                when (tab) {
                    DropsTab.CAMPAIGNS -> card.status == "active" && !card.allClaimed
                    DropsTab.COMING_SOON -> card.status == "upcoming"
                    DropsTab.CLAIMED -> card.allClaimed
                    DropsTab.EXPIRED -> card.status == "expired" && !card.allClaimed
                    DropsTab.REWARDS -> false
                }
            }
            .sortedBy {
                if (tab == DropsTab.COMING_SOON) it.campaign.startsAt else it.campaign.endsAt
            }
            .let { if (tab == DropsTab.EXPIRED || tab == DropsTab.CLAIMED) it.reversed() else it }
    }
}

internal data class CampaignCard(
    val campaign: DropCampaign,
    val personal: DropCampaign?,
    val progressLoaded: Boolean
) {
    val status get() = campaign.status
    val allClaimed get() = rewards.let { it.isNotEmpty() && it.all(DropReward::claimed) }
    val rewards: List<DropReward> = mergeRewards()

    private fun mergeRewards(): List<DropReward> {
        val tracked = personal?.rewards.orEmpty().associateBy(DropReward::id)
        return (campaign.rewards.orEmpty() + tracked.values)
            .distinctBy(DropReward::id)
            .map { reward ->
                val userReward = tracked[reward.id]
                reward.copy(
                    imageUrl = userReward?.imageUrl ?: reward.imageUrl,
                    requiredMinutes = userReward?.requiredMinutes ?: reward.requiredMinutes,
                    claimed = userReward?.claimed == true
                )
            }
            .sortedBy { it.requiredMinutes ?: Int.MAX_VALUE }
    }

    fun watchedMinutes(reward: DropReward): Int? = when {
        reward.claimed -> reward.requiredMinutes
        !progressLoaded || personal?.progressMinutes == null && personal != null -> null
        else -> personal?.progressMinutes?.coerceAtLeast(0) ?: 0
    }

    fun canClaim(reward: DropReward): Boolean {
        if (personal?.rewards.orEmpty().none { it.id == reward.id }) return false
        val required = reward.requiredMinutes ?: return false
        val watched = watchedMinutes(reward) ?: return false
        return (status == "active" || status == "expired") && !reward.claimed && watched >= required &&
            (campaign.connectUrl.isNullOrBlank() || personal?.connected == true)
    }
}

internal fun String?.dropArtworkUrl(): String? {
    val path = this?.takeIf(String::isNotBlank) ?: return null
    val url = if (path.startsWith("drops/")) "https://ext.kick.com/$path" else path
    return url.toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.host in setOf("ext.kick.com", "ext.cdn.kick.com", "files.kick.com", "static.kick.com", "content.kick.com")
    }?.toString()
}
