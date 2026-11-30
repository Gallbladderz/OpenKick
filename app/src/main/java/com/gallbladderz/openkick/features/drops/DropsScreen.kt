/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.drops

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.auth.AppMode
import com.gallbladderz.openkick.core.auth.OAuthManager
import com.gallbladderz.openkick.core.auth.SessionManager
import com.gallbladderz.openkick.core.network.dto.DropClaim
import com.gallbladderz.openkick.core.ui.components.KickPullToRefreshBox
import com.gallbladderz.openkick.core.ui.components.KickSignInPrompt
import com.gallbladderz.openkick.core.ui.components.OpenKickTopBarScaffold
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

private val DropsTab.title: Int
    get() = when (this) {
        DropsTab.CAMPAIGNS -> R.string.drops_campaigns
        DropsTab.COMING_SOON -> R.string.drops_coming_soon
        DropsTab.CLAIMED -> R.string.drops_claimed
        DropsTab.EXPIRED -> R.string.drops_expired
        DropsTab.REWARDS -> R.string.drops_inventory
    }

@Composable
internal fun DropsScreen(
    onBack: () -> Unit,
    onCategoryClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    viewModel: DropsViewModel = koinViewModel(),
    session: SessionManager = koinInject(),
    oauth: OAuthManager = koinInject()
) {
    val mode by session.mode.collectAsStateWithLifecycle()
    val sessionGeneration by session.sessionGeneration.collectAsStateWithLifecycle()
    val generation = sessionGeneration.takeIf { mode == AppMode.AUTHENTICATED }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val visibleState = state.takeIf { it.generation == generation } ?: DropsState(generation = generation)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(DropsTab.CAMPAIGNS) }

    LaunchedEffect(lifecycle, tab, generation) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refresh(tab, generation)
            if (generation != null && tab == DropsTab.CAMPAIGNS) {
                while (true) {
                    delay(120_000)
                    viewModel.refresh(tab, generation)
                }
            }
        }
    }

    KickSignInPrompt(onContinue = {
        runCatching { oauth.beginLogin() }.onFailure {
            Toast.makeText(context, R.string.auth_error, Toast.LENGTH_SHORT).show()
        }
    }) { onSignIn ->
        DropsContent(
            tab = tab,
            onSelectTab = { tab = it },
            state = visibleState,
            onBack = onBack,
            onSignIn = onSignIn,
            onRefresh = { viewModel.refresh(tab, generation) },
            onClaim = { viewModel.claim(generation, it) },
            onCategoryClick = onCategoryClick,
            onChannelClick = onChannelClick
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DropsContent(
    tab: DropsTab,
    onSelectTab: (DropsTab) -> Unit,
    state: DropsState,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onRefresh: () -> Unit,
    onClaim: (DropClaim) -> Unit,
    onCategoryClick: (String) -> Unit,
    onChannelClick: (String) -> Unit
) {
    val signedIn = state.generation != null
    val needsSignIn = !signedIn && (tab == DropsTab.CLAIMED || tab == DropsTab.REWARDS)
    val inventory = tab == DropsTab.REWARDS
    val refreshing = if (inventory) state.refreshingInventory else state.refreshingCatalog
    OpenKickTopBarScaffold(
        title = stringResource(R.string.drops_title),
        onBack = onBack,
        actions = {
            if (!needsSignIn) {
                IconButton(onClick = onRefresh, enabled = !refreshing && (inventory || state.claiming == null)) {
                    Icon(Icons.Default.Refresh, stringResource(R.string.drops_refresh))
                }
            }
        }
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).navigationBarsPadding()
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = tab.ordinal,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                DropsTab.entries.forEach { candidate ->
                    Tab(
                        selected = tab == candidate,
                        onClick = { onSelectTab(candidate) },
                        text = { Text(stringResource(candidate.title), maxLines = 1) }
                    )
                }
            }

            key(tab, state.generation) {
                if (needsSignIn) {
                    DropsMessage(R.string.drops_sign_in, R.string.sign_in, onSignIn)
                } else {
                    KickPullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (inventory) {
                            DropsInventory(state, onRefresh)
                        } else {
                            CampaignList(tab, state, onRefresh, onClaim, onCategoryClick, onChannelClick)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CampaignList(
    tab: DropsTab,
    state: DropsState,
    onRefresh: () -> Unit,
    onClaim: (DropClaim) -> Unit,
    onCategoryClick: (String) -> Unit,
    onChannelClick: (String) -> Unit
) {
    val campaigns = remember(tab, state.catalog, state.progress) { state.campaigns(tab) }
    val categories = remember(campaigns) {
        campaigns.mapNotNull { it.campaign.category }.distinctBy { it.slug }.sortedBy { it.name }
    }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var onlyTracked by rememberSaveable { mutableStateOf(false) }
    val selectedSlug = selectedCategory?.takeIf { slug -> categories.any { it.slug == slug } }
    val visible = campaigns.filter { card ->
        (selectedSlug == null || card.campaign.category?.slug == selectedSlug) &&
            (!onlyTracked || card.personal != null)
    }
    val loading = if (tab == DropsTab.CLAIMED) state.progress == null else state.catalog == null
    val failed = if (tab == DropsTab.CLAIMED) state.progressFailed else state.catalogFailed
    val showFilters = tab == DropsTab.CAMPAIGNS && campaigns.isNotEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showFilters) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.progress != null) {
                        item {
                            FilterChip(
                                selected = onlyTracked,
                                onClick = { onlyTracked = !onlyTracked },
                                label = { Text(stringResource(R.string.drops_your_progress)) }
                            )
                        }
                    }
                    if (categories.size > 1) {
                        item {
                            FilterChip(
                                selected = selectedSlug == null,
                                onClick = { selectedCategory = null },
                                label = { Text(stringResource(R.string.drops_all)) }
                            )
                        }
                        items(categories, key = { it.slug }) { category ->
                            FilterChip(
                                selected = selectedSlug == category.slug,
                                onClick = { selectedCategory = category.slug },
                                label = { Text(category.name) }
                            )
                        }
                    }
                }
            }
        }
        if (failed) item { DropsMessage(R.string.drops_load_error, R.string.retry, onRefresh) }
        if (tab != DropsTab.CLAIMED && state.progressFailed) {
            item { DropsMessage(R.string.drops_progress_error, R.string.retry, onRefresh) }
        }
        if (state.claimFailed) item { DropsMessage(R.string.drops_claim_error) }
        if (visible.isEmpty() && !failed) {
            item {
                DropsMessage(
                    when {
                        loading -> R.string.loading
                        tab == DropsTab.CLAIMED -> R.string.drops_no_claimed
                        tab == DropsTab.COMING_SOON -> R.string.drops_no_upcoming
                        tab == DropsTab.EXPIRED -> R.string.drops_no_expired
                        onlyTracked -> R.string.drops_no_progress
                        else -> R.string.drops_no_active
                    }
                )
            }
        }
        items(visible, key = { it.campaign.id }) { card ->
            DropCampaignCard(
                card = card,
                canSubmitClaim = !state.refreshingCatalog && state.claiming == null,
                claiming = state.claiming,
                onClaim = onClaim,
                onCategoryClick = onCategoryClick,
                onChannelClick = onChannelClick,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
internal fun DropsMessage(@StringRes message: Int, @StringRes action: Int? = null, onAction: () -> Unit = {}) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            stringResource(message),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        when (action) {
            R.string.sign_in -> Button(onClick = onAction) { Text(stringResource(action)) }
            null -> Unit
            else -> TextButton(onClick = onAction) { Text(stringResource(action)) }
        }
    }
}

internal fun Context.openDropsLink(url: String) {
    try {
        CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(url))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.drops_browser_unavailable, Toast.LENGTH_SHORT).show()
    }
}
