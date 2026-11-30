/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick.features.settings


import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.ui.components.OpenKickTopBarScaffold
import org.koin.androidx.compose.koinViewModel
import com.gallbladderz.openkick.MainViewModel

@Composable
fun LanguageSettingsRoute(
    onBackClick: () -> Unit,
    viewModel: MainViewModel = koinViewModel()
) {
    val selectedLanguages by viewModel.selectedLanguages.collectAsStateWithLifecycle()

    LanguageSettingsScreen(
        selectedLanguages = selectedLanguages,
        onToggleLanguage = { code, checked -> viewModel.toggleLanguage(code, checked) },
        onBackClick = onBackClick
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSettingsScreen(
    selectedLanguages: Set<String>,
    onToggleLanguage: (String, Boolean) -> Unit,
    onBackClick: () -> Unit
) {

    val configuration = LocalConfiguration.current
    val appLanguage = configuration.locales[0].language

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showLanguageSheet by remember { mutableStateOf(false) }

    val availableStreamLanguages = mapOf(
        "ru" to stringResource(R.string.russian_lang),
        "en" to stringResource(R.string.english_lang),
        "es" to stringResource(R.string.language_spanish),
        "pt" to stringResource(R.string.language_portuguese),
        "de" to stringResource(R.string.language_german),
        "tr" to stringResource(R.string.language_turkish),
        "fr" to stringResource(R.string.language_french),
        "or" to stringResource(R.string.language_odia)
    )

    OpenKickTopBarScaffold(
        title = stringResource(R.string.language_and_region),
        onBack = onBackClick
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp)
        ) {

            item {
                Text(
                    text = stringResource(R.string.interface_language),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                ListItem(
                    headlineContent = { Text(stringResource(R.string.application_language)) },
                    supportingContent = { Text(interfaceLanguageLabel()) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLanguageSheet = true }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            }

            item {
                Text(
                    text = stringResource(R.string.stream_languages),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(
                    text = stringResource(R.string.show_streams_languages),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            items(availableStreamLanguages.toList()) { (code, name) ->
                val isChecked = selectedLanguages.contains(code)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = isChecked,
                            onValueChange = { checked ->
                                onToggleLanguage(code, checked)
                            },
                            role = Role.Checkbox
                        )
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = null
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = name, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    if (showLanguageSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp)
            ) {
                Text(
                    text = stringResource(R.string.interface_language),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )

                LanguageOptionItem(
                    title = stringResource(R.string.russian_lang),
                    isSelected = appLanguage == "ru",
                    onClick = {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ru"))
                        showLanguageSheet = false
                    }
                )

                LanguageOptionItem(
                    title = stringResource(R.string.language_english_label),
                    isSelected = appLanguage == "en",
                    onClick = {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
                        showLanguageSheet = false
                    }
                )

                LanguageOptionItem(
                    title = stringResource(R.string.language_spanish_native),
                    isSelected = appLanguage == "es",
                    onClick = {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("es"))
                        showLanguageSheet = false
                    }
                )

                // Locale option adapted from QuinKick (https://github.com/kaws3664/QuinKick)
                // by kaws3664, licensed under GPL-3.0-or-later.
                LanguageOptionItem(
                    title = stringResource(R.string.language_chinese_native),
                    isSelected = appLanguage == "zh",
                    onClick = {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("zh-CN"))
                        showLanguageSheet = false
                    }
                )
            }
        }
    }
}

@Composable
internal fun interfaceLanguageLabel(): String = stringResource(
    when (LocalConfiguration.current.locales[0].language) {
        "ru" -> R.string.russian_lang
        "es" -> R.string.language_spanish_native
        "zh" -> R.string.language_chinese_native
        else -> R.string.english_lang
    }
)

@Composable
fun LanguageOptionItem(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
