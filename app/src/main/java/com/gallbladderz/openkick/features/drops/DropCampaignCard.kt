/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.drops

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.network.dto.DropCampaign
import com.gallbladderz.openkick.core.network.dto.DropClaim
import com.gallbladderz.openkick.core.network.dto.DropReward
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
internal fun DropCampaignCard(
    card: CampaignCard,
    canSubmitClaim: Boolean,
    claiming: DropClaim?,
    onClaim: (DropClaim) -> Unit,
    onCategoryClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val campaign = card.campaign
    val category = campaign.category
    val categorySlug = category?.slug?.takeIf(String::isNotBlank)
    val connect = campaign.connectUrl?.toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.username.isEmpty() && it.password.isEmpty()
    }?.toString()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var showDetails by rememberSaveable(campaign.id) { mutableStateOf(false) }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                DropArtwork(category?.imageUrl, Modifier.size(width = 52.dp, height = 68.dp), ContentScale.Crop)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    category?.name?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    }
                    Text(campaign.name.trim(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    campaign.organization?.name?.takeIf(String::isNotBlank)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            CampaignDates(campaign.startsAt, campaign.endsAt)
            if (card.rewards.isNotEmpty()) {
                Text(stringResource(R.string.drops_campaign_rewards), style = MaterialTheme.typography.labelLarge)
                card.rewards.forEach { reward ->
                    val claim = DropClaim(campaign.id, reward.id)
                    CampaignReward(
                        card = card,
                        reward = reward,
                        canSubmitClaim = canSubmitClaim,
                        claiming = claiming == claim,
                        onClaim = { onClaim(claim) }
                    )
                }
            }
            if (card.status == "active" && !card.allClaimed) {
                if (categorySlug != null) {
                    Button(onClick = { onCategoryClick(categorySlug) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.drops_participate))
                    }
                }
                campaign.channels.orEmpty().distinctBy { it.slug }.forEach { channel ->
                    TextButton(onClick = { onChannelClick(channel.slug) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.drops_participating_channel, channel.user?.username ?: channel.slug))
                    }
                }
            }
            if (connect != null && card.personal?.connected != true && !card.allClaimed &&
                (card.status != "expired" || card.personal != null)
            ) {
                OutlinedButton(onClick = { context.openDropsLink(connect) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.drops_connect))
                }
            }
            TextButton(onClick = { showDetails = true }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.drops_more_details))
                }
            }
        }
    }
    if (showDetails) {
        CampaignDetailsDialog(campaign, onClose = { showDetails = false })
    }
}

@Composable
private fun CampaignDetailsDialog(campaign: DropCampaign, onClose: () -> Unit) {
    val channels = campaign.channels.orEmpty().distinctBy { it.slug }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(campaign.name.trim()) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.drops_details_channels), style = MaterialTheme.typography.titleSmall)
                if (channels.isEmpty()) {
                    Text(stringResource(R.string.drops_details_category_wide))
                } else {
                    Text(channels.joinToString { it.user?.username ?: it.slug })
                }
                Text(
                    stringResource(R.string.drops_details_how_to_earn),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(stringResource(R.string.drops_details_progress))
                if (!campaign.connectUrl.isNullOrBlank()) {
                    Text(stringResource(R.string.drops_details_connect))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.drops_details_close)) }
        }
    )
}

@Composable
private fun CampaignDates(start: String?, end: String?) {
    val locale = LocalConfiguration.current.locales[0]
    val dates = remember(start, end, locale) {
        val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale).withZone(ZoneId.systemDefault())
        listOf(start, end).map { stamp -> stamp?.let { runCatching { formatter.format(Instant.parse(it)) }.getOrNull() } }
    }
    val startsAt = dates[0]
    val endsAt = dates[1]
    val label = when {
        startsAt != null && endsAt != null -> stringResource(R.string.drops_dates, startsAt, endsAt)
        endsAt != null -> stringResource(R.string.drops_ends_at, endsAt)
        startsAt != null -> stringResource(R.string.drops_starts_at, startsAt)
        else -> return
    }
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun CampaignReward(
    card: CampaignCard,
    reward: DropReward,
    canSubmitClaim: Boolean,
    claiming: Boolean,
    onClaim: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val required = reward.requiredMinutes
    val watched = card.watchedMinutes(reward)
    val remaining = if (required != null && watched != null) (required - watched).coerceAtLeast(0) else null
    val subtitle = when {
        reward.claimed -> stringResource(R.string.drops_claimed_reward)
        required == null -> null
        remaining == 0 -> stringResource(R.string.drops_watch_complete)
        remaining != null && card.status == "active" -> stringResource(R.string.drops_watch_remaining, watchTime(remaining))
        else -> stringResource(R.string.drops_watch_required, watchTime(required))
    }
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainerHigh).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DropArtwork(reward.imageUrl, Modifier.size(44.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(reward.name, style = MaterialTheme.typography.titleSmall)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
            }
            if (reward.claimed) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
            }
        }
        if (!reward.claimed && card.status == "active" && watched != null && required != null && required > 0) {
            LinearProgressIndicator(
                progress = { (watched.toFloat() / required).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                trackColor = colors.surfaceContainerHighest
            )
        }
        if (card.canClaim(reward)) {
            Button(onClick = onClaim, enabled = canSubmitClaim, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (claiming) R.string.drops_claiming else R.string.drops_claim))
            }
        }
    }
}

@Composable
private fun watchTime(minutes: Int): String = when {
    minutes < 60 -> stringResource(R.string.drops_minutes, minutes)
    minutes % 60 == 0 -> stringResource(R.string.drops_hours, minutes / 60)
    else -> stringResource(R.string.drops_hours_minutes, minutes / 60, minutes % 60)
}

@Composable
internal fun DropArtwork(url: String?, modifier: Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val artwork = remember(url) { url.dropArtworkUrl() }
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(colors.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (artwork == null) {
            Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = colors.onSurfaceVariant)
        } else {
            AsyncImage(model = artwork, contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = contentScale)
        }
    }
}
