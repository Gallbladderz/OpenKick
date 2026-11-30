/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gallbladderz.openkick.R

internal const val DefaultStreamSort = "viewer_count_desc"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StreamFilterBottomSheet(
    currentSort: String,
    currentLanguages: Set<String>,
    onDismissRequest: () -> Unit,
    onApply: (String, Set<String>) -> Unit
) {
    var selectedSort by remember { mutableStateOf(currentSort) }
    var selectedLanguages by remember { mutableStateOf(currentLanguages) }
    val hasFilters = selectedSort != DefaultStreamSort || selectedLanguages.isNotEmpty()
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val maxContentHeight = LocalConfiguration.current.screenHeightDp.dp * 0.8f
    val languages = listOf(
        "ru" to R.string.russian_lang,
        "en" to R.string.english_lang,
        "es" to R.string.language_spanish,
        "pt" to R.string.language_portuguese,
        "de" to R.string.language_german,
        "tr" to R.string.language_turkish,
        "fr" to R.string.language_french,
        "or" to R.string.language_odia
    )

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = maxContentHeight)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.filter_sort),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (hasFilters) {
                    TextButton(onClick = {
                        selectedSort = DefaultStreamSort
                        selectedLanguages = emptySet()
                    }) {
                        Text(stringResource(R.string.stream_filters_reset))
                    }
                }
                IconButton(onClick = onDismissRequest) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.back))
                }
            }

            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll)
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.sort_by), style = MaterialTheme.typography.titleSmall)
                    StreamSortOptions(selectedSort, onSelect = { selectedSort = it })
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val title = if (selectedLanguages.isEmpty()) {
                        stringResource(R.string.stream_languages)
                    } else {
                        stringResource(R.string.stream_languages_selected, selectedLanguages.size)
                    }
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        languages.forEach { (code, label) ->
                            val selected = code in selectedLanguages
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedLanguages = if (selected) selectedLanguages - code else selectedLanguages + code
                                },
                                label = { Text(stringResource(label)) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = colors.surfaceContainerHigh,
                                    labelColor = colors.onSurfaceVariant,
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary,
                                    selectedLeadingIconColor = colors.onPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = colors.outlineVariant.copy(alpha = 0.4f),
                                    selectedBorderColor = colors.primary
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = if (scroll.canScrollBackward) 0.4f else 0f))
            Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
                Button(
                    onClick = { onApply(selectedSort, selectedLanguages) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
                ) {
                    Text(stringResource(R.string.apply))
                }
            }
        }
    }
}

@Composable
private fun StreamSortOptions(selectedSort: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val options = listOf(
        DefaultStreamSort to R.string.viewers_high_to_low,
        "featured" to R.string.recommended
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (key, label) ->
            SegmentedButton(
                selected = selectedSort == key,
                onClick = { onSelect(key) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                icon = {},
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = colors.primary,
                    activeContentColor = colors.onPrimary,
                    activeBorderColor = colors.primary,
                    inactiveContainerColor = colors.surfaceContainerHigh,
                    inactiveContentColor = colors.onSurfaceVariant,
                    inactiveBorderColor = colors.outlineVariant.copy(alpha = 0.4f)
                )
            ) {
                Text(stringResource(label), textAlign = TextAlign.Center)
            }
        }
    }
}
