/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.rewards

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.ui.components.OpenKickTopBarScaffold
import com.gallbladderz.openkick.core.auth.AppMode
import com.gallbladderz.openkick.core.auth.OAuthManager
import com.gallbladderz.openkick.core.auth.SessionManager
import com.gallbladderz.openkick.core.ui.components.KickPullToRefreshBox
import com.gallbladderz.openkick.core.ui.components.KickSignInPrompt
import java.time.Instant
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
internal fun RewardsScreen(
    onBack: () -> Unit,
    viewModel: RewardsViewModel = koinViewModel(),
    session: SessionManager = koinInject(),
    oauth: OAuthManager = koinInject()
) {
    val mode by session.mode.collectAsStateWithLifecycle()
    val generation by session.sessionGeneration.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (mode != AppMode.AUTHENTICATED) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val current = state.takeIf { it.generation == generation } ?: RewardsUiState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    var now by remember { mutableStateOf(Instant.now()) }

    LaunchedEffect(lifecycle, generation, current.generation) {
        if (current.generation == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refresh(generation, automatic = true)
            var lastRefresh = Instant.now()
            while (true) {
                now = Instant.now()
                if (now >= lastRefresh.plusSeconds(60)) {
                    viewModel.refresh(generation, automatic = true)
                    lastRefresh = now
                }
                delay(1_000)
            }
        }
    }

    KickSignInPrompt(onContinue = {
        runCatching { oauth.beginLogin() }.onFailure {
            Toast.makeText(context, R.string.auth_error, Toast.LENGTH_SHORT).show()
        }
    }) { requestSignIn ->
        RewardsContent(
            state = current,
            now = now,
            onBack = onBack,
            onRefresh = { viewModel.refresh(generation) },
            onSignIn = requestSignIn,
            onOpen = { viewModel.claim(generation, it) },
            onDismissReward = { viewModel.dismissOpened(generation) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RewardsContent(
    state: RewardsUiState,
    now: Instant,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSignIn: () -> Unit,
    onOpen: (RewardWindow) -> Unit,
    onDismissReward: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    OpenKickTopBarScaffold(
        title = stringResource(R.string.rewards_screen_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = onRefresh, enabled = !state.busy) {
                Icon(Icons.Default.Refresh, stringResource(R.string.rewards_refresh))
            }
        }
    ) { insets ->
        KickPullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { if (!state.busy) onRefresh() },
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).navigationBarsPadding()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.level != null || state.streak != null || state.accountProgressChecked) {
                    item("account") { RewardsAccountDashboard(state.level, state.streak) }
                }

                state.error?.let { error ->
                    item("error") {
                        RewardsPanel {
                            Text(
                                stringResource(error.messageRes()),
                                modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.error
                            )
                            val needsSignIn = error == RewardsError.SESSION || error == RewardsError.UNAVAILABLE
                            TextButton(
                                onClick = if (needsSignIn) onSignIn else onRefresh,
                                modifier = Modifier.padding(start = 6.dp),
                                enabled = needsSignIn || !state.busy
                            ) { Text(stringResource(if (needsSignIn) R.string.sign_in else R.string.retry)) }
                        }
                    }
                }

                val challenges = state.challenges
                if (challenges?.isEmpty() == true) {
                    item("empty") {
                        Text(stringResource(R.string.rewards_empty), color = colors.onSurfaceVariant)
                    }
                }
                items(challenges.orEmpty(), key = { "case:${it.window.id}:${it.window.endsAt}" }) { challenge ->
                    RewardsCaseCard(
                        challenge = challenge,
                        now = now,
                        opening = state.opening == challenge.window,
                        canOpen = !state.busy && state.error == null && challenge.canClaim(now),
                        onOpen = { onOpen(challenge.window) }
                    )
                }
            }
        }
    }

    state.opened?.let { opened ->
        val winner = state.challenges?.firstOrNull { it.window == opened }?.winner
        AlertDialog(
            onDismissRequest = onDismissReward,
            shape = RoundedCornerShape(20.dp),
            containerColor = colors.surfaceContainer,
            icon = { Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = colors.primary) },
            title = { Text(stringResource(R.string.rewards_opened)) },
            text = {
                if (winner == null) Text(stringResource(R.string.rewards_winner_pending))
                else RewardWinnerDetails(winner)
            },
            confirmButton = { TextButton(onClick = onDismissReward) { Text(stringResource(R.string.done_desc)) } }
        )
    }
}

private fun RewardsError.messageRes(): Int = when (this) {
    RewardsError.LOAD -> R.string.rewards_load_error
    RewardsError.CLAIM -> R.string.rewards_claim_error
    RewardsError.SESSION -> R.string.rewards_session_error
    RewardsError.RATE_LIMIT -> R.string.rewards_rate_limit
    RewardsError.UNAVAILABLE -> R.string.rewards_unavailable
}
