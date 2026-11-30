/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick.features.home.components


import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gallbladderz.openkick.R

@Composable
fun HomeFilterChipsRow(
    selectedFilter: String,
    onFilterSelected: (String) -> Unit,
    isGridMode: Boolean,
    onGridModeChange: (Boolean) -> Unit,
    onFilterClick: () -> Unit,
    hasActiveStreamFilters: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            val filters = listOf(
                stringResource(R.string.filter_all),
                stringResource(R.string.filter_categories),
                stringResource(R.string.filter_clips)
            )

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filters) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onFilterSelected(filter) },
                        label = {
                            Text(
                                filter,
                                fontWeight = if (selectedFilter == filter) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary.copy(alpha = 0.2f),
                            selectedLabelColor = colors.primary
                        ),
                        border = null,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }
        }

        if (selectedFilter == stringResource(R.string.filter_all)) {
            Row(
                modifier = Modifier.padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HomeToolbarButton(
                    icon = Icons.Default.FilterList,
                    label = stringResource(R.string.filter_sort),
                    onClick = onFilterClick,
                    showFilterIndicator = hasActiveStreamFilters
                )
                HomeToolbarButton(
                    icon = if (isGridMode) Icons.AutoMirrored.Filled.List else Icons.Default.GridView,
                    label = stringResource(R.string.toggle_view),
                    onClick = { onGridModeChange(!isGridMode) }
                )
            }
        }
    }
}

@Composable
private fun HomeToolbarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    showFilterIndicator: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val activeLabel = if (showFilterIndicator) stringResource(R.string.home_filters_active) else null
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).semantics {
            if (activeLabel != null) stateDescription = activeLabel
        },
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = colors.surface.copy(alpha = 0f),
            contentColor = if (showFilterIndicator) colors.primary else colors.onSurfaceVariant
        )
    ) {
        Box(
            Modifier.size(36.dp).background(colors.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
            if (showFilterIndicator) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp)
                        .size(8.dp)
                        .background(colors.primary, CircleShape)
                        .border(1.5.dp, colors.surface, CircleShape)
                )
            }
        }
    }
}
