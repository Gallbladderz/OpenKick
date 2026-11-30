/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.drops

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.network.dto.InventoryReward

private enum class InventoryFilter(val label: Int, vararg val types: String) {
    ALL(R.string.drops_all),
    BADGES(R.string.drops_badges, "badge"),
    EMOTES(R.string.drops_emotes, "emote"),
    KICKS(R.string.drops_kicks, "kicks"),
    CODES(R.string.drops_codes, "redeemable_code", "code"),
    RECHARGES(R.string.drops_recharges, "streak_recharge", "streak_recharges");

    companion object {
        fun forType(type: String?) = entries.firstOrNull { type in it.types }
    }
}

@Composable
internal fun DropsInventory(state: DropsState, onRefresh: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf(InventoryFilter.ALL) }
    val rewards = state.inventory.orEmpty().filter {
        filter == InventoryFilter.ALL || InventoryFilter.forType(it.type) == filter
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!state.inventory.isNullOrEmpty()) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(InventoryFilter.entries) { candidate ->
                        FilterChip(
                            selected = filter == candidate,
                            onClick = { filter = candidate },
                            label = { Text(stringResource(candidate.label)) }
                        )
                    }
                }
            }
        }
        if (state.inventoryFailed) item { DropsMessage(R.string.drops_load_error, R.string.retry, onRefresh) }
        if (rewards.isEmpty() && !state.inventoryFailed) {
            item {
                DropsMessage(if (state.inventory == null) R.string.loading else R.string.drops_no_rewards)
            }
        }
        items(rewards, key = { it.id }) { reward -> InventoryRewardRow(reward) }
    }
}

@Composable
private fun InventoryRewardRow(reward: InventoryReward) {
    val colors = MaterialTheme.colorScheme
    val type = InventoryFilter.forType(reward.type)
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DropArtwork(reward.thumbnailUrl, Modifier.size(56.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(reward.label, style = MaterialTheme.typography.titleSmall)
                reward.source?.takeIf(String::isNotBlank)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (type != null) {
                    Text(stringResource(type.label), style = MaterialTheme.typography.labelSmall, color = colors.primary)
                }
            }
        }
    }
}
