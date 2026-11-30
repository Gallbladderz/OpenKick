/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick.features.categories


import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.ui.components.OpenKickOverlayIconButton
import com.gallbladderz.openkick.core.ui.components.OpenKickOverlayTopBar
import com.gallbladderz.openkick.core.domain.model.ClipUiModel
import com.gallbladderz.openkick.core.ui.components.StreamFilterBottomSheet
import com.gallbladderz.openkick.features.categories.components.CategoryClipsList
import com.gallbladderz.openkick.features.categories.components.CategoryHeader
import com.gallbladderz.openkick.features.categories.components.CategoryStreamsGrid
import com.gallbladderz.openkick.features.categories.components.CategoryTabs
import kotlin.math.roundToInt
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailsRoute(
    slug: String,
    viewModel: CategoryDetailsViewModel = koinViewModel(),
    onBackClick: () -> Unit,
    onStreamClick: (String) -> Unit = {},
    onProfileClick: (String) -> Unit = {},
    onClipClick: (ClipUiModel) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val langs by viewModel.selectedFilterLanguages.collectAsStateWithLifecycle()

    val followedSlugs by viewModel.followedSlugs.collectAsStateWithLifecycle()
    val isFollowed = followedSlugs.contains(slug.lowercase())
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshFollowedCategories() }
    val context = LocalContext.current
    LaunchedEffect(viewModel, context) {
        viewModel.followErrors.collect { message ->
            Toast.makeText(context, message.asString(context), Toast.LENGTH_SHORT).show()
        }
    }

    var showFilterSheet by remember { mutableStateOf(false) }

    CategoryDetailsScreen(
        slug = slug,
        state = state,
        isFollowed = isFollowed,
        onToggleFollow = { viewModel.toggleCategoryFollow(slug, isFollowed) },
        onLoadCategory = { viewModel.loadCategory(it) },
        onLoadMoreStreams = { viewModel.loadMoreStreams() },
        onLoadMoreClips = { viewModel.loadMoreClips() },
        onBackClick = onBackClick,
        onStreamClick = onStreamClick,
        onProfileClick = onProfileClick,
        onClipClick = onClipClick,
        onFilterClick = { showFilterSheet = true }
    )

    if (showFilterSheet) {
        StreamFilterBottomSheet(
            currentSort = sort,
            currentLanguages = langs,
            onDismissRequest = { showFilterSheet = false },
            onApply = { newSort, newLangs ->
                viewModel.updateFiltersAndRefresh(newSort, newLangs)
                showFilterSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailsScreen(
    slug: String,
    state: CategoryDetailsUiState,
    isFollowed: Boolean,
    onToggleFollow: () -> Unit,
    onLoadCategory: (String) -> Unit,
    onLoadMoreStreams: () -> Unit,
    onLoadMoreClips: () -> Unit,
    onBackClick: () -> Unit,
    onStreamClick: (String) -> Unit = {},
    onProfileClick: (String) -> Unit = {},
    onClipClick: (ClipUiModel) -> Unit,
    onFilterClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf(stringResource(R.string.streams_tab), stringResource(R.string.clips_tab))

    val gridState =
        rememberSaveable(saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) { androidx.compose.foundation.lazy.grid.LazyGridState() }
    val listState = rememberLazyListState()

    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
        }.collect { lastVisible ->
            val totalItems = gridState.layoutInfo.totalItemsCount
            if (lastVisible != null && totalItems > 3 && lastVisible >= totalItems - 2) {
                onLoadMoreStreams()
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
        }.collect { lastVisible ->
            val totalItems = listState.layoutInfo.totalItemsCount
            if (lastVisible != null && totalItems > 3 && lastVisible >= totalItems - 2) {
                onLoadMoreClips()
            }
        }
    }

    LaunchedEffect(slug) {
        onLoadCategory(slug)
    }

    val colors = MaterialTheme.colorScheme
    val details = state as? CategoryDetailsUiState.Success
    val cover = details?.bannerUrl?.takeIf { it.isNotBlank() }

    Box(Modifier.fillMaxSize().background(colors.surface)) {
        if (cover != null) {
            Box(Modifier.fillMaxWidth().height(220.dp)) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(
                            0f to colors.surface.copy(alpha = 0.76f),
                            1f to colors.surface
                        )
                    )
                )
            }
        }
        Scaffold(
            containerColor = colors.surface.copy(alpha = 0f),
            topBar = {
                OpenKickOverlayTopBar(
                    title = if (details == null) stringResource(R.string.loading)
                    else details.name.ifBlank { stringResource(R.string.category_title_fallback) },
                    onBack = onBackClick,
                    onArtwork = cover != null
                ) {
                    OpenKickOverlayIconButton(
                        Icons.Default.FilterList, stringResource(R.string.filter_sort),
                        onClick = onFilterClick, onArtwork = cover != null
                    )
                    OpenKickOverlayIconButton(
                        Icons.Default.Share, stringResource(R.string.share_desc),
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "https://kick.com/categories/$slug")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, null))
                        },
                        onArtwork = cover != null
                    )
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when (val currentState = state) {
                    is CategoryDetailsUiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    is CategoryDetailsUiState.Error -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                currentState.message.asString(),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is CategoryDetailsUiState.Success -> {
                        var headerHeightPx by remember(slug) { mutableIntStateOf(0) }
                        var headerOffsetPx by remember(slug, selectedTabIndex) { mutableFloatStateOf(0f) }
                        val headerScrollConnection = remember(slug, selectedTabIndex) {
                            object : NestedScrollConnection {
                                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                    headerOffsetPx = (headerOffsetPx + available.y)
                                        .coerceIn(-headerHeightPx.toFloat(), 0f)
                                    return Offset.Zero
                                }
                            }
                        }
                        CategoryHeader(
                            bannerUrl = currentState.bannerUrl,
                            viewers = currentState.viewers,
                            tags = currentState.tags,
                            isFollowed = isFollowed,
                            onFollowClick = onToggleFollow,
                            modifier = Modifier
                                .clipToBounds()
                                .layout { measurable, constraints ->
                                    val header = measurable.measure(constraints)
                                    val hiddenHeight = (-headerOffsetPx).roundToInt().coerceIn(0, header.height)
                                    layout(header.width, header.height - hiddenHeight) {
                                        header.placeRelative(0, -hiddenHeight)
                                    }
                                }
                                .onSizeChanged { headerHeightPx = it.height }
                        )

                        CategoryTabs(
                            selectedTabIndex = selectedTabIndex,
                            tabs = tabs,
                            onTabSelected = { selectedTabIndex = it }
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .background(MaterialTheme.colorScheme.surface)
                                .nestedScroll(headerScrollConnection)
                        ) {
                            if (selectedTabIndex == 0) {
                                CategoryStreamsGrid(
                                    streams = currentState.streams,
                                    viewers = currentState.viewers,
                                    gridState = gridState,
                                    onStreamClick = onStreamClick,
                                    onProfileClick = onProfileClick
                                )
                            } else {
                                CategoryClipsList(
                                    clips = currentState.clips,
                                    listState = listState,
                                    onClipClick = onClipClick,
                                    onProfileClick = onProfileClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
