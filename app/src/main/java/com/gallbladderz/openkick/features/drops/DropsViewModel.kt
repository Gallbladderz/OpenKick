/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.drops

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gallbladderz.openkick.core.auth.AppMode
import com.gallbladderz.openkick.core.auth.SessionManager
import com.gallbladderz.openkick.core.network.KickSessionGeneration
import com.gallbladderz.openkick.core.network.api.DropsApi
import com.gallbladderz.openkick.core.network.dto.DropCampaign
import com.gallbladderz.openkick.core.network.dto.DropClaim
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal class DropsViewModel(
    private val api: DropsApi,
    private val session: SessionManager
) : ViewModel() {
    private val _state = MutableStateFlow(DropsState(generation = currentGeneration()))
    val state = _state.asStateFlow()
    private var catalogRequest: Job? = null
    private var inventoryRequest: Job? = null
    private var claimRequest: Job? = null

    init {
        viewModelScope.launch {
            combine(session.mode, session.sessionGeneration) { mode, generation ->
                generation.takeIf { mode == AppMode.AUTHENTICATED }
            }.collect { generation ->
                if (generation == currentGeneration()) switchSession(generation)
            }
        }
    }

    fun refresh(tab: DropsTab, generation: Long?) {
        if (generation != currentGeneration()) return
        switchSession(generation)
        if (tab == DropsTab.REWARDS) {
            if (generation != null) refreshInventory(generation)
        } else if (tab != DropsTab.CLAIMED || generation != null) {
            refreshCampaigns(generation)
        }
    }

    private fun refreshCampaigns(generation: Long?) {
        if (_state.value.refreshingCatalog || _state.value.claiming != null) return
        update(generation) {
            it.copy(refreshingCatalog = true, catalogFailed = false, progressFailed = false)
        }
        catalogRequest = viewModelScope.launch {
            try {
                coroutineScope {
                    if (generation != null) launch { refreshProgress(generation) }
                    val catalog = request { api.campaigns().data }
                    update(generation) {
                        it.copy(catalog = catalog ?: it.catalog, catalogFailed = catalog == null)
                    }
                }
            } finally {
                update(generation) { it.copy(refreshingCatalog = false) }
            }
        }
    }

    private suspend fun refreshProgress(generation: Long) {
        val progress = request { api.progress(KickSessionGeneration(generation)).data }
        update(generation) { it.copy(progress = progress ?: it.progress, progressFailed = progress == null) }
    }

    private fun refreshInventory(generation: Long) {
        if (_state.value.refreshingInventory) return
        update(generation) { it.copy(refreshingInventory = true, inventoryFailed = false) }
        inventoryRequest = viewModelScope.launch {
            try {
                val inventory = request { api.inventory(KickSessionGeneration(generation)).data.rewards.orEmpty() }
                update(generation) {
                    it.copy(inventory = inventory ?: it.inventory, inventoryFailed = inventory == null)
                }
            } finally {
                update(generation) { it.copy(refreshingInventory = false) }
            }
        }
    }

    fun claim(generation: Long?, claim: DropClaim) {
        if (generation == null || generation != currentGeneration()) return
        val state = _state.value
        if (state.generation != generation || state.claiming != null || state.refreshingCatalog) return
        val personal = state.progress.orEmpty().firstOrNull { it.id == claim.campaignId } ?: return
        val campaign = state.catalog.orEmpty().firstOrNull { it.id == claim.campaignId } ?: personal
        val card = CampaignCard(campaign, personal, progressLoaded = true)
        val reward = card.rewards.firstOrNull { it.id == claim.rewardId } ?: return
        if (!card.canClaim(reward)) return

        update(generation) { it.copy(claiming = claim, claimFailed = false) }
        claimRequest = viewModelScope.launch {
            try {
                val successful = request {
                    val response = api.claim(KickSessionGeneration(generation), claim)
                    response.body()?.close()
                    response.errorBody()?.close()
                    response.isSuccessful
                } == true
                if (!successful) {
                    update(generation) { it.copy(claimFailed = true) }
                    refreshProgress(generation)
                } else {
                    update(generation) {
                        it.copy(progress = it.progress?.markClaimed(claim))
                    }
                    refreshInventory(generation)
                }
            } finally {
                update(generation) { it.copy(claiming = null) }
            }
        }
    }

    private fun currentGeneration(): Long? =
        session.sessionGeneration.value.takeIf { session.mode.value == AppMode.AUTHENTICATED }

    private fun switchSession(generation: Long?) {
        if (_state.value.generation == generation) return
        _state.value = DropsState(generation = generation)
        catalogRequest?.cancel()
        inventoryRequest?.cancel()
        claimRequest?.cancel()
    }

    private inline fun update(generation: Long?, transform: (DropsState) -> DropsState) {
        val state = _state.value
        if (state.generation == generation && currentGeneration() == generation) _state.value = transform(state)
    }

    private suspend fun <T> request(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

private fun List<DropCampaign>.markClaimed(claim: DropClaim) = map { campaign ->
    if (campaign.id != claim.campaignId) campaign else campaign.copy(
        rewards = campaign.rewards?.map { if (it.id == claim.rewardId) it.copy(claimed = true) else it }
    )
}
