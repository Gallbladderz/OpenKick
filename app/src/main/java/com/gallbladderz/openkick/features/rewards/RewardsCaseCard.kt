/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.rewards

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.gallbladderz.openkick.R
import java.time.Instant
import java.util.Date

private enum class CaseState { WATCHING, READY, OPENING, OPENED, EXPIRED, UNAVAILABLE }

@Composable
internal fun RewardsCaseCard(
    challenge: RewardChallenge,
    now: Instant,
    opening: Boolean,
    canOpen: Boolean,
    onOpen: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val state = when {
        opening -> CaseState.OPENING
        challenge.status == RewardStatus.CLAIMED -> CaseState.OPENED
        challenge.isExpired(now) -> CaseState.EXPIRED
        challenge.status == RewardStatus.CLAIMABLE -> CaseState.READY
        challenge.status == RewardStatus.IN_PROGRESS -> CaseState.WATCHING
        else -> CaseState.UNAVAILABLE
    }
    val progress = challenge.progress
    val animatedProgress = animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = tween(450),
        label = "Watch progress"
    )

    RewardsPanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (!challenge.dailyReward && challenge.name != null) {
                        Text(
                            stringResource(R.string.rewards_event_challenge).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (challenge.dailyReward) stringResource(R.string.rewards_daily)
                            else challenge.name ?: stringResource(R.string.rewards_event_challenge),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface
                    )
                }
                CaseStatusPill(state, challenge.remainingMinutes)
            }

            CaseArtwork(challenge, floating = state == CaseState.READY)

            AnimatedContent(
                targetState = state,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(100)) },
                label = "Reward case state"
            ) { displayedState ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (displayedState) {
                        CaseState.READY -> {
                            progress?.let { CaseProgressBar(it, animatedProgress.value) }
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpen()
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                enabled = canOpen,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                )
                            ) { Text(stringResource(R.string.rewards_open)) }
                        }
                        CaseState.WATCHING -> {
                            progress?.let { CaseProgressBar(it, animatedProgress.value) }
                            when (challenge.remainingMinutes) {
                                null -> CaseNote(R.string.rewards_progress_unavailable)
                                0 -> CaseNote(R.string.rewards_waiting_for_kick)
                                else -> Unit
                            }
                        }
                        CaseState.OPENING -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = colors.primary,
                                    trackColor = colors.surfaceContainerHighest,
                                    strokeWidth = 2.dp
                                )
                                CaseNote(R.string.rewards_opening)
                            }
                        }
                        CaseState.OPENED -> challenge.winner?.let { RewardWinnerDetails(it) }
                            ?: CaseNote(R.string.rewards_winner_pending)
                        CaseState.EXPIRED -> CaseNote(R.string.rewards_window_ended)
                        CaseState.UNAVAILABLE -> CaseNote(R.string.rewards_progress_unavailable)
                    }
                }
            }

            val resetsAt = challenge.resetsAt
            val endsAt = listOfNotNull(challenge.window.endsAt, challenge.eventEndsAt).minOrNull()
            val timeLabel = when {
                resetsAt != null && resetsAt > now -> stringResource(R.string.rewards_resets_at, localDateTime(resetsAt))
                endsAt != null && endsAt > now -> stringResource(R.string.rewards_ends_at, localDateTime(endsAt))
                else -> null
            }
            if (timeLabel != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(14.dp),
                        tint = colors.onSurfaceVariant)
                    Text(timeLabel, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CaseStatusPill(state: CaseState, remainingMinutes: Int?) {
    val colors = MaterialTheme.colorScheme
    val modifier = Modifier.widthIn(max = 120.dp)
    when (state) {
        CaseState.READY -> RewardsPill(stringResource(R.string.rewards_status_ready), colors.primaryContainer,
            colors.onPrimaryContainer, modifier)
        CaseState.OPENED -> RewardsPill(stringResource(R.string.rewards_status_opened), colors.surfaceContainerHighest,
            colors.onSurfaceVariant, modifier, icon = Icons.Default.Check)
        CaseState.WATCHING -> {
            val remaining = remainingMinutes?.takeIf { it > 0 }
            RewardsPill(
                label = if (remaining == null) stringResource(R.string.rewards_status_watching)
                    else stringResource(R.string.rewards_status_remaining, remaining),
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                modifier = modifier,
                description = remaining?.let { pluralStringResource(R.plurals.rewards_remaining, it, it) }
            )
        }
        CaseState.EXPIRED -> RewardsPill(stringResource(R.string.rewards_status_ended), colors.surfaceContainerHighest,
            colors.onSurfaceVariant, modifier)
        CaseState.OPENING, CaseState.UNAVAILABLE -> Unit
    }
}

@Composable
private fun CaseArtwork(challenge: RewardChallenge, floating: Boolean) {
    val colors = MaterialTheme.colorScheme
    val glow = if (challenge.dailyReward) colors.primary.copy(alpha = 0.22f) else colors.tertiary.copy(alpha = 0.25f)
    val chest = if (challenge.idleArtworkUrl == "https://static.kick.com/rewards/gta-vi-2611/idle") {
        R.drawable.rewards_chest_sunset
    } else {
        R.drawable.rewards_chest_daily
    }
    val offset = if (floating) {
        rememberInfiniteTransition(label = "Reward case float").animateFloat(
            initialValue = -3f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(tween(1_650), repeatMode = RepeatMode.Reverse),
            label = "Vertical lift"
        )
    } else null

    Box(
        modifier = Modifier.fillMaxWidth().height(144.dp).drawWithCache {
            val radius = size.height / 2
            val brush = Brush.radialGradient(
                listOf(glow, Color.Transparent),
                center = Offset(size.width / 2, size.height / 2),
                radius = radius
            )
            onDrawBehind {
                scale(scaleX = 2.15f, scaleY = 1f) { drawCircle(brush, radius = radius) }
            }
        },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painterResource(chest),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp).graphicsLayer {
                translationY = (offset?.value ?: 0f).dp.toPx()
            }
        )
    }
}

@Composable
private fun CaseProgressBar(progress: Float, animatedProgress: Float) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().height(8.dp).progressSemantics(progress)
            .clip(CircleShape).background(colors.surfaceContainerHighest)
    ) {
        if (colors.surfaceContainerHighest == colors.surfaceContainer) {
            Box(Modifier.matchParentSize().border(1.dp, colors.outlineVariant.copy(alpha = 0.4f), CircleShape))
        }
        Box(Modifier.fillMaxWidth(animatedProgress).fillMaxHeight().background(colors.primary, CircleShape))
    }
}

@Composable
private fun CaseNote(resource: Int) {
    Text(stringResource(resource), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun RewardWinnerDetails(winner: RewardWinner) {
    val colors = MaterialTheme.colorScheme
    val minutes = winner.watchTime?.minutes
    val level = winner.watchTime?.level
    val name = when {
        minutes != null && level != null -> stringResource(R.string.rewards_winner_watch_time_level, minutes, level)
        minutes != null -> stringResource(R.string.rewards_winner_watch_time, minutes)
        else -> winner.displayName ?: stringResource(R.string.rewards_winner_item)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.size(48.dp).background(colors.surfaceContainerHighest, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                val image = winner.imageUrl
                if (image == null) {
                    RewardArtworkPlaceholder()
                } else {
                    SubcomposeAsyncImage(
                        model = image,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        contentScale = ContentScale.Fit,
                        loading = { RewardArtworkPlaceholder() },
                        error = { RewardArtworkPlaceholder() }
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.rewards_last_winner), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall)
                Text(name, color = colors.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            if (minutes == null) {
                winner.rarity?.takeIf { it.isNotBlank() }?.let { rarity ->
                    val (container, foreground) = when (rarity.lowercase()) {
                        "rare" -> colors.primaryContainer to colors.onPrimaryContainer
                        "epic", "legendary", "mythic" -> colors.tertiaryContainer to colors.onTertiaryContainer
                        else -> colors.secondaryContainer to colors.onSecondaryContainer
                    }
                    RewardsPill(rarity, container, foreground, Modifier.widthIn(max = 96.dp))
                }
            }
        }
    }
}

@Composable
private fun RewardArtworkPlaceholder() {
    Icon(Icons.Default.CardGiftcard, contentDescription = null, modifier = Modifier.size(24.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun localDateTime(instant: Instant): String {
    val context = LocalContext.current
    return remember(context, instant) {
        val date = Date.from(instant)
        context.getString(
            R.string.rewards_local_datetime,
            DateFormat.getMediumDateFormat(context).format(date),
            DateFormat.getTimeFormat(context).format(date)
        )
    }
}
