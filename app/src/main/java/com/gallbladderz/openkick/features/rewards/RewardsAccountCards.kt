/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.network.dto.RewardAccountLevel
import com.gallbladderz.openkick.core.network.dto.RewardStreak

@Composable
internal fun RewardsAccountDashboard(level: RewardAccountLevel?, streak: RewardStreak?) {
    val colors = MaterialTheme.colorScheme
    RewardsPanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (level != null) RewardsLevelBadge(level)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (level == null) stringResource(R.string.rewards_level_title)
                            else stringResource(R.string.rewards_level_current, level.level),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface
                    )
                    val progress = level?.progress
                    if (level == null) {
                        Text(stringResource(R.string.rewards_account_unavailable), color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    } else if (progress != null) {
                        Text(
                            stringResource(R.string.rewards_level_progress, (progress * 100).toInt(), level.level.toLong() + 1),
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                val count = streak?.currentStreak?.let { stringResource(R.string.rewards_streak_count, it) }
                val balance = streak?.recharge?.balance
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RewardsPill(
                        label = count ?: "—",
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                        icon = Icons.Default.LocalFireDepartment,
                        description = if (count == null) stringResource(R.string.rewards_streak_unavailable)
                            else stringResource(R.string.rewards_streak_summary, count)
                    )
                    RewardsPill(
                        label = balance?.toString() ?: "—",
                        containerColor = colors.surfaceContainerHigh,
                        contentColor = colors.onSurfaceVariant,
                        icon = Icons.Default.Restore,
                        description = if (balance == null) stringResource(R.string.rewards_recharges_unknown)
                            else stringResource(R.string.rewards_recharges, balance)
                    )
                }
            }

            val days = streak?.window?.days.orEmpty()
            if (days.isNotEmpty()) {
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    days.forEach { day ->
                        val (color, label) = when (day.status) {
                            "claimed" -> colors.primary to R.string.rewards_streak_day_claimed
                            "recharged" -> colors.tertiary to R.string.rewards_streak_day_recharged
                            else -> colors.surfaceContainerHighest to R.string.rewards_streak_day
                        }
                        val description = stringResource(label, day.streakNumber)
                        Column(
                            modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val outline = if (color == colors.surfaceContainer) {
                                Modifier.border(1.dp, colors.outlineVariant.copy(alpha = 0.4f), CircleShape)
                            } else Modifier
                            Box(Modifier.fillMaxWidth().height(6.dp).background(color, CircleShape).then(outline))
                            Text(day.streakNumber.toString(), style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RewardsLevelBadge(level: RewardAccountLevel) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        level.progress?.let { progress ->
            if (colors.surfaceContainerHighest == colors.surfaceContainer) {
                Box(Modifier.matchParentSize().border(1.dp, colors.outlineVariant.copy(alpha = 0.4f), CircleShape))
            }
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.matchParentSize(),
                color = colors.primary,
                strokeWidth = 3.dp,
                trackColor = colors.surfaceContainerHighest
            )
        }
        val fallback: @Composable () -> Unit = {
            Text(level.level.toString(), style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
        }
        val badge = level.badge?.imageUrl.kickArtworkUrl()
        if (badge == null) {
            fallback()
        } else {
            SubcomposeAsyncImage(
                model = badge,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                contentScale = ContentScale.Fit,
                loading = { fallback() },
                error = { fallback() }
            )
        }
    }
}
