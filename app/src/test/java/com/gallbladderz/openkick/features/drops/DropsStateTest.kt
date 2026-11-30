/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.drops

import com.gallbladderz.openkick.core.network.dto.DropCampaign
import com.gallbladderz.openkick.core.network.dto.DropResponse
import com.gallbladderz.openkick.core.network.dto.DropReward
import com.gallbladderz.openkick.core.network.dto.RewardInventory
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DropsStateTest {
    private val first = DropReward("first", "Badge", requiredMinutes = 60)
    private val second = DropReward("second", "Emote", requiredMinutes = 120)
    private val campaign = DropCampaign("campaign", "Game event", "active", rewards = listOf(first, second))

    @Test
    fun partialClaimsDoNotMoveTheCampaignOutOfActive() {
        val personal = campaign.copy(progressMinutes = 75, rewards = listOf(first.copy(claimed = true)))
        val state = DropsState(catalog = listOf(campaign), progress = listOf(personal))

        val card = state.campaigns(DropsTab.CAMPAIGNS).single()
        assertTrue(card.rewards.first().claimed)
        assertEquals(75, card.watchedMinutes(card.rewards[1]))
        assertTrue(state.campaigns(DropsTab.CLAIMED).isEmpty())

        val completed = personal.copy(rewards = listOf(first.copy(claimed = true), second.copy(claimed = true)))
        val completedState = state.copy(progress = listOf(completed))
        assertEquals(campaign.id, completedState.campaigns(DropsTab.CLAIMED).single().campaign.id)
        assertTrue(completedState.campaigns(DropsTab.CAMPAIGNS).isEmpty())
    }

    @Test
    fun claimedAndExpiredHistoryIncludesCampaignsMissingFromThePublicCatalog() {
        val current = campaign.copy(id = "active")
        val upcoming = campaign.copy(id = "upcoming", status = "upcoming")
        val expired = campaign.copy(id = "expired", status = "expired")
        val claimed = campaign.copy(status = "expired", rewards = listOf(first.copy(claimed = true)))
        val state = DropsState(catalog = listOf(current, upcoming), progress = listOf(expired, claimed))

        assertEquals(current.id, state.campaigns(DropsTab.CAMPAIGNS).single().campaign.id)
        assertEquals(upcoming.id, state.campaigns(DropsTab.COMING_SOON).single().campaign.id)
        assertEquals(expired.id, state.campaigns(DropsTab.EXPIRED).single().campaign.id)
        assertEquals(claimed.id, state.campaigns(DropsTab.CLAIMED).single().campaign.id)
    }

    @Test
    fun missingProgressIsDifferentFromNoWatchTimeAndCannotBeClaimed() {
        assertNull(CampaignCard(campaign, null, progressLoaded = false).watchedMinutes(first))
        val unstarted = CampaignCard(campaign, null, progressLoaded = true)
        assertEquals(0, unstarted.watchedMinutes(first))
        assertFalse(unstarted.canClaim(first))

        val needsConnection = campaign.copy(connectUrl = "https://example.com/connect")
        val personal = needsConnection.copy(progressMinutes = 60, connected = false)
        assertFalse(CampaignCard(needsConnection, personal, true).canClaim(first))
        assertTrue(CampaignCard(needsConnection, personal.copy(connected = true), true).canClaim(first))
        assertFalse(CampaignCard(needsConnection, personal.copy(connected = true), true).canClaim(second))
    }

    @Test
    fun decodesKickMinutesAndInventoryEnvelope() {
        val json = Json { ignoreUnknownKeys = true }
        val progress = json.decodeFromString<DropResponse<List<DropCampaign>>>(
            """{"data":[{"id":"c","name":"CS2","status":"active","progress_units":30,
                "rewards":[{"id":"r","name":"Emote","required_units":60,"claimed":false,
                "image_url":"drops/reward-image/item.png"}]}]}"""
        ).data.single()
        val inventory = json.decodeFromString<DropResponse<RewardInventory>>(
            """{"data":{"rewards":[{"id":"i","display_label":"Emote","type":"emote"}]}}"""
        ).data

        assertEquals(30, progress.progressMinutes)
        assertEquals(60, progress.rewards?.single()?.requiredMinutes)
        assertEquals("https://ext.kick.com/drops/reward-image/item.png", progress.rewards?.single()?.imageUrl.dropArtworkUrl())
        assertEquals("Emote", inventory.rewards?.single()?.label)
    }
}
